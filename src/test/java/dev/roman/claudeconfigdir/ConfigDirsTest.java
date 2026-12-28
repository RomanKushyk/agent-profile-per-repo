package dev.roman.claudeconfigdir;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigDirsTest {
    @TempDir
    Path home;

    @Test
    void findsTheDirectoriesClaudeCodeHasUsed() throws IOException {
        used(".claude-work");
        used(".claude-oss");
        assertEquals(List.of("~/.claude-oss", "~/.claude-work"), ConfigDirs.find(home));
    }

    @Test
    void ignoresOtherFoldersAndClaudesOwnDefault() throws IOException {
        used(".claude");
        used("projects");
        Files.createDirectory(home.resolve(".claude-backup"));
        Files.writeString(home.resolve(".claude.json"), "{}");
        assertEquals(List.of(), ConfigDirs.find(home));
    }

    @Test
    void aMissingHomeHasNone() {
        assertEquals(List.of(), ConfigDirs.find(home.resolve("gone")));
    }

    @Test
    void offersFoundAndEnteredDirectoriesOnce() {
        List<Mapping> rows = List.of(new Mapping("a", "~/.claude-new"), new Mapping("b", "~/.claude-work"),
                new Mapping("c", ""), new Mapping("d", home.resolve(".claude-work").toString()));
        assertEquals(List.of("~/.claude-oss", "~/.claude-work", "~/.claude-new", "~/.claude-other"),
                ConfigDirs.choices(List.of("~/.claude-oss", "~/.claude-work"), rows, "~/.claude-other", home.toString()));
    }

    @Test
    void onlyAUsablePathThatDoesNotExistIsNew() throws IOException {
        used(".claude-work");
        assertTrue(ConfigDirs.isNew("~/.claude-typo", home.toString()));
        assertFalse(ConfigDirs.isNew("~/.claude-work", home.toString()));
        assertFalse(ConfigDirs.isNew("", home.toString()));
        assertFalse(ConfigDirs.isNew("relative", home.toString()));
    }

    @Test
    void writesPathsUnderHomeWithATilde() {
        assertEquals("~/.claude-work", ConfigDirs.shorten(home.resolve(".claude-work"), home));
        assertEquals("~/dirs/work", ConfigDirs.shorten(home.resolve("dirs").resolve("work"), home));
        Path outside = home.resolveSibling("elsewhere");
        assertEquals(outside.toString(), ConfigDirs.shorten(outside, home));
    }

    private void used(String name) throws IOException {
        Files.writeString(Files.createDirectory(home.resolve(name)).resolve(".claude.json"), "{}");
    }
}
