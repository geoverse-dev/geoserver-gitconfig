package dev.geoverse.geoserver.gitconfig;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import dev.geoverse.jgitconfig.ConfigurationLifecycle;
import dev.geoverse.jgitconfig.GitConfig;
import dev.geoverse.jgitconfig.wicket.ConfigHost.Access;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.geoserver.config.GeoServer;
import org.geoserver.platform.GeoServerExtensions;
import org.geoserver.platform.GeoServerResourceLoader;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.MockedStatic;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

public class GeoServerHostTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    private String oldMaintenance;

    @Before
    public void rememberProperty() {
        oldMaintenance = System.getProperty("geoserver.gitconfig.maintenance");
    }

    @After
    public void cleanup() {
        SecurityContextHolder.clearContext();
        if (oldMaintenance == null) System.clearProperty("geoserver.gitconfig.maintenance");
        else System.setProperty("geoserver.gitconfig.maintenance", oldMaintenance);
    }

    @Test
    public void authorizationIsAdminOnlyMaintenanceGuardedAndRemoteDenied() {
        GeoServerHost host = new GeoServerHost();
        assertThrows(SecurityException.class, () -> host.authorize(Access.READ));

        authenticate("user", "ROLE_USER");
        assertThrows(SecurityException.class, () -> host.authorize(Access.READ));

        authenticate("admin", "ROLE_ADMINISTRATOR");
        host.authorize(Access.READ);
        assertThrows(SecurityException.class, () -> host.authorize(Access.REMOTE));
        assertThrows(SecurityException.class, () -> host.authorize(Access.WRITE));

        System.setProperty("geoserver.gitconfig.maintenance", "true");
        host.authorize(Access.WRITE);
        assertEquals("admin", host.identity().name());
        assertEquals("geoserver-admin@localhost", host.identity().email());
        assertFalse(host.canReadDiff());
        assertFalse(host.canReadFile("config.xml"));
        assertTrue(host.canPreviewFile("config.xml"));
        assertFalse(host.canPreviewFile("security/users.xml"));
        assertFalse(host.canPreviewFile("styles/icon.png"));
        assertFalse(host.managedIgnoreRules().isEmpty());
    }

    @Test
    public void unauthenticatedPrincipalIsRejected() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.unauthenticated("anonymous", "n/a"));
        assertThrows(SecurityException.class, () -> new GeoServerHost().authorize(Access.READ));
    }

    @Test
    public void pathsAreDescribedWithCatalogLanguage() {
        GeoServerHost host = new GeoServerHost();
        assertEquals("Layer · workspaces/demo/layer.xml", host.describePath("workspaces/demo/layer.xml"));
        assertEquals("Data store · workspaces/demo/datastore.xml", host.describePath("workspaces/demo/datastore.xml"));
        assertEquals("Workspace · workspaces/demo/workspace.xml", host.describePath("workspaces/demo/workspace.xml"));
        assertEquals("Workspace configuration · workspaces/demo/namespace.xml", host.describePath("workspaces/demo/namespace.xml"));
        assertEquals("Style · styles/default.sld", host.describePath("styles/default.sld"));
        assertEquals("Layer group · layergroups/base.xml", host.describePath("layergroups/base.xml"));
        assertEquals("Tile layer · gwc-layers/base.xml", host.describePath("gwc-layers/base.xml"));
        assertEquals("General configuration · global.xml", host.describePath("global.xml"));
    }

    @Test
    public void rootInitializeOpenAndCustomRulesUseActiveDataDirectory() throws Exception {
        Path root = temporary.newFolder("data").toPath();
        GeoServerResourceLoader loader = mock(GeoServerResourceLoader.class);
        when(loader.getBaseDirectory()).thenReturn(root.toFile());
        authenticate("admin", "ROLE_ADMINISTRATOR");
        System.setProperty("geoserver.gitconfig.maintenance", "true");

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            assertEquals(root.toRealPath(), GeoServerHost.root());

            GeoServerHost host = new GeoServerHost();
            assertTrue(host.customIgnoreRules().isEmpty());
            host.initialize();
            assertTrue(Files.isDirectory(root.resolve(".git")));
            try (GitConfig config = host.open()) {
                assertEquals(root.toRealPath(), config.info().root());
            }

            Files.writeString(root.resolve(".gitignore"),
                    "custom\n# BEGIN JGIT-CONFIG MANAGED\nmanaged\n# END JGIT-CONFIG MANAGED\n");
            assertEquals(List.of("custom"), host.customIgnoreRules());
        }
    }

    @Test
    public void lifecycleAuthorizesAndReloadsAfterActivationAndRollback() throws Exception {
        GeoServer geoserver = mock(GeoServer.class);
        authenticate("admin", "ROLE_ADMINISTRATOR");
        System.setProperty("geoserver.gitconfig.maintenance", "true");
        Path root=temporary.newFolder("lifecycle-data").toPath();
        GeoServerResourceLoader loader=mock(GeoServerResourceLoader.class);
        when(loader.getBaseDirectory()).thenReturn(root.toFile());
        String commit;
        try(var config=GitConfig.initialize(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})){
            Files.writeString(root.resolve("global.xml"),"<global/>");
            commit=config.commit("initial",new GitConfig.Identity("test","test@example.org")).id();
        }
        when(geoserver.getCatalog()).thenReturn(mock(org.geoserver.catalog.Catalog.class));
        ConfigurationLifecycle.Context context = new ConfigurationLifecycle.Context(commit,commit,"checkout");

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServer.class)).thenReturn(geoserver);
            extensions.when(() -> GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            ConfigurationLifecycle lifecycle = GeoServerHost.lifecycle();
            lifecycle.beforeActivation(context);
            lifecycle.validate(context);
            lifecycle.afterActivation(context);
            lifecycle.verifyActivation(context);
            lifecycle.onRollback(context);
            lifecycle.verifyRollback(context);
            lifecycle.finished(context);
            verify(geoserver, times(2)).reload();
        }
    }

    @Test
    public void lifecycleUsesCloudOverrideWhenPresent() {
        ConfigurationLifecycle configured = mock(ConfigurationLifecycle.class);
        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean("gitConfigLifecycle")).thenReturn(configured);
            assertSame(configured, GeoServerHost.lifecycle());
        }
    }

    @Test
    public void vanillaLifecycleDoesNotRequireTheOptionalCloudBean() {
        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean("gitConfigLifecycle"))
                    .thenThrow(new org.springframework.beans.factory.NoSuchBeanDefinitionException("gitConfigLifecycle"));
            assertNotNull(GeoServerHost.lifecycle());
        }
    }

    @Test
    public void customIgnoreRulesRejectSymlink() throws Exception {
        Path root = temporary.newFolder("symlink-data").toPath();
        Files.writeString(root.resolve("outside-ignore"), "secret\n");
        Files.createSymbolicLink(root.resolve(".gitignore"), root.resolve("outside-ignore"));
        GeoServerResourceLoader loader = mock(GeoServerResourceLoader.class);
        when(loader.getBaseDirectory()).thenReturn(root.toFile());
        authenticate("admin", "ROLE_ADMINISTRATOR");

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            assertThrows(SecurityException.class, () -> new GeoServerHost().customIgnoreRules());
        }
    }

    @Test
    public void discardRestoresFilesAndReloadsGeoServer() throws Exception {
        Path root = temporary.newFolder("discard-data").toPath();
        GeoServerResourceLoader loader = mock(GeoServerResourceLoader.class);
        GeoServer geoserver = mock(GeoServer.class);
        when(loader.getBaseDirectory()).thenReturn(root.toFile());
        authenticate("admin", "ROLE_ADMINISTRATOR");
        System.setProperty("geoserver.gitconfig.maintenance", "true");

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            extensions.when(() -> GeoServerExtensions.bean(GeoServer.class)).thenReturn(geoserver);
            GeoServerHost host = new GeoServerHost();
            host.initialize();
            try (GitConfig config = host.open()) {
                Files.writeString(root.resolve("global.xml"), "<global><title>saved</title></global>");
                config.commit("Save catalog", host.identity());
                Files.writeString(root.resolve("global.xml"), "pending");
                host.discardChanges(config);
            }
            assertEquals("<global><title>saved</title></global>", Files.readString(root.resolve("global.xml")));
            verify(geoserver).reload();
        }
    }

    private static void authenticate(String name, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        name, "n/a", List.of(new SimpleGrantedAuthority(role))));
    }
}
