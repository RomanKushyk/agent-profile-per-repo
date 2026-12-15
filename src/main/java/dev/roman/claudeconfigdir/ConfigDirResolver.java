package dev.roman.claudeconfigdir;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

/** Picks the config directory for an origin URL. Free of IDE classes so it can be unit-tested. */
final class ConfigDirResolver {
    private ConfigDirResolver() {}

    /**
     * The first mapping that matches {@code originUrl}, else {@code defaultDir}.
     * Null means leave the variable unset. {@code originUrl} is null outside a git repository.
     */
    static Path resolve(String originUrl, List<Mapping> mappings, String defaultDir, String userHome) {
        if (originUrl != null) {
            for (Mapping mapping : mappings) {
                String pattern = mapping.pattern == null ? "" : mapping.pattern.trim();
                if (!pattern.isEmpty() && matches(mapping.kind, pattern, originUrl)) {
                    return expand(mapping.configDir, userHome);
                }
            }
        }
        return expand(defaultDir, userHome);
    }

    private static boolean matches(Mapping.Kind kind, String pattern, String originUrl) {
        if (kind != Mapping.Kind.REPO_NAME) return originUrl.contains(pattern);
        // A name ("app") or a trailing path ("acme/app", "group/sub/app"), compared whole
        // segments at a time and ignoring case, as GitHub and GitLab treat repository paths.
        List<String> wanted = segments(pattern);
        List<String> path = repoPath(originUrl);
        if (wanted.isEmpty() || wanted.size() > path.size()) return false;
        int offset = path.size() - wanted.size();
        for (int i = 0; i < wanted.size(); i++) {
            if (!wanted.get(i).equalsIgnoreCase(path.get(offset + i))) return false;
        }
        return true;
    }

    /**
     * The repository path of a remote URL as segments, e.g. [acme, app] for both
     * {@code git@host:acme/app.git} and {@code https://host/acme/app}. Mirrors IntelliJ's
     * GitRemoteUrlUtil: an scp-like {@code host:path} is read as {@code host/path}.
     */
    static List<String> repoPath(String originUrl) {
        String url = originUrl.trim();
        int scheme = url.indexOf("://");
        if (scheme >= 0) {
            int pathStart = url.indexOf('/', scheme + 3);
            url = pathStart < 0 ? "" : url.substring(pathStart);
        } else {
            url = url.substring(url.indexOf(':') + 1);
        }
        return segments(url);
    }

    /** Non-empty {@code /}-separated parts, with a trailing {@code .git} dropped. */
    private static List<String> segments(String path) {
        String trimmed = path.replace('\\', '/').replaceAll("/+$", "");
        if (trimmed.endsWith(".git")) trimmed = trimmed.substring(0, trimmed.length() - 4);
        return Arrays.stream(trimmed.split("/")).filter(s -> !s.isEmpty()).toList();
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
