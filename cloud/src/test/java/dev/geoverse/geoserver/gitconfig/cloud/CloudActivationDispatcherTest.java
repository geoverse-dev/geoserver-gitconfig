package dev.geoverse.geoserver.gitconfig.cloud;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import dev.geoverse.geoserver.gitconfig.*;
import dev.geoverse.jgitconfig.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.ArrayDeque;
import org.geoserver.platform.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.core.context.SecurityContextHolder;

class CloudActivationDispatcherTest {
    @TempDir Path temporary;
    private static final GitConfig.Identity ID=new GitConfig.Identity("admin","admin@example.org");

    private void scenario(ActivationDispatcher.Kind kind,ConfigurationLifecycle lifecycle,boolean recover,boolean required) throws Exception {
        Path root=Files.createDirectory(temporary.resolve(java.util.UUID.randomUUID().toString()));
        String first,second,previous,previousBranch;
        try(var config=GitConfig.initialize(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})){
            Files.writeString(root.resolve("global.xml"),"<global/>");first=config.commit("first",ID).id();config.createBranch("old",first);
            Files.writeString(root.resolve("global.xml"),"<global><title>new</title></global>");second=config.commit("second",ID).id();
            if(kind==ActivationDispatcher.Kind.FAST_FORWARD)config.activateBranch("old");
            previous=config.info().commit();previousBranch=config.info().branch();
        }
        var tasks=new ArrayDeque<Runnable>();var dispatcher=new CloudActivationDispatcher(tasks::add,Duration.ZERO);
        var loader=mock(GeoServerResourceLoader.class);when(loader.getBaseDirectory()).thenReturn(root.toFile());
        try(var extensions=mockStatic(GeoServerExtensions.class)){
            extensions.when(()->GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            extensions.when(()->GeoServerExtensions.bean("gitConfigLifecycle")).thenReturn(lifecycle);
            extensions.when(()->GeoServerExtensions.bean("gitConfigActivationDispatcher")).thenReturn(dispatcher);
            var request=new ActivationDispatcher.Request(kind,kind==ActivationDispatcher.Kind.FAST_FORWARD?second:first,"old",previous,previousBranch,"restore",ID);
            dispatcher.submit(root,request);assertTrue(dispatcher.active());assertFalse(dispatcher.workerThread());
            assertThrows(IllegalStateException.class,()->dispatcher.submit(root,request));
            tasks.remove().run();assertFalse(dispatcher.active());assertNull(SecurityContextHolder.getContext().getAuthentication());
            try(var config=GitConfig.open(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})){
                assertEquals(required?ActivationState.Phase.RECOVERY_REQUIRED:recover?ActivationState.Phase.RECOVERED:ActivationState.Phase.VERIFIED,config.activationState().phase());
                if(recover||required)assertEquals(previous,config.info().commit());else assertTrue(dispatcher.summary().contains("completed successfully"));
            }
        }
    }
    @Test void executesEveryActivationOutsideTheRequestAndClearsSecurityContext() throws Exception {
        for(var kind:ActivationDispatcher.Kind.values())scenario(kind,new ConfigurationLifecycle(){},false,false);
    }
    @Test void failedActivationIsCompensatedAndFailedCompensationIsVisible() throws Exception {
        scenario(ActivationDispatcher.Kind.RESTORE,new ConfigurationLifecycle(){public void verifyActivation(Context c)throws Exception{throw new java.io.IOException("injected");}},true,false);
        scenario(ActivationDispatcher.Kind.RESTORE,new ConfigurationLifecycle(){
            public void afterActivation(Context c)throws Exception{throw new java.io.IOException("injected");}
            public void verifyRollback(Context c)throws Exception{throw new java.io.IOException("injected recovery failure");}
        },false,true);
    }
    @Test void executorRejectionNeverLeavesTheFixtureMarkedActive(){
        var dispatcher=new CloudActivationDispatcher(task->{throw new java.util.concurrent.RejectedExecutionException();},Duration.ZERO);
        assertThrows(java.util.concurrent.RejectedExecutionException.class,()->dispatcher.submit(temporary,new ActivationDispatcher.Request(ActivationDispatcher.Kind.RESTORE,"target","","previous","main","restore",ID)));
        assertFalse(dispatcher.active());assertTrue(dispatcher.summary().contains("not changed"));
    }

    @Test void changedRootsRevisionsBranchesAndTargetsAreRejectedBeforeMutation() throws Exception {
        for(int invalid=0;invalid<4;invalid++){
            Path root=Files.createDirectory(temporary.resolve("stale-"+invalid));String current;
            try(var config=GitConfig.initialize(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})){
                Files.writeString(root.resolve("global.xml"),"<global/>");current=config.commit("initial",ID).id();config.createBranch("old",current);
            }
            var tasks=new ArrayDeque<Runnable>();var dispatcher=new CloudActivationDispatcher(tasks::add,Duration.ZERO);
            var loader=mock(GeoServerResourceLoader.class);when(loader.getBaseDirectory()).thenReturn(root.toFile());
            try(var extensions=mockStatic(GeoServerExtensions.class)){
                extensions.when(()->GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
                extensions.when(()->GeoServerExtensions.bean("gitConfigLifecycle")).thenReturn(new ConfigurationLifecycle(){});
                extensions.when(()->GeoServerExtensions.bean("gitConfigActivationDispatcher")).thenReturn(dispatcher);
                Path requested=invalid==0?Files.createDirectory(temporary.resolve("other-root")):root;
                var request=new ActivationDispatcher.Request(ActivationDispatcher.Kind.BRANCH,invalid==3?"wrong-target":current,"old",invalid==1?"wrong-previous":current,invalid==2?"wrong-branch":"main","",ID);
                dispatcher.submit(requested,request);tasks.remove().run();assertFalse(dispatcher.active());assertTrue(dispatcher.summary().contains("rejected"));
                try(var config=GitConfig.open(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})){assertEquals(current,config.info().commit());}
            }
        }
    }
}
