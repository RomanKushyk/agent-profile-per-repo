# Agent Profile per Repo

A JetBrains IDE plugin that sets `CLAUDE_CONFIG_DIR` on every local terminal session
from the repository's `origin` remote, so Claude Code starts on the right account whichever
launcher opened it.

![Demo: on the plugin's settings page, ~/.claude-work is picked from the list for git@github-work, and a new terminal in a repository with that origin gets CLAUDE_CONFIG_DIR set accordingly](docs/images/demo.gif)

## Why

`CLAUDE_CONFIG_DIR` carries the logged-in account and must be set before `claude.exe` starts,
so it cannot come from `settings.json`. A shell alias or profile function handles sessions
started from a prompt, but the IDE's terminal agent button runs the binary directly, with no
profile loaded — it lands on the default `~/.claude`, which may hold the wrong account. This plugin
fills that gap through the terminal's `ShellExecOptionsCustomizer` extension point, which every
local terminal process passes through, JetBrains Air agent sessions included (Air starts
`claude` inside the terminal via `air-session`). The exception is a project where some
plugin registers a `shellExecOptionsCustomizerDisabler`, which switches all customizers off; none
does so in WebStorm 2026.3.

Not covered: the ACP **Claude Agent** in the AI Assistant / Air chat. It is spawned through
`npx` outside the terminal, and the ACP plugin offers no extension point for its environment.

Air may list a session as "New Session" and leave out older ones when the session uses a directory
other than `~/.claude`: see [Sessions in Air](#sessions-in-air).

An already-set `CLAUDE_CONFIG_DIR` is left alone. Only local sessions are touched; a WSL or
remote terminal has its own home directory, so the configured paths would not apply there.

## The mapping

Configure it under **Settings | Tools | Agent Profile per Repo**: a default directory, and rows for the
repositories that need another one. Nothing is set until you fill in either.

| Match          | Pattern              | Config directory      |
|----------------|----------------------|-----------------------|
| Repo name is   | `acme/oss-toolkit`   | `~/.claude-oss`       |
| URL contains   | `git@github-work`    | `~/.claude-work`      |
| URL contains   | `git@github-oss`     | `~/.claude-oss`       |

- The `url` of the repository's `origin` remote (read from `.git/config`) is compared with each
  row top to bottom; the first matching row wins. Reorder rows with the toolbar arrows.
- **URL contains** matches when the pattern occurs anywhere in the URL.
- **Repo name is** matches the repository path in the URL: the name alone (`billing-api`) or
  with its owner (`acme/billing-api`, or a GitLab subgroup path such as `group/sub/billing-api`).
  Whole names only, so `billing-api` does not match `billing-api-v2`; case and a trailing `.git`
  are ignored. Above a URL row, it sends one repository to a different account, as in the first
  row of the example.
- **Default directory** applies when no row matches or the project is not a git repository.
  Leave it empty to keep `CLAUDE_CONFIG_DIR` unset, so Claude Code uses `~/.claude`.
- **Choosing a directory:** the arrow in a directory field lists the `~/.claude*` directories Claude
  Code has already used (those with a `.claude.json` in them; the plugin does not read the file) and
  any others you have entered. You can also type a path or choose a folder. One that does not exist
  yet is marked "new folder": Claude Code creates it on first launch, so check it for typos.
- Paths must be absolute or start with `~`, which the plugin expands to your home directory
  (Claude Code takes the variable as written and does not expand `~` itself).

The settings are IDE-wide and stored in `claudeConfigDir.xml` in the IDE's options directory.

![Settings | Tools | Agent Profile per Repo with a default directory above three exceptions, one of them using a new folder, and the Air setting below](docs/images/settings.png)

## Sessions in Air

Part of Air looks for Claude Code's history only in `~/.claude`, however `CLAUDE_CONFIG_DIR` was
set (seen in WebStorm 2026.3.2). The sessions run on the right account and are saved in the mapped
directory, but Air shows them without a title or history.

On Windows, **Show this account's sessions in Air** works around that for one account. When a
terminal or Air session starts on that account, the plugin links two folders into `~/.claude` as
directory junctions: the account's `sessions`, and its `projects` folder for that project. It is off
by default.

- Only one account can be shown, because `sessions` is one folder for all projects. Sessions of
  other accounts stay as they are without the setting.
- It needs a default directory, and no row may use `~/.claude`. Do not run Claude Code on
  `~/.claude` elsewhere while the setting is on: it would share the account's list of running sessions.
- Renaming or deleting a session in Air changes the account's real history.
- A project's first session shows up after the next launch, once its history folder exists.
- A folder in `~/.claude` that has anything in it is never replaced; the sessions it would hide
  stay hidden. Projects with a very long path or non-English letters in it are skipped too.
- Turn the setting off before uninstalling the plugin. That removes the links and leaves the
  history alone; uninstalling does not.

## Accounts

This automates the setup Claude Code documents for staying signed in to several accounts,
such as work and personal ones: one configuration directory per account, chosen through
`CLAUDE_CONFIG_DIR` ([Authentication](https://code.claude.com/docs/en/authentication)).
The plugin only picks the directory; signing in happens in Claude Code itself, and the plugin
never reads or stores credentials.

- Each directory should hold your own account. Claude accounts are personal and not to be shared.
- A Claude Console sign-in without an API key is stored outside the configuration directory,
  so separate directories do not keep two such sign-ins apart.
- On a work machine, choose the default directory with care: it applies to every repository
  no row matches.

## Build

```
./gradlew test buildPlugin verifyPlugin
```

The zip lands in `build/distributions/`. Install it with
**Settings → Plugins → gear → Install Plugin from Disk**, then restart the IDE.

The build downloads WebStorm `platformVersion` from `gradle.properties`, the lowest supported
platform (`sinceBuild` 262), so compiling proves backwards compatibility. To build against an
installed IDE instead, put `platformLocalPath=<IDE install dir>` in `~/.gradle/gradle.properties`.
`verifyPlugin` runs the IntelliJ Plugin Verifier against the recommended IDEs, as the Marketplace
requires for every upload. To skip those downloads locally, put
`verifierLocalPath=<IDE install dir>` in `~/.gradle/gradle.properties`: it then verifies against
that IDE and the compile platform, the two ends of the supported range. CI always checks the
recommended set.

## Release

CI (`.github/workflows/build.yml`) builds, tests and verifies every push to `main` and every pull
request. `.github/workflows/release.yml` releases when a version bump lands on `main`: a push
whose `version` has no `vX.Y.Z` tag yet is a release, and every other push releases nothing.

While working, add entries under `## [Unreleased]` in `CHANGELOG.md`. To release version `X.Y.Z`:

```
# set version = "X.Y.Z" in build.gradle.kts, then date the changelog section:
./gradlew patchChangelog
git commit -am "chore: release X.Y.Z"
git push origin main   # the push releases it
```

The release job publishes only if `CHANGELOG.md` has notes for that version and the tests and
Plugin Verifier pass. It then creates the annotated tag `vX.Y.Z` on the pushed commit, with the
version's notes as its message, signs the zip, uploads it to JetBrains Marketplace (which reviews
each update before it goes live), and creates the GitHub release with the same notes and the
signed zip. The Marketplace's "What's new" comes from the same changelog section. If a release
fails after its tag was pushed, the next push does not retry it: run the Release workflow from the
Actions tab with the tag name.

It needs these repository secrets:

| Secret                 | Value                                                                 |
|------------------------|-----------------------------------------------------------------------|
| `PUBLISH_TOKEN`        | Marketplace personal access token                                     |
| `CERTIFICATE_CHAIN`    | Signing certificate chain (`chain.crt`), Base64-encoded               |
| `PRIVATE_KEY`          | Signing private key (`private.pem`), Base64-encoded                   |
| `PRIVATE_KEY_PASSWORD` | Password of the private key, with no trailing newline or `\r`         |

Generate the key and certificate as described in
[Plugin Signing](https://plugins.jetbrains.com/docs/intellij/plugin-signing.html). The
certificate is valid for a year; renew it and update `CERTIFICATE_CHAIN` before it expires.

## License

Copyright 2026 Roman Kushyk. Licensed under the [Apache License 2.0](LICENSE); JetBrains is not
a party to this license.

Not affiliated with or endorsed by Anthropic; Claude and Claude Code are trademarks of
Anthropic, PBC.

## Maintenance

`untilBuild` is open-ended, so an IDE upgrade will not disable the plugin. `ShellExecOptionsCustomizer`
is marked experimental (it replaces the now-deprecated `LocalTerminalCustomizer`): if JetBrains
changes it, the plugin stops compiling or silently stops setting the variable, and Claude Code
goes back to starting signed out — nothing worse.

## Verify

Open a terminal in a project and run `echo $CLAUDE_CONFIG_DIR` (`$env:CLAUDE_CONFIG_DIR` in
PowerShell). The IDE log
(`Help → Show Log in Explorer/Finder`) also records each launch:
`LocalTerminalDirectRunner - Started ... diff_envs={CLAUDE_CONFIG_DIR=...}`.

![A terminal in a repository whose origin is git@github-work:acme/billing-api.git prints C:\Users\dev\.claude-work for CLAUDE_CONFIG_DIR](docs/images/terminal.png)
