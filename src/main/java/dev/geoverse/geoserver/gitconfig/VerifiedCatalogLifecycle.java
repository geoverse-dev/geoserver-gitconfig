package dev.geoverse.geoserver.gitconfig;

import dev.geoverse.jgitconfig.ConfigurationLifecycle;
import java.nio.file.Path;
import org.geoserver.config.GeoServer;

/** Synchronous hooks. A Cloud host must call the whole activation outside Wicket requests. */
public class VerifiedCatalogLifecycle implements ConfigurationLifecycle {
    protected final GeoServer geoServer;
    private final Path root;

    public VerifiedCatalogLifecycle(GeoServer geoServer,Path root) { this.geoServer=java.util.Objects.requireNonNull(geoServer);this.root=java.util.Objects.requireNonNull(root); }
    @Override public void beforeActivation(Context context) throws Exception {
        new GeoServerHost().authorize(dev.geoverse.jgitconfig.wicket.ConfigHost.Access.WRITE);
        CatalogSnapshot.read(root,context.previousCommit());
        CatalogSnapshot.read(root,context.targetCommit());
    }
    @Override public void afterActivation(Context context) throws Exception { geoServer.reload(); }
    @Override public void verifyActivation(Context context) throws Exception { CatalogSnapshot.read(root,context.targetCommit()).verify(geoServer.getCatalog()); }
    @Override public void onRollback(Context context) throws Exception { geoServer.reload(); }
    @Override public void verifyRollback(Context context) throws Exception { CatalogSnapshot.read(root,context.previousCommit()).verify(geoServer.getCatalog()); }
}
