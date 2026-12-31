package dev.geoverse.geoserver.gitconfig;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import dev.geoverse.jgitconfig.ConfigurationLifecycle;
import dev.geoverse.jgitconfig.GitConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import org.geoserver.catalog.*;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CatalogVerificationTest {
    @Rule public TemporaryFolder temporary=new TemporaryFolder();
    private static final GitConfig.Identity ID=new GitConfig.Identity("test","test@example.org");

    @Test public void verifiesEverySupportedCatalogIdentityAndLayerBinding() throws Exception {
        Path root=temporary.newFolder("catalog").toPath();
        Catalog catalog=mock(Catalog.class);
        WorkspaceInfo workspace=mock(WorkspaceInfo.class);when(workspace.getName()).thenReturn("workspace");when(catalog.getWorkspace("workspace")).thenReturn(workspace);
        NamespaceInfo namespace=mock(NamespaceInfo.class);when(namespace.getPrefix()).thenReturn("namespace");when(catalog.getNamespace("namespace")).thenReturn(namespace);
        DataStoreInfo dataStore=mock(DataStoreInfo.class);when(dataStore.getName()).thenReturn("dataStore");when(catalog.getDataStore("dataStore")).thenReturn(dataStore);
        CoverageStoreInfo coverageStore=mock(CoverageStoreInfo.class);when(coverageStore.getName()).thenReturn("coverageStore");when(catalog.getCoverageStore("coverageStore")).thenReturn(coverageStore);
        FeatureTypeInfo feature=mock(FeatureTypeInfo.class);when(feature.getName()).thenReturn("featureType");when(feature.getId()).thenReturn("featureType");when(catalog.getFeatureType("featureType")).thenReturn(feature);
        CoverageInfo coverage=mock(CoverageInfo.class);when(coverage.getName()).thenReturn("coverage");when(catalog.getCoverage("coverage")).thenReturn(coverage);
        LayerGroupInfo group=mock(LayerGroupInfo.class);when(group.getName()).thenReturn("layerGroup");when(catalog.getLayerGroup("layerGroup")).thenReturn(group);
        StyleInfo style=mock(StyleInfo.class);when(style.getName()).thenReturn("style");when(style.getId()).thenReturn("style");when(catalog.getStyle("style")).thenReturn(style);
        LayerInfo layer=mock(LayerInfo.class);when(layer.getName()).thenReturn("layer");when(layer.getResource()).thenReturn(feature);when(layer.getDefaultStyle()).thenReturn(style);when(catalog.getLayer("layer")).thenReturn(layer);
        try(var config=GitConfig.initialize(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})){
            for(String kind:java.util.List.of("workspace","namespace","dataStore","coverageStore","featureType","coverage","layerGroup","style","layer")){
                String name=kind.equals("namespace")?"prefix":"name";
                String references=kind.equals("layer")?"<resource><id>featureType</id></resource><defaultStyle><id>style</id></defaultStyle>":"";
                Files.writeString(root.resolve(kind+".xml"),"<"+kind+"><id>"+kind+"</id><"+name+">"+kind+"</"+name+">"+references+"</"+kind+">");
            }
            Files.writeString(root.resolve("global.xml"),"<global/>");
            String commit=config.commit("catalog",ID).id();
            var snapshot=CatalogSnapshot.read(root,commit);assertEquals(9,snapshot.entries().size());snapshot.verify(catalog);
            when(layer.getDefaultStyle()).thenReturn(null);assertThrows(java.io.IOException.class,()->snapshot.verify(catalog));
            when(layer.getDefaultStyle()).thenReturn(style);when(layer.getResource()).thenReturn(null);assertThrows(java.io.IOException.class,()->snapshot.verify(catalog));
            when(layer.getResource()).thenReturn(feature);when(layer.getName()).thenReturn("wrong");assertThrows(java.io.IOException.class,()->snapshot.verify(catalog));
            when(layer.getName()).thenReturn("layer");when(catalog.getLayer("layer")).thenReturn(null);assertThrows(java.io.IOException.class,()->snapshot.verify(catalog));
        }
    }

    @Test public void rejectsUnsafeOrIncompleteXmlBeforeActivation() throws Exception {
        assertThrows(Exception.class,()->CatalogSnapshot.xml("<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]><x>&e;</x>".getBytes()));
        assertThrows(Exception.class,()->CatalogSnapshot.xml(new byte[16*1024*1024+1]));
        assertEquals("",CatalogSnapshot.child(null,"name"));
        var document=CatalogSnapshot.xml("<layer><name>sample</name><other>x</other></layer>".getBytes());
        assertEquals("sample",CatalogSnapshot.child(document.getDocumentElement(),"name"));
        assertEquals("",CatalogSnapshot.child(document.getDocumentElement(),"missing"));
        Path root=temporary.newFolder("invalid-resource").toPath();
        try(var config=GitConfig.initialize(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})){
            Files.writeString(root.resolve("resource.xml"),"<workspace><name>missing-id</name></workspace>");
            String commit=config.commit("invalid",ID).id();
            assertThrows(java.io.IOException.class,()->CatalogSnapshot.read(root,commit));
        }
    }
}
