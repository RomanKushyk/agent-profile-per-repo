package dev.roman.claudeconfigdir;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ConfigDirResolverTest {
    private static final String HOME = Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().toString();
    private static final List<Mapping> MAPPINGS = List.of(
            new Mapping("git@github-oss", "~/.claude-oss"),
            new Mapping("github-oss", "~/.claude-other"),
            new Mapping("git@github-work", "~/.claude-work"));

    @Test
    void firstMatchingRowWins() {
        assertEquals(home(".claude-oss"),
                ConfigDirResolver.resolve("git@github-oss:me/repo.git", MAPPINGS, "", HOME));
        assertEquals(home(".claude-work"),
                ConfigDirResolver.resolve("git@github-work:acme/repo.git", MAPPINGS, "", HOME));
    }

    @Test
    void blankPatternNeverMatches() {
        List<Mapping> mappings = List.of(new Mapping("  ", "~/.claude-any"));
        assertNull(ConfigDirResolver.resolve("git@github.com:me/repo.git", mappings, "", HOME));
    }

    @Test
    void noMatchFallsBackToDefault() {
        assertEquals(home(".claude-default"),
                ConfigDirResolver.resolve("https://gitlab.com/me/repo.git", MAPPINGS, "~/.claude-default", HOME));
    }

    @Test
    void noMatchAndNoDefaultLeavesUnset() {
        assertNull(ConfigDirResolver.resolve("https://gitlab.com/me/repo.git", MAPPINGS, "", HOME));
        assertNull(ConfigDirResolver.resolve("https://gitlab.com/me/repo.git", MAPPINGS, null, HOME));
    }

    @Test
    void notAGitRepositoryUsesDefault() {
        assertEquals(home(".claude-default"), ConfigDirResolver.resolve(null, MAPPINGS, "~/.claude-default", HOME));
    }

    @Test
    void expandsTilde() {
        assertEquals(Path.of(HOME).normalize(), ConfigDirResolver.expand("~", HOME));
        assertEquals(home(".claude-x"), ConfigDirResolver.expand("~/.claude-x", HOME));
        assertEquals(home(".claude-x"), ConfigDirResolver.expand(" ~\\.claude-x ", HOME));
    }

    @Test
    void keepsAbsolutePath() {
        Path absolute = Path.of(HOME, "elsewhere", ".claude");
        assertEquals(absolute.normalize(), ConfigDirResolver.expand(absolute.toString(), HOME));
    }

    @Test
    void rejectsRelativeOrBlankPath() {
        assertNull(ConfigDirResolver.expand(".claude-x", HOME));
        assertNull(ConfigDirResolver.expand("~user/.claude", HOME));
        assertNull(ConfigDirResolver.expand("", HOME));
        assertNull(ConfigDirResolver.expand(null, HOME));
    }

    private static Path home(String child) {
        return Path.of(HOME, child).normalize();
    }
}
