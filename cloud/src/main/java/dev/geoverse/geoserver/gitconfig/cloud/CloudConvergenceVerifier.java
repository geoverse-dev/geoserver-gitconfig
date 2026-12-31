package dev.geoverse.geoserver.gitconfig.cloud;

import dev.geoverse.geoserver.gitconfig.CatalogSnapshot;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.geoserver.config.GeoServer;
import org.geoserver.catalog.LayerInfo;
import org.springframework.core.env.Environment;
import org.w3c.dom.Element;

/** Observes configured consumers rather than treating bus publication as an acknowledgement. */
final class CloudConvergenceVerifier {
    private final Environment environment;
    private final GeoServer geoServer;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final Duration window;
    CloudConvergenceVerifier(Environment environment,GeoServer geoServer){this(environment,geoServer,Duration.ofSeconds(30));}
    CloudConvergenceVerifier(Environment environment,GeoServer geoServer,Duration window){
        this.environment=java.util.Objects.requireNonNull(environment);this.geoServer=java.util.Objects.requireNonNull(geoServer);this.window=window;
    }
    private List<String> endpoints(String suffix) {
        var result=new ArrayList<String>();
        for(String value:environment.getProperty("geoserver.gitconfig.verify."+suffix,"").split(",")) {
            if(value.isBlank())continue;
            URI uri=URI.create(value.trim());
            if(uri.getScheme()==null || !List.of("http","https").contains(uri.getScheme()) || uri.getHost()==null || uri.getRawUserInfo()!=null || uri.getRawQuery()!=null || uri.getRawFragment()!=null)
                throw new IllegalArgumentException("Invalid configured verification endpoint");
            result.add(value.trim().replaceAll("/+$",""));
        }
        if(result.size()>16)throw new IllegalArgumentException("Too many verification endpoints");
        return List.copyOf(result);
    }
    void requireConfigured() {
        if(endpoints("wms-urls").isEmpty() && endpoints("rest-urls").isEmpty())throw new IllegalStateException("Configure consumer verification endpoints before activating Cloud catalog versions");
    }
    private static final class BoundedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> delegate=HttpResponse.BodySubscribers.ofByteArray();
        private java.util.concurrent.Flow.Subscription subscription;
        private long size;
        public java.util.concurrent.CompletionStage<byte[]> getBody(){return delegate.getBody();}
        public void onSubscribe(java.util.concurrent.Flow.Subscription value){subscription=value;delegate.onSubscribe(value);}
        public void onNext(List<java.nio.ByteBuffer> buffers){
            for(var buffer:buffers)size+=buffer.remaining();
            if(size>16*1024*1024){subscription.cancel();delegate.onError(new IOException("Verification response exceeds the configured bound"));}
            else delegate.onNext(buffers);
        }
        public void onError(Throwable error){delegate.onError(error);}
        public void onComplete(){delegate.onComplete();}
    }
    private Element get(String url,long deadline) throws Exception {
        long remaining=deadline-System.nanoTime();
        if(remaining<=0)throw new IOException("Verification deadline elapsed");
        var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofNanos(Math.min(Duration.ofSeconds(3).toNanos(),remaining))).GET();
        String user=environment.getProperty("geoserver.gitconfig.verify.username","");
        String password=environment.getProperty("geoserver.gitconfig.verify.password","");
        if(!user.isEmpty() && !password.isEmpty())request.header("Authorization","Basic "+Base64.getEncoder().encodeToString((user+":"+password).getBytes(StandardCharsets.UTF_8)));
        var response=client.send(request.build(),ignored->new BoundedBody());
        if(response.statusCode()!=200)throw new IOException("Catalog consumer did not return a successful response");
        return CatalogSnapshot.xml(response.body()).getDocumentElement();
    }
    private List<LayerInfo> layers(){
        return geoServer.getCatalog().getLayers().stream().filter(layer->Boolean.TRUE.equals(layer.isEnabled()) && layer.getResource()!=null && layer.getDefaultStyle()!=null)
                .sorted(java.util.Comparator.comparing(LayerInfo::getName)).toList();
    }
    private String qualified(LayerInfo layer){return layer.getResource().getNamespace().getPrefix()+":"+layer.getName();}
    private String styleName(LayerInfo layer) {
        var style=layer.getDefaultStyle();
        return style.getWorkspace()==null?style.getName():style.getWorkspace().getName()+":"+style.getName();
    }
    private void check(long deadline) throws Exception {
        List<LayerInfo> expected=layers();
        for(String endpoint:endpoints("wms-urls")) {
            Element root=get(endpoint+"?service=WMS&request=GetCapabilities&version=1.3.0",deadline);
            if(!List.of("WMS_Capabilities","WMT_MS_Capabilities").contains(root.getTagName()))throw new IOException("Unexpected capabilities document");
            var advertised=root.getElementsByTagName("Layer");
            for(var layer:expected) {
                boolean matched=false;
                for(int i=0;i<advertised.getLength();i++) {
                    var element=(Element)advertised.item(i);
                    if(!qualified(layer).equals(CatalogSnapshot.child(element,"Name")))continue;
                    var styles=element.getElementsByTagName("Style");
                    matched=styles.getLength()>0 && styleName(layer).equals(CatalogSnapshot.child((Element)styles.item(0),"Name"));
                    break;
                }
                if(!matched)throw new IOException("WMS consumer has not converged to the verified catalog");
            }
        }
        for(String endpoint:endpoints("rest-urls")) {
            for(var layer:expected) {
                // This is a URI path segment, not a form value. Keep the namespace colon
                // literal: the Cloud HTTP firewall rejects an encoded colon in this route.
                String name=URLEncoder.encode(qualified(layer),StandardCharsets.UTF_8).replace("%3A",":").replace("+","%20");
                Element root=get(endpoint+"/layers/"+name+".xml",deadline);
                var styles=root.getElementsByTagName("defaultStyle");
                if(!root.getTagName().equals("layer") || styles.getLength()!=1 || !styleName(layer).equals(CatalogSnapshot.child((Element)styles.item(0),"name")))
                    throw new IOException("REST consumer has not converged to the verified catalog");
            }
            if(expected.isEmpty())get(endpoint+"/layers.xml",deadline);
        }
    }
    void verify() throws Exception {
        requireConfigured();long deadline=System.nanoTime()+window.toNanos();
        do {
            try{check(deadline);return;}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw interrupted;}
            catch(Exception pending){if(System.nanoTime()>=deadline)throw new IOException("Configured catalog consumers did not converge before the verification deadline");}
            Thread.sleep(250);
        }while(true);
    }
}
