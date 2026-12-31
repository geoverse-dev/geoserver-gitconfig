package dev.geoverse.geoserver.gitconfig;

import dev.geoverse.jgitconfig.ConfigurationLifecycle;
import dev.geoverse.jgitconfig.GitConfig;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.geoserver.catalog.*;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** Checks saved catalog identities and layer bindings without opening geographic data. */
public final class CatalogSnapshot {
    public record Entry(String kind, String id, String name, String resourceId, String styleId) {}
    private final List<Entry> entries;
    private CatalogSnapshot(List<Entry> entries) { this.entries=List.copyOf(entries); }
    public List<Entry> entries() { return entries; }

    public static Document xml(byte[] bytes) throws Exception {
        if(bytes.length>16*1024*1024)throw new IOException("Verification document exceeds the configured bound");
        var factory=DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities",false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        factory.setXIncludeAware(false);factory.setExpandEntityReferences(false);
        var builder=factory.newDocumentBuilder();
        builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler(){
            @Override public void error(org.xml.sax.SAXParseException failure)throws org.xml.sax.SAXException{throw failure;}
            @Override public void fatalError(org.xml.sax.SAXParseException failure)throws org.xml.sax.SAXException{throw failure;}
        });
        return builder.parse(new ByteArrayInputStream(bytes));
    }

    public static String child(Element element,String name) {
        if(element==null)return "";
        for(var node=element.getFirstChild();node!=null;node=node.getNextSibling())
            if(node instanceof Element child && child.getTagName().equals(name))return child.getTextContent().trim();
        return "";
    }
    private static String reference(Element element,String name) {
        for(var node=element.getFirstChild();node!=null;node=node.getNextSibling())
            if(node instanceof Element child && child.getTagName().equals(name))return child(child,"id");
        return "";
    }

    public static CatalogSnapshot read(Path root,String commit) throws Exception {
        try(var config=GitConfig.open(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})) {
            return read(config.snapshot(commit));
        }
    }
    public static CatalogSnapshot read(dev.geoverse.jgitconfig.ConfigurationSnapshot snapshot) throws Exception {
        var entries=new ArrayList<Entry>();
            var files=snapshot.paths();
            if(files.size()>20000)throw new IOException("Too many catalog files to verify");
            for(var file:files) {
                if(!file.endsWith(".xml"))continue;
                Element element=xml(snapshot.read(file)).getDocumentElement();
                String kind=element.getTagName();
                if(!List.of("workspace","namespace","dataStore","coverageStore","featureType","coverage","layer","layerGroup","style").contains(kind))continue;
                String id=child(element,"id");
                if(id.isBlank())throw new IOException("Saved catalog resource has no identity");
                String name=child(element,kind.equals("namespace")?"prefix":"name");
                entries.add(new Entry(kind,id,name,reference(element,"resource"),reference(element,"defaultStyle")));
            }
        return new CatalogSnapshot(entries);
    }

    public void verify(Catalog catalog) throws IOException {
        for(var expected:entries) {
            CatalogInfo actual=switch(expected.kind()) {
                case "workspace" -> catalog.getWorkspace(expected.id());
                case "namespace" -> catalog.getNamespace(expected.id());
                case "dataStore" -> catalog.getDataStore(expected.id());
                case "coverageStore" -> catalog.getCoverageStore(expected.id());
                case "featureType" -> catalog.getFeatureType(expected.id());
                case "coverage" -> catalog.getCoverage(expected.id());
                case "layer" -> catalog.getLayer(expected.id());
                case "layerGroup" -> catalog.getLayerGroup(expected.id());
                case "style" -> catalog.getStyle(expected.id());
                default -> throw new IOException("Unsupported verification resource");
            };
            if(actual==null)throw new IOException("Reload did not restore a saved catalog resource");
            String name=actual instanceof WorkspaceInfo value?value.getName():actual instanceof NamespaceInfo value?value.getPrefix():
                    actual instanceof StoreInfo value?value.getName():actual instanceof ResourceInfo value?value.getName():
                    actual instanceof PublishedInfo value?value.getName():((StyleInfo)actual).getName();
            if(!expected.name().equals(name))throw new IOException("Reloaded catalog resource differs from the saved version");
            if(actual instanceof LayerInfo layer) {
                if(!expected.resourceId().isEmpty() && (layer.getResource()==null || !expected.resourceId().equals(layer.getResource().getId())))
                    throw new IOException("Reloaded layer resource differs from the saved version");
                if(!expected.styleId().isEmpty() && (layer.getDefaultStyle()==null || !expected.styleId().equals(layer.getDefaultStyle().getId())))
                    throw new IOException("Reloaded layer style differs from the saved version");
            }
        }
    }
}
