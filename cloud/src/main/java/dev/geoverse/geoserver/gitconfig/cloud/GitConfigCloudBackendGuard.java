package dev.geoverse.geoserver.gitconfig.cloud;

import java.util.Objects;
import org.springframework.core.env.Environment;

/** Fails startup unless GeoServer Cloud is using exactly the data-directory backend. */
final class GitConfigCloudBackendGuard {

    static final String DATADIR_ENABLED = "geoserver.backend.data-directory.enabled";
    static final String PGCONFIG_ENABLED = "geoserver.backend.pgconfig.enabled";
    static final String GEOSERVER_BUS_ENABLED = "geoserver.bus.enabled";
    static final String SPRING_CLOUD_BUS_ENABLED = "spring.cloud.bus.enabled";

    private final boolean datadirEnabled;
    private final boolean pgconfigEnabled;
    private final boolean geoServerBusEnabled;
    private final boolean springCloudBusEnabled;

    GitConfigCloudBackendGuard(
            boolean datadirEnabled,
            boolean pgconfigEnabled,
            boolean geoServerBusEnabled,
            boolean springCloudBusEnabled) {
        this.datadirEnabled = datadirEnabled;
        this.pgconfigEnabled = pgconfigEnabled;
        this.geoServerBusEnabled = geoServerBusEnabled;
        this.springCloudBusEnabled = springCloudBusEnabled;
    }

    static GitConfigCloudBackendGuard from(Environment environment) {
        Objects.requireNonNull(environment, "environment");
        return new GitConfigCloudBackendGuard(
                environment.getProperty(DATADIR_ENABLED, Boolean.class, false),
                environment.getProperty(PGCONFIG_ENABLED, Boolean.class, false),
                environment.getProperty(GEOSERVER_BUS_ENABLED, Boolean.class, true),
                environment.getProperty(SPRING_CLOUD_BUS_ENABLED, Boolean.class, true));
    }

    GitConfigCloudBackendGuard validate() {
        if (pgconfigEnabled) {
            throw new IllegalStateException(
                    "GeoServer GitConfig requires the data-directory catalog backend and cannot be enabled with pgconfig. "
                            + "pgconfig stores catalog configuration in PostgreSQL, outside the Git-versionable data directory.");
        }
        if (!datadirEnabled) {
            throw new IllegalStateException(
                    "GeoServer GitConfig requires exactly one supported catalog backend: set "
                            + DATADIR_ENABLED
                            + "=true and keep "
                            + PGCONFIG_ENABLED
                            + "=false.");
        }
        if (!geoServerBusEnabled || !springCloudBusEnabled) {
            throw new IllegalStateException(
                    "GeoServer GitConfig on GeoServer Cloud requires the GeoServer event bus and Spring Cloud Bus "
                            + "so every catalog-consuming service receives the standard ReloadEvent after a restore. "
                            + "Keep "
                            + GEOSERVER_BUS_ENABLED
                            + "=true and "
                            + SPRING_CLOUD_BUS_ENABLED
                            + "=true.");
        }
        return this;
    }
}
