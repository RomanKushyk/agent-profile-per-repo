<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# Agent Profile per Repo Changelog

## [Unreleased]

## [1.3.1] - 2026-12-28

### Fixed

- Picking a directory from the list with the keyboard turns on **Apply** and keeps the focus in the
  table. Before, **Apply** stayed greyed out, though **OK** did save the change.

## [1.3.0] - 2026-12-28

### Added

- Config directories can be picked from a list: the `~/.claude*` directories Claude Code has already
  used, the ones you have entered, or any folder. Typing a path still works, and a directory that
  does not exist yet is marked as new.

### Changed

- The default directory is now at the top of the settings page, above the rows that override it.

## [1.2.0] - 2026-12-28

### Added

- **Show this account's sessions in Air** (Windows, off by default): Air shows the titles, history
  and status of one account's Claude Code sessions, which it otherwise looks for only in
  `~/.claude`. The plugin links that account's folders there and removes the links when the
  setting is turned off.

## [1.1.0] - 2026-12-15

### Added

- Rows can match the exact repository name instead of text in the `origin` URL: choose
  **Repo name is** in the new **Match** column and enter `billing-api` or `acme/billing-api`.
  Unlike URL text, `billing-api` does not also match `billing-api-v2`. Existing rows keep
  matching as before.

## [1.0.1] - 2026-12-14

### Fixed

- Git worktrees and submodules use their own repository's `origin`. Before, a worktree or
  submodule inside another repository picked up that outer repository's `origin`, and with it
  the wrong account; one outside any repository fell back to the default directory.
- The hint at the top of the settings page wraps onto two lines instead of being cut off
  and adding a horizontal scrollbar.

### Changed

- The description says which terminals are covered (local ones, not WSL or remote) and
  states the license; the changelog no longer claims untested platforms.

## [1.0.0] - 2026-12-14

### Added

- Map text in a repository's `origin` URL to a Claude Code config directory under
  **Settings | Tools | Agent Profile per Repo**; the first matching row wins.
- Optional default directory for repositories no row matches.
- `CLAUDE_CONFIG_DIR` is set on every local terminal session, JetBrains Air agent sessions included.
  An already-set variable is left alone. Tested on Windows; macOS and Linux are untested.

[Unreleased]: https://github.com/RomanKushyk/agent-profile-per-repo/compare/v1.3.1...HEAD
[1.3.1]: https://github.com/RomanKushyk/agent-profile-per-repo/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/RomanKushyk/agent-profile-per-repo/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/RomanKushyk/agent-profile-per-repo/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/RomanKushyk/agent-profile-per-repo/compare/v1.0.1...v1.1.0
[1.0.1]: https://github.com/RomanKushyk/agent-profile-per-repo/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/RomanKushyk/agent-profile-per-repo/commits/v1.0.0
