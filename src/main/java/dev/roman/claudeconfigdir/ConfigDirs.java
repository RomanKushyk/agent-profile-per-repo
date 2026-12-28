package dev.roman.claudeconfigdir;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The config directories the settings page offers. Free of IDE classes so it can be unit-tested. */
final class ConfigDirs {
    private ConfigDirs() {}

    /**
     * The {@code ~/.claude*} directories Claude Code has started in: it writes a {@code .claude.json}
     * into each. Only the file's presence is checked. {@code ~/.claude} itself is not listed, being
     * what Claude Code uses when nothing is set.
     */
    static List<String> find(Path home) {
        List<String> found = new ArrayList<>();
        try (DirectoryStream<Path> dirs = Files.newDirectoryStream(home, ".claude?*")) {
            for (Path dir : dirs) {
                if (Files.isRegularFile(dir.resolve(".claude.json"))) found.add(shorten(dir, home));
            }
        } catch (IOException | DirectoryIteratorException e) {
            return List.of();
        }
        found.sort(null);
        return found;
    }

    /** {@code found}, then the other directories already entered, each once however it is written. */
    static List<String> choices(List<String> found, List<Mapping> mappings, String defaultDir, String userHome) {
        List<String> all = new ArrayList<>(found);
        for (Mapping mapping : mappings) all.add(mapping.configDir);
        all.add(defaultDir);
        Map<Path, String> byPath = new LinkedHashMap<>();
        for (String dir : all) {
            Path path = ConfigDirResolver.expand(dir, userHome);
            if (path != null) byPath.putIfAbsent(path, dir);
        }
        return List.copyOf(byPath.values());
    }

    /** True for a usable path with no directory yet: a new account, or a typo. */
    static boolean isNew(String dir, String userHome) {
        Path path = ConfigDirResolver.expand(dir, userHome);
        return path != null && !Files.isDirectory(path);
    }

    /** {@code dir} as the settings page writes it: with {@code ~} when it is under {@code home}. */
    static String shorten(Path dir, Path home) {
        if (!dir.startsWith(home) || dir.equals(home)) return dir.toString();
        return "~/" + home.relativize(dir).toString().replace('\\', '/');
    }
}
