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
        assertFalse(host.managedIgnoreRules().isEmpty());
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
        ConfigurationLifecycle.Context context = new ConfigurationLifecycle.Context("old", "new", "checkout");

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServer.class)).thenReturn(geoserver);
            ConfigurationLifecycle lifecycle = GeoServerHost.lifecycle();
            lifecycle.beforeActivation(context);
            lifecycle.validate(context);
            lifecycle.afterActivation(context);
            lifecycle.onRollback(context);
            lifecycle.finished(context);
            verify(geoserver, times(2)).reload();
        }
    }

    private static void authenticate(String name, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        name, "n/a", List.of(new SimpleGrantedAuthority(role))));
    }
}
