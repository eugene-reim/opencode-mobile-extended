# OpenCode Extended for Android

OpenCode Extended (OCX) is the Android client in this fork of [OpenCode Mobile](https://github.com/anomalyco/opencode-mobile), in Kotlin with Jetpack Compose and Material 3 Expressive. The iOS app in [`../ios`](../ios) is the reference spec: same features, flows, copy and server contract, with Android-native visuals. Contributor and agent rules are in [AGENTS.md](AGENTS.md); parity with iOS is tracked file by file in [docs/parity](docs/parity/README.md). Fork policy and roadmap live in the [root README](../README.md), [fork maintenance](../docs/fork-maintenance.md) and [roadmap](../docs/roadmap.md).

## Install

Download a signed APK from this fork's [GitHub Releases](https://github.com/eugene-reim/opencode-mobile-extended/releases). Builds require Android 13 or later. The fork installs separately from the official OpenCode client and from earlier OCX package IDs; see the [root README](../README.md) for the migration note. Pair with `opencode pair --remote` or **Enter a Server Manually**.

Feature guides:

- [Additional symbol fonts](docs/features/symbol-fonts.md)
- [Custom UI and code fonts](docs/features/custom-fonts-design.md)

## Build

```sh
scripts/check.sh                 # assemble, lint and unit tests for every module (what CI runs)
./gradlew :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
```

Run these commands from `android/`. They need JDK 17 and the Android SDK with platform 37.1.

## License

OpenCode Android is licensed under the [MIT License](../LICENSE).
