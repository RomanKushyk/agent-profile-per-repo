package dev.roman.claudeconfigdir;

import dev.roman.claudeconfigdir.AirHistoryLinks.Link;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AirHistoryLinksTest {
    @TempDir
    Path tmp;

    @Test
    void namesTheProjectFolderAsClaudeDoes() {
        assertEquals("D--projects-my-app-v2", AirHistoryLinks.projectFolderName("D:\\projects\\my_app.v2"));
        assertEquals("-home-dev-app", AirHistoryLinks.projectFolderName("/home/dev/app"));
    }

    @Test
    void refusesPathsWhoseFolderNameIsUncertain() {
        assertNull(AirHistoryLinks.projectFolderName("D:\\проєкти\\app"));
        assertNull(AirHistoryLinks.projectFolderName("D:\\" + "a".repeat(200)));
    }

    @Test
    void acceptsAnAccountThatARowOrTheDefaultUses() {
        List<Mapping> rows = List.of(new Mapping("git@github-oss", "~/.claude-oss"));
        assertNull(problem("", rows, ""));
        assertNull(problem("~/.claude-oss", rows, "~/.claude-work"));
        assertNull(problem("~/.claude-work", rows, "~/.claude-work"));
    }

    @Test
    void rejectsAnAccountWhenClaudesDefaultDirectoryIsInUse() {
        List<Mapping> rows = List.of(new Mapping("git@github-oss", "~/.claude-oss"));
        assertNotNull(problem("~/.claude-oss", rows, ""));
        assertNotNull(problem("~/.claude-oss", rows, "~/.claude"));
        assertNotNull(problem("~/.claude-oss", List.of(rows.get(0), new Mapping("x", "~/.claude")), "~/.claude-work"));
    }

    @Test
    void rejectsAnAccountNoRowUses() {
        assertNotNull(problem("~/.claude-gone", List.of(), "~/.claude-work"));
    }

    private String problem(String account, List<Mapping> rows, String defaultDir) {
        return AirHistoryLinks.accountProblem(account, rows, defaultDir, tmp.toString());
    }

    /** Junctions exist only on Windows, the one platform the setting supports. */
    @Nested
    @EnabledOnOs(OS.WINDOWS)
    class Links {
        private static final String WORK_DIR = "D:\\projects\\app";
        private static final String NAME = "D--projects-app";
        private Path claudeHome;
        private Path account;

        @BeforeEach
        void directories() throws IOException {
            // A space and a comma: both split an unquoted mklink argument.
            Path home = Files.createDirectories(tmp.resolve("Dev, User"));
            claudeHome = Files.createDirectories(home.resolve(".claude"));
            account = home.resolve(".claude-work");
            Files.createDirectories(account.resolve("sessions"));
            Files.writeString(account.resolve("sessions/1.json"), "{}");
            Files.createDirectories(account.resolve("projects").resolve(NAME));
            Files.writeString(account.resolve("projects").resolve(NAME).resolve("a.jsonl"), "history");
        }

        @Test
        void linksSessionsAndHistory() throws IOException {
            List<Link> created = link();
            assertEquals(2, created.size());
            assertTrue(Files.exists(claudeHome.resolve("sessions/1.json")));
            assertEquals("history", Files.readString(project().resolve("a.jsonl")));
        }

        @Test
        void keepsLinksThatAreAlreadyRight() throws IOException {
            link();
            assertEquals(List.of(), link());
            assertTrue(Files.exists(project().resolve("a.jsonl")));
        }

        @Test
        void replacesAnEmptySessionsFolder() throws IOException {
            Files.createDirectory(claudeHome.resolve("sessions"));
            assertEquals(2, link().size());
            assertTrue(Files.exists(claudeHome.resolve("sessions/1.json")));
        }

        @Test
        void aSessionsFolderInUseBlocksBothLinks() throws IOException {
            Files.createDirectory(claudeHome.resolve("sessions"));
            Files.writeString(claudeHome.resolve("sessions/2.json"), "mine");
            assertEquals(List.of(), link());
            assertEquals("mine", Files.readString(claudeHome.resolve("sessions/2.json")));
            assertFalse(present(project()));
        }

        @Test
        void aSessionsLinkToAnotherAccountBlocksBothLinks() throws IOException {
            Path other = Files.createDirectories(tmp.resolve("other/sessions"));
            AirHistoryLinks.createJunction(claudeHome.resolve("sessions"), other);
            assertEquals(List.of(), link());
            assertEquals(other.toRealPath(), claudeHome.resolve("sessions").toRealPath());
            assertFalse(present(project()));
        }

        @Test
        void leavesARealHistoryFolderAlone() throws IOException {
            Files.createDirectories(project());
            Files.writeString(project().resolve("b.jsonl"), "mine");
            assertEquals(1, link().size());
            assertEquals("mine", Files.readString(project().resolve("b.jsonl")));
            assertFalse(Files.exists(project().resolve("a.jsonl")));
        }

        @Test
        void leavesAnEmptyHistoryFolderAlone() throws IOException {
            Files.createDirectories(project());
            assertEquals(1, link().size());
            assertFalse(Files.exists(project().resolve("a.jsonl")));
        }

        @Test
        void aProjectWithoutHistoryGetsOnlyTheSessionsLink() throws IOException {
            assertEquals(1, link(account, "D:\\projects\\new").size());
            assertFalse(present(claudeHome.resolve("projects/D--projects-new")));
        }

        @Test
        void anAccountWithoutSessionsLinksNothing() throws IOException {
            Path fresh = Files.createDirectories(tmp.resolve("fresh"));
            Files.createDirectory(claudeHome.resolve("sessions"));
            assertEquals(List.of(), link(fresh, WORK_DIR));
            assertTrue(Files.isDirectory(claudeHome.resolve("sessions")));
        }

        @Test
        void refusesPathsThatCmdWouldInterpret() throws IOException {
            Path odd = Files.createDirectories(tmp.resolve("100%x%"));
            Files.createDirectories(odd.resolve("sessions"));
            assertEquals(List.of(), link(odd, WORK_DIR));
            assertFalse(present(claudeHome.resolve("sessions")));
        }

        @Test
        void unlinkRemovesTheLinksAndKeepsTheHistory() throws IOException {
            List<Link> left = AirHistoryLinks.unlink(link());
            assertEquals(List.of(), left);
            assertFalse(present(project()));
            assertTrue(Files.isDirectory(claudeHome.resolve("sessions"), LinkOption.NOFOLLOW_LINKS));
            assertFalse(Files.exists(claudeHome.resolve("sessions/1.json")));
            assertEquals("history", Files.readString(account.resolve("projects").resolve(NAME).resolve("a.jsonl")));
            assertTrue(Files.exists(account.resolve("sessions/1.json")));
        }

        @Test
        void unlinkLeavesWhatThePluginDidNotMake() throws IOException {
            List<Link> recorded = new ArrayList<>(link());
            // Since recorded: the history link became a real folder, sessions points elsewhere.
            Files.delete(project());
            Files.createDirectory(project());
            Path other = Files.createDirectories(tmp.resolve("other/sessions"));
            Files.delete(claudeHome.resolve("sessions"));
            AirHistoryLinks.createJunction(claudeHome.resolve("sessions"), other);

            assertEquals(List.of(), AirHistoryLinks.unlink(recorded));
            assertTrue(present(project()));
            assertEquals(other.toRealPath(), claudeHome.resolve("sessions").toRealPath());
        }

        @Test
        void unlinkRemovesALinkWhoseTargetIsGone() throws IOException {
            List<Link> created = link();
            Files.delete(account.resolve("projects").resolve(NAME).resolve("a.jsonl"));
            Files.delete(account.resolve("projects").resolve(NAME));
            assertEquals(List.of(), AirHistoryLinks.unlink(created));
            assertFalse(present(project()));
        }

        private List<Link> link() throws IOException {
            return link(account, WORK_DIR);
        }

        private List<Link> link(Path account, String workDir) throws IOException {
            List<Link> created = new ArrayList<>();
            AirHistoryLinks.link(claudeHome, account, workDir, created::add);
            return created;
        }

        private Path project() {
            return claudeHome.resolve("projects").resolve(NAME);
        }

        /** True for a dangling link too, which Files.exists alone reports as absent. */
        private static boolean present(Path path) {
            return Files.exists(path, LinkOption.NOFOLLOW_LINKS);
        }
    }
}
