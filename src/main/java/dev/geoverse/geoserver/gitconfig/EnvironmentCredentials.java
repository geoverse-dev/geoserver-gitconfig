package dev.geoverse.geoserver.gitconfig;

import dev.geoverse.jgitconfig.GitConfig;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Function;

/** Reads secrets on demand; instances never retain the environment or its values. */
public final class EnvironmentCredentials {
    private EnvironmentCredentials() {}

    public static GitConfig.Credentials read(String remote) {
        return read(remote, System::getenv);
    }

    static GitConfig.Credentials read(String remote, Function<String, String> environment) {
        Objects.requireNonNull(environment);
        String configured = environment.apply("GEOSERVER_GITCONFIG_REMOTE_NAME");
        if (configured == null || configured.isBlank()) configured = "origin";
        if (!configured.equals(remote)) {
            throw new SecurityException("Remote credentials are not configured for this remote");
        }
        String username = environment.apply("GEOSERVER_GITCONFIG_REMOTE_USERNAME");
        String password = environment.apply("GEOSERVER_GITCONFIG_REMOTE_TOKEN");
        if ((username == null || username.isBlank()) && (password == null || password.isBlank())) return null;
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new SecurityException("Remote credentials are incomplete");
        }
        char[] secret = password.toCharArray();
        try { return new GitConfig.Credentials(username, secret); }
        finally { Arrays.fill(secret, '\0'); }
    }
}
