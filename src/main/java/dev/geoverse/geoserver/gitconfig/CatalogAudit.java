package dev.geoverse.geoserver.gitconfig;

import dev.geoverse.jgitconfig.ConfigurationLifecycle.AuditEvent;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.springframework.security.core.context.SecurityContextHolder;

/** Bounded local audit metadata. Operational log retention/export belongs to the deployment. */
public final class CatalogAudit {
    private CatalogAudit() {}
    private static String json(String value) {
        if (value == null) return "null";
        var output = new StringBuilder("\"");
        value.codePoints().limit(256).forEach(c -> {
            if (c == '"' || c == '\\') output.append('\\').append((char) c);
            else if (c < 32) output.append(String.format("\\u%04x", c));
            else output.appendCodePoint(c);
        });
        return output.append('"').toString();
    }
    public static void append(Path root, AuditEvent event) throws Exception {
        Path metadata = root.resolve(".git");
        if (!Files.isDirectory(metadata, LinkOption.NOFOLLOW_LINKS)) throw new java.io.IOException("Audit metadata directory is unavailable");
        Path log = metadata.resolve("gitconfig-audit.jsonl");
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) throw new SecurityException("Authenticated audit actor required");
        String line = "{\"timestamp\":" + json(event.timestamp().toString()) + ",\"user\":" + json(authentication.getName())
                + ",\"action\":" + json(event.action()) + ",\"revision\":" + json(event.revision())
                + ",\"outcome\":" + json(event.outcome()) + "}\n";
        try (var channel = FileChannel.open(log, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND, LinkOption.NOFOLLOW_LINKS); var lock = channel.lock()) {
            if (channel.size() > 8 * 1024 * 1024) throw new java.io.IOException("Archive the audit log before further operations");
            var bytes = ByteBuffer.wrap(line.getBytes(StandardCharsets.UTF_8));
            while (bytes.hasRemaining()) channel.write(bytes);
            channel.force(false);
        }
    }
}
