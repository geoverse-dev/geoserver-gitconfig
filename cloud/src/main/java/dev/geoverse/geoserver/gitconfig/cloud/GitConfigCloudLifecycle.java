package dev.geoverse.geoserver.gitconfig.cloud;

import dev.geoverse.jgitconfig.ConfigurationLifecycle;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.time.Duration;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.geoserver.config.GeoServer;

/** Runs the catalog reload after the Wicket mutation request releases its GeoServer locks. */
final class GitConfigCloudLifecycle implements ConfigurationLifecycle {
    private static final Logger LOGGER = Logger.getLogger(GitConfigCloudLifecycle.class.getName());

    private final GeoServer geoServer;
    private final Executor executor;
    private final Duration delay;

    GitConfigCloudLifecycle(GeoServer geoServer, Executor executor) {
        this(geoServer, executor, Duration.ofSeconds(2));
    }

    GitConfigCloudLifecycle(GeoServer geoServer, Executor executor, Duration delay) {
        this.geoServer = Objects.requireNonNull(geoServer, "geoServer");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.delay = Objects.requireNonNull(delay, "delay");
    }

    @Override
    public void afterActivation(Context context) {
        reloadAsynchronously(context.operation());
    }

    @Override
    public void onRollback(Context context) {
        reloadAsynchronously(context.operation() + " rollback");
    }

    private void reloadAsynchronously(String operation) {
        Executor reloadExecutor = delay.isZero()
                ? executor
                : CompletableFuture.delayedExecutor(delay.toMillis(), TimeUnit.MILLISECONDS, executor);
        reloadExecutor.execute(
                () -> {
                    try {
                        geoServer.reload();
                    } catch (Exception error) {
                        LOGGER.log(
                                Level.SEVERE,
                                "GeoServer Cloud catalog reload failed after " + operation,
                                error);
                    }
                });
    }
}
