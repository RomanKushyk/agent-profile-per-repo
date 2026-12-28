package dev.roman.claudeconfigdir;

import java.io.IOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Air reads Claude Code's sessions from {@code ~/.claude} whatever CLAUDE_CONFIG_DIR says, so the
 * chosen account's folders are linked there. Windows only: the links are directory junctions,
 * which need no administrator rights. Nothing here deletes a folder that has anything in it.
 */
final class AirHistoryLinks {
    private static final String SESSIONS = "sessions";
    private static final String PROJECTS = "projects";
    /** Beyond this, Claude Code may shorten the folder name in a way Air does not expect. */
    private static final int MAX_NAME_LENGTH = 200;

    private AirHistoryLinks() {}

    /** A junction the plugin made, stored in the settings file so that only those are removed. */
    public static final class Link {
        public String path = "";
        public String target = "";

        public Link() {}

        Link(Path path, Path target) {
            this.path = path.toString();
            this.target = target.toString();
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Link other
                    && Objects.equals(path, other.path)
                    && Objects.equals(target, other.target);
        }

        @Override
        public int hashCode() {
            return Objects.hash(path, target);
        }
    }

    /** Why {@code account} cannot be shown in Air, or null when it can. A blank account is off. */
    static String accountProblem(String account, List<Mapping> mappings, String defaultDir, String userHome) {
        Path chosen = ConfigDirResolver.expand(account, userHome);
        if (chosen == null) return null;
        Path claudeHome = Path.of(userHome, ".claude");
        Path fallback = ConfigDirResolver.expand(defaultDir, userHome);
        if (fallback == null) {
            return "Showing an account's sessions in Air needs a default directory: without one, "
                    + "other repositories use ~/.claude, where the links are made.";
        }
        List<Path> used = Stream.concat(
                mappings.stream().map(m -> ConfigDirResolver.expand(m.configDir, userHome)),
                Stream.of(fallback)).toList();
        if (used.contains(claudeHome)) {
            return "Showing an account's sessions in Air needs ~/.claude to be free: "
                    + "no row and no default directory may use it.";
        }
        return used.contains(chosen) ? null
                : "The account shown in Air must be the directory of a row or the default directory.";
    }

    /**
     * Links {@code account}'s running sessions and the history of the project in
     * {@code workingDirectory} into {@code claudeHome}. Sessions come first and are required:
     * Air shows a session with history but no running record as finished.
     */
    static void link(Path claudeHome, Path account, String workingDirectory, Consumer<Link> created)
            throws IOException {
        if (cmdWouldInterpret(claudeHome) || cmdWouldInterpret(account)) return;
        if (!ensureLink(claudeHome.resolve(SESSIONS), account.resolve(SESSIONS), true, created)) return;
        String name = projectFolderName(workingDirectory);
        if (name == null) return;
        ensureLink(claudeHome.resolve(PROJECTS).resolve(name), account.resolve(PROJECTS).resolve(name), false, created);
    }

    /**
     * Removes the recorded links that still lead where they did, and returns those that could not
     * be removed. Air expects the sessions folder, so an empty one takes the link's place.
     */
    static List<Link> unlink(List<Link> links) {
        List<Link> failed = new ArrayList<>();
        for (Link link : links) {
            Path path = Path.of(link.path);
            try {
                if (!isJunction(path) || !leadsTo(path, Path.of(link.target))) continue;
                Files.delete(path);
                if (path.endsWith(SESSIONS)) Files.createDirectory(path);
            } catch (IOException e) {
                failed.add(link);
            }
        }
        return failed;
    }

    /** Claude Code's folder name for a project, or null when Air might expect a different one. */
    static String projectFolderName(String workingDirectory) {
        if (workingDirectory.length() >= MAX_NAME_LENGTH
                || !workingDirectory.chars().allMatch(c -> c < 128)) {
            return null;
        }
        return workingDirectory.replaceAll("[^a-zA-Z0-9]", "-");
    }

    /** True when {@code path} is a junction to {@code target}, made now or before. */
    private static boolean ensureLink(Path path, Path target, boolean replaceEmpty, Consumer<Link> created)
            throws IOException {
        if (!Files.isDirectory(target)) return false;
        boolean replaced = false;
        if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            if (isJunction(path)) return leadsTo(path, target);
            if (!replaceEmpty || !Files.isDirectory(path)) return false;
            try {
                Files.delete(path);
            } catch (DirectoryNotEmptyException e) {
                return false;
            }
            replaced = true;
        }
        Files.createDirectories(path.getParent());
        try {
            createJunction(path, target);
        } catch (IOException e) {
            if (replaced) Files.createDirectories(path);
            throw e;
        }
        created.accept(new Link(path, target));
        return true;
    }

    /** Java has no API for junctions, and its symbolic links need extra rights on Windows. */
    static void createJunction(Path path, Path target) throws IOException {
        // Quoted here, since cmd also splits on characters ProcessBuilder does not quote for.
        Process process = new ProcessBuilder("cmd", "/d", "/c", "mklink", "/J", quote(path), quote(target))
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        try {
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("mklink timed out for " + path);
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while linking " + path, e);
        }
        if (process.exitValue() != 0) throw new IOException("mklink failed for " + path);
    }

    private static String quote(Path path) {
        return "\"" + path + "\"";
    }

    private static boolean cmdWouldInterpret(Path path) {
        return path.toString().chars().anyMatch(c -> "&|<>^%\"".indexOf(c) >= 0);
    }

    /** Java reports a junction as "other", not as a symbolic link. */
    private static boolean isJunction(Path path) {
        try {
            return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isOther();
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean leadsTo(Path link, Path target) throws IOException {
        if (!Files.exists(link)) return !Files.exists(target);
        return Files.exists(target) && Files.isSameFile(link, target);
    }
}
