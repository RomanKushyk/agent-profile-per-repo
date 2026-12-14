<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# Agent Profile per Repo Changelog

## [Unreleased]

## [1.0.1] - 2026-12-14

### Fixed

- The hint at the top of the settings page wraps onto two lines instead of being cut off
  and adding a horizontal scrollbar.

## [1.0.0] - 2026-12-14

### Added

- Map text in a repository's `origin` URL to a Claude Code config directory under
  **Settings | Tools | Agent Profile per Repo**; the first matching row wins.
- Optional default directory for repositories no row matches.
- `CLAUDE_CONFIG_DIR` is set on every local terminal session, JetBrains Air agent sessions included,
  on Windows, macOS and Linux. An already-set variable is left alone.

[Unreleased]: https://github.com/RomanKushyk/agent-profile-per-repo/compare/v1.0.1...HEAD
[1.0.1]: https://github.com/RomanKushyk/agent-profile-per-repo/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/RomanKushyk/agent-profile-per-repo/commits/v1.0.0
