package dev.roman.claudeconfigdir;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/** Picks the config directory for an origin URL. Free of IDE classes so it can be unit-tested. */
final class ConfigDirResolver {
    private ConfigDirResolver() {}

    /**
     * The first mapping whose pattern occurs in {@code originUrl}, else {@code defaultDir}.
     * Null means leave the variable unset. {@code originUrl} is null outside a git repository.
     */
    static Path resolve(String originUrl, List<Mapping> mappings, String defaultDir, String userHome) {
        if (originUrl != null) {
            for (Mapping mapping : mappings) {
                String pattern = mapping.pattern == null ? "" : mapping.pattern.trim();
                if (!pattern.isEmpty() && originUrl.contains(pattern)) {
                    return expand(mapping.configDir, userHome);
                }
            }
        }
        return expand(defaultDir, userHome);
    }

    /**
     * Claude Code takes the variable as written, so {@code ~} must be expanded here.
     * Returns null for a blank or still-relative path.
     */
    static Path expand(String dir, String userHome) {
        String value = dir == null ? "" : dir.trim();
        if (value.isEmpty()) return null;
        Path path;
        if (value.equals("~")) {
            path = Paths.get(userHome);
        } else if (value.startsWith("~/") || value.startsWith("~\\")) {
            path = Paths.get(userHome, value.substring(2));
        } else {
            path = Paths.get(value);
        }
        return path.isAbsolute() ? path.normalize() : null;
    }
}
