package dev.roman.claudeconfigdir;

import com.intellij.openapi.util.JDOMUtil;
import com.intellij.util.xmlb.XmlSerializer;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void repoPathOfCommonRemoteForms() {
        assertEquals(List.of("acme", "app"), ConfigDirResolver.repoPath("git@github-work:acme/app.git"));
        assertEquals(List.of("acme", "app"), ConfigDirResolver.repoPath("https://github.com/acme/app.git/"));
        assertEquals(List.of("acme", "app"), ConfigDirResolver.repoPath("ssh://git@host:22/acme/app"));
        assertEquals(List.of("group", "sub", "app"), ConfigDirResolver.repoPath("https://gitlab.com/group/sub/app.git"));
        assertEquals(List.of("repos", "app"), ConfigDirResolver.repoPath("C:\\repos\\app"));
        assertEquals(List.of("srv", "git", "app"), ConfigDirResolver.repoPath("/srv/git/app.git"));
    }

    @Test
    void repoNameMatchesNameOrTrailingPath() {
        String origin = "git@github-work:group/sub/Billing-API.git";
        for (String name : List.of("billing-api", "sub/billing-api", "group/sub/billing-api", "/sub/billing-api.git")) {
            assertEquals(home(".claude-x"), ConfigDirResolver.resolve(origin, List.of(repo(name, "~/.claude-x")), "", HOME), name);
        }
    }

    @Test
    void repoNameDoesNotMatchPartially() {
        String origin = "git@github-work:acme/app-v2.git";
        for (String name : List.of("app", "other/app-v2", "x/acme/app-v2", "  ")) {
            assertNull(ConfigDirResolver.resolve(origin, List.of(repo(name, "~/.claude-x")), "", HOME), name);
        }
        assertNull(ConfigDirResolver.resolve("git@github-work:other/app.git", List.of(repo("acme/app", "~/.claude-x")), "", HOME));
    }

    @Test
    void repoNameRowOutsideGitRepositoryUsesDefault() {
        assertEquals(home(".claude-default"),
                ConfigDirResolver.resolve(null, List.of(repo("app", "~/.claude-x")), "~/.claude-default", HOME));
    }

    @Test
    void rowOrderDecidesBetweenKinds() {
        String origin = "git@github-work:acme/app.git";
        Mapping byUrl = new Mapping("git@github-work", "~/.claude-work");
        Mapping byName = repo("acme/app", "~/.claude-oss");
        assertEquals(home(".claude-oss"), ConfigDirResolver.resolve(origin, List.of(byName, byUrl), "", HOME));
        assertEquals(home(".claude-work"), ConfigDirResolver.resolve(origin, List.of(byUrl, byName), "", HOME));
    }

    @Test
    void savedRowsWithoutKindLoadAsUrlContains() throws Exception {
        // The shape version 1.0.x writes to claudeConfigDir.xml.
        String xml = "<component name=\"ClaudeConfigDirSettings\"><mappings><Mapping>"
                + "<option name=\"pattern\" value=\"git@github-work\"/>"
                + "<option name=\"configDir\" value=\"~/.claude-work\"/>"
                + "</Mapping></mappings></component>";
        ClaudeConfigDirSettings.State state =
                XmlSerializer.deserialize(JDOMUtil.load(xml), ClaudeConfigDirSettings.State.class);
        assertEquals(List.of(new Mapping("git@github-work", "~/.claude-work")), state.mappings);
        assertEquals(Mapping.Kind.URL_CONTAINS, state.mappings.get(0).kind);
    }

    @Test
    void repoNameRowSurvivesSaving() {
        ClaudeConfigDirSettings.State state = new ClaudeConfigDirSettings.State();
        state.mappings.add(repo("acme/app", "~/.claude-x"));
        ClaudeConfigDirSettings.State loaded =
                XmlSerializer.deserialize(XmlSerializer.serialize(state), ClaudeConfigDirSettings.State.class);
        assertEquals(state.mappings, loaded.mappings);
        // The enum name, not the UI label, so relabelling the dropdown cannot break saved settings.
        assertTrue(JDOMUtil.write(XmlSerializer.serialize(state)).contains("value=\"REPO_NAME\""));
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

    private static Mapping repo(String name, String configDir) {
        return new Mapping(Mapping.Kind.REPO_NAME, name, configDir);
    }

    private static Path home(String child) {
        return Path.of(HOME, child).normalize();
    }
}
