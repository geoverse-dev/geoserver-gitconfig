package dev.geoverse.geoserver.gitconfig.cloud;

import dev.geoverse.geoserver.gitconfig.ActivationDispatcher;
import dev.geoverse.geoserver.gitconfig.GeoServerHost;
import dev.geoverse.jgitconfig.ActivationState;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/** Queues the whole transaction so synchronous reload/verification can fail back into the core. */
final class CloudActivationDispatcher implements ActivationDispatcher {
    private final Executor executor;
    private final Duration delay;
    private final ThreadLocal<Boolean> worker=ThreadLocal.withInitial(()->false);
    private volatile boolean active;
    private volatile String summary="";

    CloudActivationDispatcher(Executor executor,Duration delay){this.executor=Objects.requireNonNull(executor);this.delay=Objects.requireNonNull(delay);}
    @Override public boolean active(){return active;}
    @Override public boolean workerThread(){return worker.get();}
    @Override public String summary(){return summary;}

    @Override public synchronized void submit(Path root,Request request) {
        if(active)throw new IllegalStateException("Another activation is pending");
        active=true;summary="Applying and verifying the catalog. Keep maintenance isolation in place.";
        try {
            Executor scheduler=delay.isZero()?executor:CompletableFuture.delayedExecutor(delay.toMillis(),TimeUnit.MILLISECONDS,executor);
            scheduler.execute(()->execute(root,request));
        }catch(RuntimeException rejected){active=false;summary="Activation could not be scheduled; the catalog has not changed.";throw rejected;}
    }

    private void execute(Path root,Request request){
        worker.set(true);
        var security=SecurityContextHolder.createEmptyContext();
        security.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(request.actor().name(),null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))));
        SecurityContextHolder.setContext(security);
        try(var config=new GeoServerHost().open()){
            if(!root.toRealPath().equals(config.info().root()) || !Objects.equals(request.previousCommit(),config.info().commit())
                    || !Objects.equals(request.previousBranch(),config.info().branch()))throw new IllegalStateException("Catalog changed after confirmation");
            switch(request.kind()){
                case RESTORE -> config.restore(request.target(),request.message(),request.actor());
                case FAST_FORWARD -> config.fastForward(request.target(),request.actor());
                case CHECKOUT -> config.checkout(request.target());
                case BRANCH -> {
                    if(!config.history("refs/heads/"+request.branch(),1).get(0).id().equals(request.target()))throw new IllegalStateException("Branch changed after confirmation");
                    config.activateBranch(request.branch());
                }
            }
            if(!config.status().clean())config.commit("Record verified catalog reload normalization",request.actor());
            summary="Catalog activation and configured consumer checks completed successfully.";
        }catch(Exception failure){
            summary="Activation failed. Keep maintenance isolation and review recovery status.";
            try(var config=new GeoServerHost().open()){
                ActivationState state=config.activationState();
                if(state.phase()==ActivationState.Phase.RECOVERED)summary="Activation failed; the previous catalog was recovered and verified. Review pending changes before ending maintenance.";
                else if(state.requiresRecovery())summary="Recovery requires administrator attention. Keep maintenance isolation in place.";
                else if(!state.requiresRecovery())summary="Activation was rejected; review the selected version and local state.";
            }catch(Exception ignored){summary="Recovery requires administrator attention. Keep maintenance isolation in place.";}
        }finally{SecurityContextHolder.clearContext();worker.remove();active=false;}
    }
}
