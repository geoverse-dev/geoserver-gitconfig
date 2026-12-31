package dev.geoverse.geoserver.gitconfig;

import static org.junit.Assert.*;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class EnvironmentCredentialsTest {
    @Test public void processEnvironmentDoesNotAuthorizeAnUnconfiguredRemote() {
        assertThrows(SecurityException.class, () -> EnvironmentCredentials.read(null));
    }
    private Map<String, String> configured() {
        return new HashMap<>(Map.of(
                "GEOSERVER_GITCONFIG_REMOTE_NAME", "origin",
                "GEOSERVER_GITCONFIG_REMOTE_USERNAME", "test-user",
                "GEOSERVER_GITCONFIG_REMOTE_TOKEN", "test-only-token"));
    }

    @Test public void readsFreshSecretsForEachOperationAndDoesNotRetainThem() {
        var values = configured();
        try (var first = EnvironmentCredentials.read("origin", values::get)) {
            assertEquals("test-user", first.username());
            assertArrayEquals("test-only-token".toCharArray(), first.password());
        }
        values.put("GEOSERVER_GITCONFIG_REMOTE_TOKEN", "rotated-test-only");
        try (var next = EnvironmentCredentials.read("origin", values::get)) {
            assertArrayEquals("rotated-test-only".toCharArray(), next.password());
        }
    }

    @Test public void rejectsOtherRemotesAndIncompleteEnvironmentWithoutLeakingValues() {
        var values = configured();
        var initial = values;
        for (String name : new String[]{null, "", "other"}) {
            var failure = assertThrows(SecurityException.class, () -> EnvironmentCredentials.read(name, initial::get));
            assertFalse(failure.toString().contains("test-only-token"));
        }
        for (String key : configured().keySet()) {
            if (key.equals("GEOSERVER_GITCONFIG_REMOTE_NAME")) continue;
            for (String value : new String[]{null, "", " "}) {
                values = configured();
                values.put(key, value);
                var snapshot = values;
                assertThrows(SecurityException.class, () -> EnvironmentCredentials.read("origin", snapshot::get));
            }
        }
    }

    @Test public void anonymousAccessAndDefaultOriginNeedNoSecrets() {
        assertNull(EnvironmentCredentials.read("origin", key -> null));
        assertNull(EnvironmentCredentials.read("origin", key -> " "));
        var values=configured();values.remove("GEOSERVER_GITCONFIG_REMOTE_NAME");
        try(var credentials=EnvironmentCredentials.read("origin",values::get)) { assertEquals("test-user",credentials.username()); }
    }
}
