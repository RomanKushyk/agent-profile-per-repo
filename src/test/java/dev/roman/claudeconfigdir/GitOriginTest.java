package dev.roman.claudeconfigdir;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GitOriginTest {
    @TempDir
    Path tmp;

    @Test
    void readsOriginOfPlainRepository() throws IOException {
        Path repo = repo("app", "git@github-work:acme/app.git");
        assertEquals("git@github-work:acme/app.git", GitOrigin.originUrl(repo));
    }

    @Test
    void findsRepositoryFromSubdirectory() throws IOException {
        Path repo = repo("app", "git@github-work:acme/app.git");
        Path sub = Files.createDirectories(repo.resolve("src/main"));
        assertEquals("git@github-work:acme/app.git", GitOrigin.originUrl(sub));
    }

    @Test
    void worktreeUsesItsMainRepositoryConfig() throws IOException {
        Path main = repo("main", "git@github-work:acme/app.git");
        Path wt = worktree(main, tmp.resolve("app-wt"));
        assertEquals("git@github-work:acme/app.git", GitOrigin.originUrl(wt));
    }

    @Test
    void worktreeNestedInAnotherRepositoryIsNotMistakenForIt() throws IOException {
        Path outer = repo("outer", "git@github-oss:me/outer.git");
        Path inner = repo("inner", "git@github-work:acme/inner.git");
        Path wt = worktree(inner, outer.resolve("inner-wt"));
        assertEquals("git@github-work:acme/inner.git", GitOrigin.originUrl(wt));
    }

    @Test
    void submoduleUsesItsOwnConfigThroughRelativeGitdir() throws IOException {
        Path parent = repo("parent", "git@github-oss:me/parent.git");
        Path module = Files.createDirectories(parent.resolve(".git/modules/lib"));
        Files.writeString(module.resolve("config"), config("git@github-work:acme/lib.git"));
        Path sub = Files.createDirectories(parent.resolve("lib"));
        Files.writeString(sub.resolve(".git"), "gitdir: ../.git/modules/lib\n");
        assertEquals("git@github-work:acme/lib.git", GitOrigin.originUrl(sub));
    }

    @Test
    void repositoryWithoutOriginGivesNull() throws IOException {
        Path repo = Files.createDirectories(tmp.resolve("local/.git")).getParent();
        Files.writeString(repo.resolve(".git/config"), "[core]\n\tbare = false\n[remote \"upstream\"]\n\turl = x\n");
        assertNull(GitOrigin.originUrl(repo));
    }

    @Test
    void folderOutsideAnyRepositoryGivesNull() throws IOException {
        Path plain = Files.createDirectories(tmp.resolve("plain/folder"));
        assertNull(GitOrigin.originUrl(plain));
    }

    private Path repo(String name, String origin) throws IOException {
        Path repo = Files.createDirectories(tmp.resolve(name).resolve(".git")).getParent();
        Files.writeString(repo.resolve(".git/config"), config(origin));
        return repo;
    }

    /** Lays out a linked worktree the way `git worktree add` does: absolute gitdir, relative commondir. */
    private static Path worktree(Path mainRepo, Path at) throws IOException {
        Path admin = Files.createDirectories(mainRepo.resolve(".git/worktrees").resolve(at.getFileName()));
        Files.writeString(admin.resolve("commondir"), "../..\n");
        Files.createDirectories(at);
        Files.writeString(at.resolve(".git"), "gitdir: " + admin.toAbsolutePath() + "\n");
        return at;
    }

    private static String config(String origin) {
        return "[core]\n\trepositoryformatversion = 0\n[remote \"origin\"]\n\turl = " + origin
                + "\n\tfetch = +refs/heads/*:refs/remotes/origin/*\n";
    }
}
