package dev.geoverse.geoserver.gitconfig;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import dev.geoverse.jgitconfig.*;
import dev.geoverse.jgitconfig.wicket.ConfigHost.Access;
import java.nio.file.*;
import java.time.Instant;
import java.util.List;
import org.geoserver.config.GeoServer;
import org.geoserver.catalog.Catalog;
import org.geoserver.platform.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import org.mockito.MockedStatic;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

public class ActivationHostTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private final GitConfig.Identity actor=new GitConfig.Identity("admin","admin@example.org");
    @After public void cleanup(){SecurityContextHolder.clearContext();System.clearProperty("geoserver.gitconfig.maintenance");}
    private void authenticate(){
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("admin",null,List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))));
        System.setProperty("geoserver.gitconfig.maintenance","true");
    }
    private static final class Dispatcher implements ActivationDispatcher {
        boolean active,worker;Request request;
        public void submit(Path root,Request value){request=value;active=true;}
        public boolean active(){return active;}
        public boolean workerThread(){return worker;}
        public String summary(){return active?"Activation pending":"";}
    }

    @Test public void queuesImmutableTargetsAndBlocksConcurrentRequests() throws Exception {
        authenticate();Path root=temp.newFolder("data").toPath();var loader=mock(GeoServerResourceLoader.class);when(loader.getBaseDirectory()).thenReturn(root.toFile());
        var dispatcher=new Dispatcher();
        try(var config=GitConfig.initialize(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){});
            MockedStatic<GeoServerExtensions> extensions=mockStatic(GeoServerExtensions.class)){
            extensions.when(()->GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            extensions.when(()->GeoServerExtensions.bean("gitConfigActivationDispatcher")).thenReturn(dispatcher);
            Files.writeString(root.resolve("global.xml"),"<global/>");String old=config.commit("old",actor).id();
            config.createBranch("old",old);Files.writeString(root.resolve("global.xml"),"<global><title>new</title></global>");String current=config.commit("new",actor).id();
            var host=new GeoServerHost();host.restore(config,old,"restore");
            assertEquals(old,dispatcher.request.target());assertEquals(current,dispatcher.request.previousCommit());assertEquals("main",dispatcher.request.previousBranch());
            assertEquals("Activation pending",host.activationSummary());assertTrue(host.activationPending());
            assertThrows(SecurityException.class,()->host.authorize(Access.WRITE));assertThrows(IllegalStateException.class,host::open);
            dispatcher.worker=true;host.authorize(Access.WRITE);try(var opened=host.open()){assertEquals(current,opened.info().commit());}
            dispatcher.active=false;dispatcher.worker=false;
            host.checkout(config,old);assertEquals(ActivationDispatcher.Kind.CHECKOUT,dispatcher.request.kind());dispatcher.active=false;
            host.activateBranch(config,"old");assertEquals(ActivationDispatcher.Kind.BRANCH,dispatcher.request.kind());dispatcher.active=false;
            Files.writeString(root.resolve("global.xml"),"<global>dirty</global>");assertThrows(IllegalStateException.class,()->host.restore(config,old,"restore"));
        }
    }

    @Test public void localModeRestoresAndDisplaysDurableVerificationState() throws Exception {
        authenticate();Path root=temp.newFolder("local").toPath();var loader=mock(GeoServerResourceLoader.class);when(loader.getBaseDirectory()).thenReturn(root.toFile());
        var server=mock(GeoServer.class);when(server.getCatalog()).thenReturn(mock(Catalog.class));
        try(MockedStatic<GeoServerExtensions> extensions=mockStatic(GeoServerExtensions.class)){
            extensions.when(()->GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);extensions.when(()->GeoServerExtensions.bean(GeoServer.class)).thenReturn(server);
            var host=new GeoServerHost();host.initialize();
            try(var config=host.open()){
                Files.writeString(root.resolve("global.xml"),"<global/>");String old=config.commit("old",actor).id();config.createBranch("old",old);
                Files.writeString(root.resolve("global.xml"),"<global><title>new</title></global>");config.commit("new",actor);
                host.restore(config,old,"restore");assertTrue(host.activationSummary().contains("verified"));
                host.checkout(config,old);host.activateBranch(config,"old");
            }
            Path journal=root.resolve(".git/gitconfig-activation.properties");
            for(String phase:List.of("NONE","RECOVERED","FAILED","RECOVERY_REQUIRED")){
                Files.writeString(journal,"phase="+phase+"\nupdated=2026-12-31T00:00:00Z\n");
                String summary=host.activationSummary();assertEquals(phase.equals("NONE"),summary.isEmpty());
            }
            Files.writeString(journal,"invalid");assertTrue(host.activationSummary().contains("administrator review"));
        }
    }

    @Test public void remoteActivationUsesAnImmutableFetchedCommitAndDoesNotRetainCredentials() throws Exception {
        authenticate();Path root=temp.newFolder("remote").toPath();var loader=mock(GeoServerResourceLoader.class);when(loader.getBaseDirectory()).thenReturn(root.toFile());
        var dispatcher=new Dispatcher();var config=mock(GitConfig.class);
        when(config.remotes()).thenReturn(List.of(new GitConfig.Remote("origin","https://example.org/config")));
        when(config.info()).thenReturn(new GitConfig.RepositoryInfo(root,"main","previous"));
        var info=config.info();when(config.status()).thenReturn(new GitConfig.Status(info,List.of(),true));
        when(config.history("refs/remotes/origin/main",1)).thenReturn(List.of(new GitConfig.Commit("immutable-target","test",Instant.now(),"target")));
        try(MockedStatic<GeoServerExtensions> extensions=mockStatic(GeoServerExtensions.class);MockedStatic<RemoteSettings> settings=mockStatic(RemoteSettings.class,CALLS_REAL_METHODS);MockedStatic<EnvironmentCredentials> credentials=mockStatic(EnvironmentCredentials.class)){
            extensions.when(()->GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);extensions.when(()->GeoServerExtensions.bean("gitConfigActivationDispatcher")).thenReturn(dispatcher);
            settings.when(RemoteSettings::load).thenReturn(new RemoteSettings("origin","https://example.org/config",true,true));
            var host=new GeoServerHost();host.updateFromRemote(config,"origin","main");assertEquals("immutable-target",dispatcher.request.target());
            assertEquals(ActivationDispatcher.Kind.FAST_FORWARD,dispatcher.request.kind());verify(config).fetch("origin",null);
            dispatcher.active=false;extensions.when(()->GeoServerExtensions.bean("gitConfigActivationDispatcher")).thenReturn(null);
            host.updateFromRemote(config,"origin","main");verify(config).fastForward(eq("immutable-target"),any(GitConfig.Identity.class));
        }
    }
}
