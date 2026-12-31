package dev.geoverse.geoserver.gitconfig;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.*;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import org.apache.wicket.Component;
import org.apache.wicket.resource.loader.IStringResourceLoader;
import org.apache.wicket.util.tester.WicketTester;
import org.apache.wicket.util.tester.FormTester;
import org.geoserver.catalog.Catalog;
import org.geoserver.config.GeoServer;
import org.geoserver.config.GeoServerInfo;
import org.geoserver.platform.GeoServerExtensions;
import org.geoserver.platform.GeoServerResourceLoader;
import org.geoserver.security.GeoServerSecurityFilterChain;
import org.geoserver.security.GeoServerSecurityManager;
import org.geoserver.security.config.SecurityManagerConfig;
import org.geoserver.web.GeoServerApplication;
import org.geoserver.web.GeoServerStringResourceLoader;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.MockedStatic;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import dev.geoverse.jgitconfig.ConfigurationLifecycle;
import dev.geoverse.jgitconfig.GitConfig;

public class GitConfigPageTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @After
    public void cleanup() {
        SecurityContextHolder.clearContext();
        System.clearProperty("geoserver.gitconfig.maintenance");
    }

    @Test
    public void headerContributionReferencesPackagedStatusResources() {
        CatalogStatusHeaderContribution contribution = new CatalogStatusHeaderContribution();
        assertEquals(GitConfigPage.class, contribution.getScope());
        assertEquals("CatalogStatusHeader.css", contribution.getCSSFilename());
        assertEquals("CatalogStatusHeader.js", contribution.getJavaScriptFilename());
    }

    @Test public void pendingActivationShowsProgressWithoutOpeningTheRepository() throws Exception {
        authenticateAdmin();var dispatcher=mock(ActivationDispatcher.class);when(dispatcher.active()).thenReturn(true);when(dispatcher.summary()).thenReturn("Applying and verifying the catalog.");
        try(var extensions=mockStatic(GeoServerExtensions.class)){
            extensions.when(()->GeoServerExtensions.bean("gitConfigActivationDispatcher")).thenReturn(dispatcher);
            var tester=new WicketTester(new TestApplication());
            try{
                tester.startPage(GitConfigPage.class);tester.assertInvisible("history");tester.assertInvisible("initialize");
                tester.assertLabel("activationStatus","Applying and verifying the catalog.");
                tester.assertLabel("catalogStatusNotice:statusTitle","Catalog activation in progress");
            }finally{tester.destroy();}
        }
    }

    @Test
    public void rendersExplicitInitializationWhenRepositoryDoesNotExist() throws Exception {
        Path root = temporary.newFolder("data").toPath();
        GeoServerResourceLoader loader = mock(GeoServerResourceLoader.class);
        when(loader.getBaseDirectory()).thenReturn(root.toFile());
        authenticateAdmin();

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            WicketTester tester = new WicketTester(new TestApplication());
            try {
                tester.startPage(GitConfigPage.class);
                tester.assertRenderedPage(GitConfigPage.class);
                tester.assertVisible("initialize");
                tester.assertInvisible("manager");
                assertNotNull(tester.getLastRenderedPage());
            } finally {
                tester.destroy();
            }
        }
    }

    @Test
    public void initializationRequiresExplicitConfirmation() throws Exception {
        Path root = temporary.newFolder("unconfirmed-data").toPath();
        GeoServerResourceLoader loader = mock(GeoServerResourceLoader.class);
        when(loader.getBaseDirectory()).thenReturn(root.toFile());
        authenticateAdmin();

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            WicketTester tester = new WicketTester(new TestApplication());
            try {
                tester.startPage(GitConfigPage.class);
                tester.newFormTester("initialize", false).submit();
                tester.assertErrorMessages("Confirmation required");
                assertTrue(Files.notExists(root.resolve(".git")));
            } finally {
                tester.destroy();
            }
        }
    }

    @Test
    public void confirmedInitializationCreatesRepository() throws Exception {
        Path root = temporary.newFolder("confirmed-data").toPath();
        GeoServerResourceLoader loader = mock(GeoServerResourceLoader.class);
        when(loader.getBaseDirectory()).thenReturn(root.toFile());
        authenticateAdmin();
        System.setProperty("geoserver.gitconfig.maintenance", "true");

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            WicketTester tester = new WicketTester(new TestApplication());
            try {
                tester.startPage(GitConfigPage.class);
                FormTester form = tester.newFormTester("initialize", false);
                form.setValue("confirm", true);
                form.submit();
                assertTrue(Files.isDirectory(root.resolve(".git")));
                tester.assertRenderedPage(GitConfigPage.class);
                tester.assertVisible("history");
            } finally {
                tester.destroy();
            }
        }
    }

    @Test
    public void rendersUserHistoryAndAdvancedDiagnosticsForExistingRepository() throws Exception {
        Path root = temporary.newFolder("versioned-data").toPath();
        try (GitConfig config = GitConfig.initialize(root, GeoServerPolicy.create(), new ConfigurationLifecycle() {})) {
            Files.writeString(root.resolve("global.xml"), "<global/>");
            config.commit("Initial catalog", new GitConfig.Identity("Admin", "admin@localhost"));
        }
        Files.writeString(root.resolve("global.xml"), "<global><changed/></global>");
        GeoServerResourceLoader loader = mock(GeoServerResourceLoader.class);
        when(loader.getBaseDirectory()).thenReturn(root.toFile());
        authenticateAdmin();

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            WicketTester tester = new WicketTester(new TestApplication());
            try {
                tester.startPage(GitConfigPage.class);
                tester.assertRenderedPage(GitConfigPage.class);
                tester.assertVisible("history");
                tester.assertVisible("advancedHistory");
                tester.assertVisible("manager");
                tester.assertInvisible("initialize");
                tester.assertVisible("catalogStatusNotice");
                tester.assertLabel("catalogStatusNotice:statusTitle", "Catalog changes are waiting to be saved");
                tester.assertLabel("history:activeBranch", "main");
                String response = tester.getLastResponseAsString();
                assertTrue(response.contains("catalog-history-status-pending"));
                assertTrue(response.contains("data-clean=\"false\""));
                assertTrue(response.contains("data-changes=\"1\""));
                tester.assertNoErrorMessage();
            } finally {
                tester.destroy();
            }
        }
    }

    @Test
    public void rendersCleanCatalogStatusAndShortVersion() throws Exception {
        Path root = temporary.newFolder("clean-versioned-data").toPath();
        try (GitConfig config = GitConfig.initialize(root, GeoServerPolicy.create(), new ConfigurationLifecycle() {})) {
            Files.writeString(root.resolve("global.xml"), "<global/>");
            config.commit("Initial catalog", new GitConfig.Identity("Admin", "admin@localhost"));
        }
        GeoServerResourceLoader loader = mock(GeoServerResourceLoader.class);
        when(loader.getBaseDirectory()).thenReturn(root.toFile());
        authenticateAdmin();

        try (MockedStatic<GeoServerExtensions> extensions = mockStatic(GeoServerExtensions.class)) {
            extensions.when(() -> GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            WicketTester tester = new WicketTester(new TestApplication());
            try {
                tester.startPage(GitConfigPage.class);
                tester.assertLabel("catalogStatusNotice:statusTitle", "Catalog configuration is fully saved");
                String response = tester.getLastResponseAsString();
                assertTrue(response.contains("catalog-history-status-clean"));
                assertTrue(response.contains("data-clean=\"true\""));
                assertTrue(response.matches("(?s).*data-hash=\"[0-9a-f]{8}\".*"));
            } finally {
                tester.destroy();
            }
        }
    }

    private static void authenticateAdmin() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        "admin", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))));
    }

    private static final class TestApplication extends GeoServerApplication {
        private final GeoServerSecurityManager security = mock(GeoServerSecurityManager.class);
        private final GeoServer geoserver = mock(GeoServer.class);
        private final Catalog catalog = mock(Catalog.class);

        TestApplication() {
            SecurityManagerConfig config = mock(SecurityManagerConfig.class);
            GeoServerSecurityFilterChain chain = mock(GeoServerSecurityFilterChain.class);
            when(security.getSecurityConfig()).thenReturn(config);
            when(config.getFilterChain()).thenReturn(chain);
            when(chain.filtersFor("/web/**")).thenReturn(List.of());
            GeoServerInfo global = mock(GeoServerInfo.class);
            when(geoserver.getGlobal()).thenReturn(global);
        }

        @Override protected void init() {
            getResourceSettings().getStringResourceLoaders().add(0, new GeoServerStringResourceLoader());
            getResourceSettings().getStringResourceLoaders().add(0, new IStringResourceLoader() {
                @Override public String loadStringResource(
                        Class<?> clazz, String key, Locale locale, String style, String variation) {
                    return key;
                }

                @Override public String loadStringResource(
                        Component component, String key, Locale locale, String style, String variation) {
                    return key;
                }
            });
        }
        @Override public <T> List<T> getBeansOfType(Class<T> type) { return List.of(); }
        @Override public GeoServerSecurityManager getSecurityManager() { return security; }
        @Override public GeoServer getGeoServer() { return geoserver; }
        @Override public Catalog getCatalog() { return catalog; }
        @Override public String versioned(String path) { return path; }
    }
}
