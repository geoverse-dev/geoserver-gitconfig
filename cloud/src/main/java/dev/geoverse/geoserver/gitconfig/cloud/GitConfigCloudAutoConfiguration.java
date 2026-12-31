package dev.geoverse.geoserver.gitconfig.cloud;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ImportResource;
import org.springframework.core.env.Environment;
import java.util.concurrent.Executor;
import org.geoserver.config.GeoServer;
import dev.geoverse.jgitconfig.ConfigurationLifecycle;
import org.springframework.beans.factory.annotation.Qualifier;
import org.geoserver.platform.GeoServerResourceLoader;

/** Activates GeoServer GitConfig only on a GeoServer Cloud datadir Web UI service. */
@AutoConfiguration(
        afterName = {
            "org.geoserver.cloud.autoconfigure.catalog.backend.datadir.DataDirectoryAutoConfiguration",
            "org.geoserver.cloud.autoconfigure.catalog.backend.pgconfig.PgconfigBackendAutoConfiguration"
        })
@ConditionalOnClass(
        name = {
            "org.geoserver.config.GeoServer",
            "org.geoserver.web.GeoServerApplication",
            "dev.geoverse.geoserver.gitconfig.GitConfigPage"
        })
@ConditionalOnProperty(
        name = {
            "geoserver.service.webui.enabled",
            "geoserver.extension.gitconfig.enabled"
        },
        havingValue = "true",
        matchIfMissing = false)
@ImportResource("classpath:/dev/geoverse/geoserver/gitconfig/applicationContext.xml")
public class GitConfigCloudAutoConfiguration {

    @Bean
    static GitConfigCloudBackendGuard gitConfigCloudBackendGuard(Environment environment) {
        return GitConfigCloudBackendGuard.from(environment).validate();
    }

    @Bean("gitConfigLifecycle")
    ConfigurationLifecycle gitConfigLifecycle(
            GeoServer geoServer, GeoServerResourceLoader loader,Environment environment) throws Exception {
        return new GitConfigCloudLifecycle(geoServer,loader.getBaseDirectory().toPath().toRealPath(),new CloudConvergenceVerifier(environment,geoServer));
    }

    @Bean("gitConfigActivationDispatcher")
    dev.geoverse.geoserver.gitconfig.ActivationDispatcher gitConfigActivationDispatcher(@Qualifier("applicationTaskExecutor") Executor executor){
        return new CloudActivationDispatcher(executor,java.time.Duration.ofSeconds(2));
    }
}
