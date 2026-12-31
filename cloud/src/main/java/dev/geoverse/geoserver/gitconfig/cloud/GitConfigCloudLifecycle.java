package dev.geoverse.geoserver.gitconfig.cloud;

import dev.geoverse.geoserver.gitconfig.VerifiedCatalogLifecycle;
import java.nio.file.Path;
import org.geoserver.config.GeoServer;

/** Reload/checks remain synchronous inside the off-request activation transaction. */
final class GitConfigCloudLifecycle extends VerifiedCatalogLifecycle {
    private final CloudConvergenceVerifier consumers;
    GitConfigCloudLifecycle(GeoServer geoServer,Path root,CloudConvergenceVerifier consumers) {
        super(geoServer,root);this.consumers=java.util.Objects.requireNonNull(consumers);
    }
    @Override public void beforeActivation(Context context) throws Exception {consumers.requireConfigured();super.beforeActivation(context);}
    @Override public void verifyActivation(Context context) throws Exception {super.verifyActivation(context);consumers.verify();}
    @Override public void verifyRollback(Context context) throws Exception {super.verifyRollback(context);consumers.verify();}
}
