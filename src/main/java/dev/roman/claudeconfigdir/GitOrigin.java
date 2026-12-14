package dev.roman.claudeconfigdir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads the origin URL from git's config files rather than spawning git on every terminal. */
final class GitOrigin {
    private GitOrigin() {}

    /** The url of remote "origin" for the repository containing {@code startDirectory}, or null. */
    static String originUrl(Path startDirectory) throws IOException {
        Path config = gitConfig(startDirectory);
        if (config == null) return null;
        boolean inOrigin = false;
        for (String raw : Files.readAllLines(config, StandardCharsets.UTF_8)) {
            String line = raw.trim();
            if (line.startsWith("[")) {
                inOrigin = line.startsWith("[remote \"origin\"]");
            } else if (inOrigin && line.startsWith("url")) {
                int eq = line.indexOf('=');
                if (eq > 0) return line.substring(eq + 1).trim();
            }
        }
        return null;
    }

    /**
     * The config of the nearest enclosing repository. Like git, it stops at the first {@code .git}
     * found. A {@code .git} file (linked worktree, submodule) points at the repository with
     * {@code gitdir:}, and a worktree's {@code commondir} points from there to the shared config.
     */
    private static Path gitConfig(Path startDirectory) throws IOException {
        for (Path dir = startDirectory.toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path dotGit = dir.resolve(".git");
            if (Files.isDirectory(dotGit)) return existing(dotGit.resolve("config"));
            if (Files.isRegularFile(dotGit)) {
                Path gitDir = pointer(dotGit, "gitdir:");
                if (gitDir == null) return null;
                Path commonDir = gitDir.resolve("commondir");
                Path configDir = Files.isRegularFile(commonDir) ? pointer(commonDir, "") : gitDir;
                return configDir == null ? null : existing(configDir.resolve("config"));
            }
        }
        return null;
    }

    /** The path a one-line pointer file names, resolved against the file's folder when relative. */
    private static Path pointer(Path file, String prefix) throws IOException {
        String line = Files.readString(file, StandardCharsets.UTF_8).trim();
        if (!line.startsWith(prefix)) return null;
        return file.getParent().resolve(line.substring(prefix.length()).trim()).normalize();
    }

    private static Path existing(Path config) {
        return Files.isRegularFile(config) ? config : null;
    }
}
