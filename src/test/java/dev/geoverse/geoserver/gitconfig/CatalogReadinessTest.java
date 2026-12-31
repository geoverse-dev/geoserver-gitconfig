package dev.geoverse.geoserver.gitconfig;

import static org.junit.Assert.*;
import dev.geoverse.jgitconfig.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.Map;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

public class CatalogReadinessTest {
    @Rule public TemporaryFolder temporary=new TemporaryFolder();
    @After public void cleanup(){SecurityContextHolder.clearContext();}
    private ConfigurationSnapshot snapshot(Map<String,String> files)throws Exception{
        Path root=temporary.newFolder().toPath();
        try(var config=GitConfig.initialize(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})){
            for(var entry:files.entrySet()){Path path=root.resolve(entry.getKey());Files.createDirectories(path.getParent());Files.writeString(path,entry.getValue());}
            config.commit("fixture",new GitConfig.Identity("test","test@example.org"));return config.snapshot("HEAD");
        }
    }
    @Test public void validatesCompleteSavedCatalogReferencesAndReportsWarningsSeparately()throws Exception{
        var valid=snapshot(Map.of("workspaces/demo/workspace.xml","<workspace><id>workspace</id><name>demo</name></workspace>",
                "styles/demo.xml","<style><id>style</id><name>demo</name></style>",
                "workspaces/demo/store/featuretype.xml","<featureType><id>resource</id><name>resource</name><workspace><id>workspace</id></workspace></featureType>",
                "workspaces/demo/store/layer.xml","<layer><id>layer</id><name>layer</name><resource><id>resource</id></resource><defaultStyle><id>style</id></defaultStyle></layer>",
                "global.xml","<global/>"));
        assertTrue(CatalogValidation.validate(valid).accepted());assertFalse(CatalogValidation.validate(valid).warnings().isEmpty());
        assertFalse(CatalogValidation.validateActive(valid,org.mockito.Mockito.mock(org.geoserver.catalog.Catalog.class)).accepted());
        var active=snapshot(Map.of("workspaces/demo/workspace.xml","<workspace><id>workspace</id><name>demo</name></workspace>"));
        var catalog=org.mockito.Mockito.mock(org.geoserver.catalog.Catalog.class);
        var workspace=org.mockito.Mockito.mock(org.geoserver.catalog.WorkspaceInfo.class);
        org.mockito.Mockito.when(catalog.getWorkspace("workspace")).thenReturn(workspace);org.mockito.Mockito.when(workspace.getName()).thenReturn("demo");
        assertTrue(CatalogValidation.validateActive(active,catalog).accepted());
        assertFalse(CatalogValidation.validateActive(snapshot(Map.of("global.xml","<workspace/>")),catalog).accepted());
        assertTrue(CatalogValidation.validate(snapshot(Map.of("workspaces/default.xml","<workspace><id>alias</id><name>demo</name></workspace>",
                "workspaces/demo/workspace.xml","<workspace><id>alias</id><name>demo</name></workspace>"))).accepted());
        for(String document:java.util.List.of("<workspace><name>missing id</name></workspace>","<workspace><id>one</id><store><id>missing</id></store></workspace>",
                "<layer><id>layer</id></layer>","<layer><id>layer</id><resource><id>missing</id></resource><defaultStyle><id>missing</id></defaultStyle></layer>","<invalid")){
            var report=CatalogValidation.validate(snapshot(Map.of("global.xml",document)));assertFalse(report.accepted());
            assertFalse(report.blockers().isEmpty());
        }
        assertFalse(CatalogValidation.validate(snapshot(Map.of("global.xml","<workspace><id>duplicate</id></workspace>","other.xml","<style><id>duplicate</id></style>"))).accepted());
        assertTrue(CatalogValidation.validate(snapshot(Map.of("global.xml","<global/>"))).accepted());
    }
    @Test public void auditIsStructuredBoundedAuthenticatedAndOutsideTheVersionedTree()throws Exception{
        Path root=temporary.newFolder().toPath();Files.createDirectory(root.resolve(".git"));
        var event=new ConfigurationLifecycle.AuditEvent(Instant.now(),"SAVE","abc","SUCCEEDED");
        assertThrows(SecurityException.class,()->CatalogAudit.append(root,event));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("user\"\\\n",null,java.util.List.of()));
        CatalogAudit.append(root,event);String line=Files.readString(root.resolve(".git/gitconfig-audit.jsonl"));
        assertEquals(1,line.lines().count());assertTrue(line.contains("user\\\"\\\\\\u000a"));assertTrue(line.contains("\"action\":\"SAVE\""));
        CatalogAudit.append(root,new ConfigurationLifecycle.AuditEvent(Instant.now(),"EXPORT",null,"FAILED"));
        assertEquals(2,Files.readString(root.resolve(".git/gitconfig-audit.jsonl")).lines().count());
        try(var file=new java.io.RandomAccessFile(root.resolve(".git/gitconfig-audit.jsonl").toFile(),"rw")){file.setLength(8L*1024*1024+1);}
        assertThrows(java.io.IOException.class,()->CatalogAudit.append(root,event));
        Files.delete(root.resolve(".git/gitconfig-audit.jsonl"));
        Files.createSymbolicLink(root.resolve(".git/gitconfig-audit.jsonl"),root.resolve("outside"));
        assertThrows(java.io.IOException.class,()->CatalogAudit.append(root,event));
        assertThrows(java.io.IOException.class,()->CatalogAudit.append(temporary.newFolder().toPath(),event));
    }
}
