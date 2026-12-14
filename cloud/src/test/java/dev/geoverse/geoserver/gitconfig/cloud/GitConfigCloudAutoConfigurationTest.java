package dev.geoverse.geoserver.gitconfig.cloud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.ImportResource;
import org.springframework.mock.env.MockEnvironment;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import org.geoserver.config.GeoServer;
import java.util.ArrayDeque;
import java.time.Duration;

class GitConfigCloudAutoConfigurationTest {

    @Test
    void registersAutoConfigurationMetadata() throws IOException {
        try (var resource =
                getClass()
                        .getClassLoader()
                        .getResourceAsStream(
                                "META-INF/spring/"
                                        + "org.springframework.boot.autoconfigure.AutoConfiguration.imports")) {
            assertThat(resource).isNotNull();
            assertThat(new String(resource.readAllBytes(), StandardCharsets.UTF_8).trim())
                    .isEqualTo(GitConfigCloudAutoConfiguration.class.getName());
        }
    }

    @Test
    void activatesOnlyForExplicitCloudWebUiWithCorePluginPresent() {
        var type = GitConfigCloudAutoConfiguration.class;

        assertThat(type).hasAnnotation(AutoConfiguration.class);
        assertThat(type.getAnnotation(ConditionalOnClass.class).name())
                .contains(
                        "org.geoserver.config.GeoServer",
                        "org.geoserver.web.GeoServerApplication",
                        "dev.geoverse.geoserver.gitconfig.GitConfigPage");
        var property = type.getAnnotation(ConditionalOnProperty.class);
        assertThat(property.name())
                .containsExactly(
                        "geoserver.service.webui.enabled",
                        "geoserver.extension.gitconfig.enabled");
        assertThat(property.havingValue()).isEqualTo("true");
        assertThat(property.matchIfMissing()).isFalse();
        assertThat(type.getAnnotation(ImportResource.class).value())
                .containsExactly(
                        "classpath:/dev/geoverse/geoserver/gitconfig/applicationContext.xml");
    }

    @Test
    void acceptsOnlyDatadir() {
        var environment =
                new MockEnvironment()
                        .withProperty(GitConfigCloudBackendGuard.DATADIR_ENABLED, "true")
                        .withProperty(GitConfigCloudBackendGuard.PGCONFIG_ENABLED, "false");

        assertThat(GitConfigCloudAutoConfiguration.gitConfigCloudBackendGuard(environment))
                .isNotNull();
    }

    @Test
    void rejectsPgconfigEvenWhenDatadirIsAlsoEnabled() {
        var environment =
                new MockEnvironment()
                        .withProperty(GitConfigCloudBackendGuard.DATADIR_ENABLED, "true")
                        .withProperty(GitConfigCloudBackendGuard.PGCONFIG_ENABLED, "true");

        assertThatIllegalStateException()
                .isThrownBy(
                        () ->
                                GitConfigCloudAutoConfiguration.gitConfigCloudBackendGuard(
                                        environment))
                .withMessageContaining("cannot be enabled with pgconfig")
                .withMessageContaining("PostgreSQL");
    }

    @Test
    void rejectsMissingOrAmbiguousBackend() {
        assertThatIllegalStateException()
                .isThrownBy(
                        () ->
                                GitConfigCloudAutoConfiguration.gitConfigCloudBackendGuard(
                                        new MockEnvironment()))
                .withMessageContaining(GitConfigCloudBackendGuard.DATADIR_ENABLED)
                .withMessageContaining(GitConfigCloudBackendGuard.PGCONFIG_ENABLED);
    }

    @Test
    void rejectsNullEnvironment() {
        assertThatNullPointerException()
                .isThrownBy(() -> GitConfigCloudBackendGuard.from(null));
    }

    @Test
    void rejectsDisabledClusterEventBus() {
        for (String disabledProperty :
                new String[] {
                    GitConfigCloudBackendGuard.GEOSERVER_BUS_ENABLED,
                    GitConfigCloudBackendGuard.SPRING_CLOUD_BUS_ENABLED
                }) {
            var environment =
                    new MockEnvironment()
                            .withProperty(GitConfigCloudBackendGuard.DATADIR_ENABLED, "true")
                            .withProperty(disabledProperty, "false");

            assertThatIllegalStateException()
                    .isThrownBy(
                            () ->
                                    GitConfigCloudAutoConfiguration.gitConfigCloudBackendGuard(
                                            environment))
                    .withMessageContaining("ReloadEvent")
                    .withMessageContaining(disabledProperty);
        }
    }

    @Test
    void cloudLifecycleDefersReloadUntilTheRequestCanComplete() throws Exception {
        GeoServer geoServer = mock(GeoServer.class);
        var tasks = new ArrayDeque<Runnable>();
        var lifecycle = new GitConfigCloudLifecycle(geoServer, tasks::add, Duration.ZERO);

        lifecycle.afterActivation(
                new dev.geoverse.jgitconfig.ConfigurationLifecycle.Context("old", "new", "restore"));

        assertThat(tasks).hasSize(1);
        tasks.remove().run();
        verify(geoServer).reload();

        lifecycle.onRollback(
                new dev.geoverse.jgitconfig.ConfigurationLifecycle.Context("new", "old", "restore"));
        tasks.remove().run();
        verify(geoServer, times(2)).reload();
    }

    @Test
    void cloudLifecycleContainsAsynchronousReloadFailures() throws Exception {
        GeoServer geoServer = mock(GeoServer.class);
        doThrow(new Exception("reload failed")).when(geoServer).reload();
        var tasks = new ArrayDeque<Runnable>();
        var lifecycle = new GitConfigCloudLifecycle(geoServer, tasks::add, Duration.ZERO);
        lifecycle.afterActivation(
                new dev.geoverse.jgitconfig.ConfigurationLifecycle.Context("old", "new", "restore"));

        tasks.remove().run();
        verify(geoServer).reload();
    }

    @Test
    void cloudLifecycleRejectsMissingDependencies() {
        assertThatNullPointerException()
                .isThrownBy(() -> new GitConfigCloudLifecycle(null, Runnable::run));
        assertThatNullPointerException()
                .isThrownBy(() -> new GitConfigCloudLifecycle(mock(GeoServer.class), null));
        assertThatNullPointerException()
                .isThrownBy(
                        () ->
                                new GitConfigCloudLifecycle(
                                        mock(GeoServer.class), Runnable::run, null));
    }

    @Test
    void autoConfigurationCreatesDelayedCloudLifecycle() throws Exception {
        var tasks = new ArrayDeque<Runnable>();
        var configuration = new GitConfigCloudAutoConfiguration();
        var lifecycle = configuration.gitConfigLifecycle(mock(GeoServer.class), tasks::add);

        lifecycle.afterActivation(
                new dev.geoverse.jgitconfig.ConfigurationLifecycle.Context("old", "new", "restore"));

        assertThat(lifecycle).isInstanceOf(GitConfigCloudLifecycle.class);
        assertThat(tasks).isEmpty();
    }
}
