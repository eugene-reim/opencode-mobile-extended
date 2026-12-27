# OpenCode Mobile: agent rules

This repository is the OpenCode Extended (OCX) fork of [OpenCode Mobile](https://github.com/anomalyco/opencode-mobile). The fork maintains the Android project in `android/`; `ios/`, `relay/` and `packages/` remain upstream unless a task explicitly changes them.
Keep feature changes on dedicated `feat/*` branches, integrate reviewed changes on `main`, sync `release` from `main` for releases, and keep `upstream-dev` as a clean upstream mirror. See [fork maintenance](docs/fork-maintenance.md) and the [roadmap](docs/roadmap.md).
Track downstream work in GitHub Issues and the maintainer's GitHub Project; add new issues to the existing project and keep its Status current. Do not invent dates or create duplicate cards. Link coherent changes and verification evidence to their issues; do not close unverified work.
Use OCX CI (`.github/workflows/fork-ci.yml`) for normal checks and OCX release (`.github/workflows/fork-build.yml`) for distribution; never run upstream Play, iOS or relay release automation. Cloud signing requires an explicit dispatch and environment approval; a separate job prepares a draft release. Publication requires manual review.

One repo for both apps, the relay and their shared packages. Read the AGENTS.md of the folder you work in before changing it; each keeps its own rules, specs and verification.

- iOS: [ios/AGENTS.md](ios/AGENTS.md)
- Android: [android/AGENTS.md](android/AGENTS.md) (iOS is the spec; parity map in `android/docs/parity`)
- Relay: [relay/README.md](relay/README.md)
- Packages: `packages/*`

- Upstream default branch is `dev`; the fork mirrors it read-only on `upstream-dev` and releases Android from the `release` snapshot synced from `main`.
- Push notifications are native in OpenCode (`packages/core/src/push` in anomalyco/opencode). A change
  to the wire format touches that, `relay`, and both apps together.
