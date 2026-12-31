package dev.geoverse.geoserver.gitconfig.cloud;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.geoserver.catalog.*;
import org.geoserver.config.GeoServer;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class CloudConvergenceVerifierTest {
    private GeoServer server(boolean layers){
        var server=mock(GeoServer.class);var catalog=mock(Catalog.class);when(server.getCatalog()).thenReturn(catalog);
        if(layers){
            var layer=mock(LayerInfo.class);var resource=mock(FeatureTypeInfo.class);var namespace=mock(NamespaceInfo.class);var style=mock(StyleInfo.class);
            when(namespace.getPrefix()).thenReturn("test");when(resource.getNamespace()).thenReturn(namespace);
            when(layer.getName()).thenReturn("sample");when(layer.isEnabled()).thenReturn(true);when(layer.getResource()).thenReturn(resource);when(layer.getDefaultStyle()).thenReturn(style);when(style.getName()).thenReturn("polygon");
            when(catalog.getLayers()).thenReturn(List.of(layer));
        }else when(catalog.getLayers()).thenReturn(List.of());
        return server;
    }
    private static final String CAPABILITIES="<WMS_Capabilities><Capability><Layer><Layer><Name>test:sample</Name><Style><Name>polygon</Name></Style></Layer></Layer></Capability></WMS_Capabilities>";
    private static final String LAYER="<layer><defaultStyle><name>polygon</name></defaultStyle></layer>";

    @Test void checksWorkspaceScopedStylesAndLayersBeyondTheFirstSixteen() throws Exception {
        var geoServer=server(true);
        var sample=geoServer.getCatalog().getLayers().get(0);
        var workspace=mock(WorkspaceInfo.class);
        when(workspace.getName()).thenReturn("test");
        when(sample.getDefaultStyle().getWorkspace()).thenReturn(workspace);
        var finalLayer=mock(LayerInfo.class);
        when(finalLayer.getName()).thenReturn("zz-final");when(finalLayer.isEnabled()).thenReturn(true);
        var resource=sample.getResource();var style=sample.getDefaultStyle();
        when(finalLayer.getResource()).thenReturn(resource);when(finalLayer.getDefaultStyle()).thenReturn(style);
        var layers=new java.util.ArrayList<LayerInfo>(java.util.Collections.nCopies(16,sample));layers.add(finalLayer);
        when(geoServer.getCatalog().getLayers()).thenReturn(layers);
        var content=new java.util.concurrent.atomic.AtomicReference<>(CAPABILITIES.replace("polygon","test:polygon"));
        var http=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        http.createContext("/",exchange->{byte[] bytes=content.get().getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();});http.start();
        try {
            var environment=new MockEnvironment().withProperty("geoserver.gitconfig.verify.wms-urls","http://127.0.0.1:"+http.getAddress().getPort()+"/wms");
            assertThrows(java.io.IOException.class,()->new CloudConvergenceVerifier(environment,geoServer,Duration.ofMillis(100)).verify());
            content.set(content.get().replace("</Capability>","<Layer><Name>test:zz-final</Name><Style><Name>test:polygon</Name></Style></Layer></Capability>"));
            new CloudConvergenceVerifier(environment,geoServer,Duration.ofSeconds(1)).verify();
        } finally {http.stop(0);}
    }

    @Test void observesEveryConfiguredConsumerAndRetriesStaleResponses() throws Exception {
        var requests=new AtomicInteger();var http=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        http.createContext("/",exchange->{
            String path=exchange.getRequestURI().getPath();String body=path.startsWith("/wms")?CAPABILITIES:LAYER;
            int status=requests.incrementAndGet()==1?503:200;
            if(path.startsWith("/rest") && !exchange.getRequestURI().getRawPath().equals("/rest/layers/test:sample.xml"))status=400;
            if(!"Basic dXNlcjpwYXNzd29yZA==".equals(exchange.getRequestHeaders().getFirst("Authorization")))status=401;
            byte[] bytes=body.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();
        });http.start();
        try{
            String base="http://127.0.0.1:"+http.getAddress().getPort();
            var environment=new MockEnvironment().withProperty("geoserver.gitconfig.verify.wms-urls",base+"/wms/")
                    .withProperty("geoserver.gitconfig.verify.rest-urls",base+"/rest/")
                    .withProperty("geoserver.gitconfig.verify.username","user").withProperty("geoserver.gitconfig.verify.password","password");
            new CloudConvergenceVerifier(environment,server(true),Duration.ofSeconds(3)).verify();
            assertTrue(requests.get()>=3);
        }finally{http.stop(0);}
    }

    @Test void rejectsUnconfiguredAndUnsafeEndpointsBeforeMutation(){
        assertThrows(IllegalStateException.class,()->new CloudConvergenceVerifier(new MockEnvironment(),server(false)).requireConfigured());
        for(String endpoint:List.of("file:///tmp/unsafe","https://user:password@example.org/wms","https://example.org/wms?token=unsafe","https://example.org/wms#fragment","relative")){
            var environment=new MockEnvironment().withProperty("geoserver.gitconfig.verify.wms-urls",endpoint);
            assertThrows(IllegalArgumentException.class,()->new CloudConvergenceVerifier(environment,server(false)).requireConfigured());
        }
        var oversized=new MockEnvironment().withProperty("geoserver.gitconfig.verify.rest-urls",String.join(",",java.util.Collections.nCopies(17,"https://example.org/rest")));
        assertThrows(IllegalArgumentException.class,()->new CloudConvergenceVerifier(oversized,server(false)).requireConfigured());
    }

    @Test void boundsFailuresRejectsWrongStylesAndHandlesAnEmptyCatalog() throws Exception {
        var content=new java.util.concurrent.atomic.AtomicReference<>(CAPABILITIES.replace("polygon","stale"));
        var http=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        http.createContext("/",exchange->{byte[] bytes=content.get().getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,bytes.length);try{exchange.getResponseBody().write(bytes);}finally{exchange.close();}});http.start();
        try{
            String base="http://127.0.0.1:"+http.getAddress().getPort();
            for(String document:List.of(CAPABILITIES.replace("polygon","stale"),CAPABILITIES.replace("test:sample","test:other"),"<unexpected/>","<WMS_Capabilities><Layer><Name>test:sample</Name></Layer></WMS_Capabilities>")){
                content.set(document);var environment=new MockEnvironment().withProperty("geoserver.gitconfig.verify.wms-urls",base+"/wms");
                assertThrows(java.io.IOException.class,()->new CloudConvergenceVerifier(environment,server(true),Duration.ofMillis(100)).verify());
            }
            for(String document:List.of("<unexpected/>",LAYER.replace("polygon","stale"))){
                content.set(document);var environment=new MockEnvironment().withProperty("geoserver.gitconfig.verify.rest-urls",base+"/rest");
                assertThrows(java.io.IOException.class,()->new CloudConvergenceVerifier(environment,server(true),Duration.ofMillis(100)).verify());
            }
            content.set("<layers/>");new CloudConvergenceVerifier(new MockEnvironment().withProperty("geoserver.gitconfig.verify.rest-urls",base+"/rest"),server(false),Duration.ofSeconds(1)).verify();
            content.set("x".repeat(16*1024*1024+1));
            assertThrows(java.io.IOException.class,()->new CloudConvergenceVerifier(new MockEnvironment().withProperty("geoserver.gitconfig.verify.rest-urls",base+"/rest"),server(false),Duration.ofSeconds(1)).verify());
        }finally{http.stop(0);}
    }
}
