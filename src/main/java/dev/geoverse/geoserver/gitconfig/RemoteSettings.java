package dev.geoverse.geoserver.gitconfig;

import dev.geoverse.jgitconfig.RemoteAccessPolicy;
import java.net.URI;
import java.util.Set;
import java.util.function.Function;

/** Non-secret deployment settings, read afresh for each host request. */
public record RemoteSettings(String name, String url, boolean publish, boolean update) {
    public RemoteSettings {
        if (name == null || !name.matches("[A-Za-z0-9][A-Za-z0-9._-]*")) throw new SecurityException("Invalid configured remote name");
        policy(url);
    }

    public static RemoteSettings load() { return load(System::getenv); }

    static RemoteSettings load(Function<String,String> environment) {
        String url = environment.apply("GEOSERVER_GITCONFIG_REMOTE_URL");
        if (url == null || url.isBlank()) return null;
        String name = environment.apply("GEOSERVER_GITCONFIG_REMOTE_NAME");
        return new RemoteSettings(name == null || name.isBlank() ? "origin" : name, url,
                "true".equals(environment.apply("GEOSERVER_GITCONFIG_REMOTE_PUBLISH")),
                "true".equals(environment.apply("GEOSERVER_GITCONFIG_REMOTE_UPDATE")));
    }

    private static RemoteAccessPolicy policy(String url) {
        RemoteAccessPolicy policy = new RemoteAccessPolicy(Set.of(url), 30);
        if (!"https".equals(URI.create(url).getScheme())) throw new SecurityException("GeoServer remotes require HTTPS");
        return policy;
    }

    public RemoteAccessPolicy policy() { return policy(url); }
}
