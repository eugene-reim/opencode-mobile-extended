# Downstream maintenance

OpenCode Extended (OCX) is a maintained downstream patch set of [OpenCode Mobile](https://github.com/anomalyco/opencode-mobile), focused on the Android app under `android/`. It is not an independently developed
OpenCode client. Prefer upstream fixes and avoid unnecessary redesigns, protocol
changes and dependencies. Maintain independently reviewable improvements;
additional symbol fonts and the custom UI and code font roles are the first features, not
the limit of the project. If upstream adopts a downstream feature, evaluate migration and
retire the redundant patch.

## Branches

| Branch or tag | Purpose |
| --- | --- |
| `main` | Default integration branch with the latest code: upstream sync, reviewed features and the OCX distribution identity, fork docs and fork-specific CI; regular feature merges and upstream sync land here |
| `release` | Previous release code snapshot; at release time sync from `main` into `release` |
| `upstream-dev` | Fast-forward mirror of `anomalyco/opencode-mobile/dev`; local branch tracks `upstream/dev`, so syncing does not require the local name `dev` |
| `feat/*` | Individual feature implementations, tests, translations and parity docs under `android/`; no distribution branding or release configuration |
| `feat/custom-fonts` | Additional symbol fonts and custom UI and code font roles, the first feature branch |
| `fix/*` | Focused fixes as needed, targeting the relevant feature or `main` |
| `archive/old-repo/*` tags | Preserved pre-migration branches; keep as historical references |

The upstream remote (`anomalyco/opencode-mobile`) is read-only by convention. Never push to it.
Keep published history intact; fast-forward `upstream-dev` from `upstream/dev`, integrate new
upstream commits into `main` and active feature branches with reviewed merges, and resolve any
cross-feature conflicts there. Keep independent features free of unrelated downstream branding or
changes. Before publishing anything, verify the upstream base and review the resulting diff. Sync
`main` into `release` only when preparing a new release. Do not push `upstream-dev` while inherited
upstream workflows could run in the fork.

### Mirror safety in the fork

The `upstream-dev` mirror carries upstream workflow files (`.github/workflows/ci.yml`, the Android and
iOS release and deploy workflows, and PR automation). Pushing `upstream-dev` to the fork can trigger
those workflows. Keep `upstream-dev` local-only and never push it to the fork with GitHub Actions
enabled. It tracks `upstream/dev` through its configured upstream tracking branch, so syncing does
not require a local branch named `dev`.

If publishing a mirror is required, make the protection enforceable before the push:

- Disable GitHub Actions in the fork repository (Settings > Actions > General > Actions
  permissions > Disable actions), or push only to a mirror repository that has no
  `.github/workflows` files.
- Confirm in Settings > Rules > Rulesets and Settings > Branches that no branch rule or
  ruleset runs, requires or depends on upstream workflows.
- Never push the `upstream-dev` mirror to a fork repository with Actions enabled and upstream
  workflow files present.

These GitHub Actions, default branch and ruleset checks remain maintainer actions.

### Fork repository settings

- The fork GitHub default branch must be `main`, not the `upstream-dev` mirror or the `release`
  snapshot (Settings > General > Default branch). The fork release workflow's draft step compares
  the built workflow files with the repository default branch; because it runs from the `release`
  snapshot synced from `main`, that check expects the workflow files on `main` to match the built
  ones. If the default branch is the `upstream-dev` mirror, that check compares against upstream
  workflows. Keep `main` as the default branch or adjust the workflow check before a cloud release.
- Fork workflow guards and documentation URLs reference the repository
  `eugene-reim/opencode-mobile-extended` (`if: github.repository ==
  'eugene-reim/opencode-mobile-extended'` in `fork-ci.yml` and `fork-build.yml`). The fork
  was renamed from `eugene-reim/opencode-android`; if the repository is renamed again,
  update those guards and URLs together, otherwise the fork workflows skip.

For each upstream update:

1. Fetch `upstream/dev` and review changes affecting downstream features, dependencies,
   security and server API.
2. Fast-forward `upstream-dev` to the fetched upstream commit and integrate upstream into
   the relevant active feature branches.
3. Resolve feature-level conflicts; keep upstream behavior wherever possible.
4. Run relevant feature tests and review each patch.
5. Integrate the reviewed changes into `main`. Review interactions between features and upstream
   workflow changes: remove or rewrite inherited workflows that would run Anomaly's Android Play
   publishing, iOS releases, relay deploys or PR-closing automation in the fork.
6. When preparing a release, sync `main` into `release` and run the full repository check, release
   build and applicable feature/device tests. Verify install/update, pairing and affected user
   flows. Publish only a reviewed build.

Upstream currently directs external contributors to issues rather than pull
requests. Discuss each improvement in the relevant upstream issue and offer
the clean feature diff and test results for the `android/` project, not this fork's
branches. Additional symbol fonts and custom font roles relate to upstream
[font customisation issue #102](https://github.com/anomalyco/opencode-mobile/issues/102).

## Build and verification

Follow the upstream `android/AGENTS.md` rules for application code. Two fork-specific
workflows cover integration and release:

- **OCX CI** (`.github/workflows/fork-ci.yml`) runs the complete debug checks under
  `android/` on pushes to `main` or manual dispatch. Documentation-only pushes do not trigger
  it. Superseded CI runs are canceled automatically. No release APK is built or signed.
- **OCX release** (`.github/workflows/fork-build.yml`) is manual-only and runs the same
  complete debug checks under `android/`, then assembles and lints an unsigned Release APK. A
  separate runner signs it after environment approval, and another job creates a draft
  prerelease. Ordinary CI cannot cancel a release run.

Both build jobs use stable debug version metadata (versionCode 1 and
versionName 0.1.0-ci), the upstream Maven mirror (`.github/gradle/maven-mirror.init.gradle.kts`),
and the trusted Gradle cache. Release-specific version metadata is applied only during
Release assembly. Runner resources and command wall time, CPU time and maximum
resident memory are reported in the logs. Command resource totals may not
include detached Gradle or Kotlin daemons. Keep the upstream four-worker
limit in `android/gradle.properties` until runner measurements justify a different setting.

The signing job has read-only repository permissions, never checks out or
executes repository code, and checks the exact build digest, package identity
`io.github.eugenereim.ocx`, version and signing certificate. A separate job without signing
credentials creates a draft prerelease; review and publish that draft manually.
Keep upstream automation on the mirror inactive; do not enable or dispatch its
Android, iOS or relay release workflows in the fork.

From `android/`, run `scripts/check.sh` for translations, debug assemblies, lint and all JVM
tests. Run `./gradlew :app:assembleRelease :app:lintRelease` with explicit
`OC_VERSION_CODE` and `OC_VERSION_NAME` for release verification.
Run device validation appropriate to the changed feature before publishing; the old
fork's native instrumentation suite was not carried into this monorepo port.

## Cloud release workflow

Sync `main` into `release`, then open Actions > OCX release > Run workflow on the
release branch. Enter a version name (for example 0.1.0-ocx.1). For checks only,
dispatch OCX CI on `main`. Approve the signing
deployment after inspecting the source revision and build result. The workflow
uses versionCode 1000 + the release workflow run number. Keep the existing
workflow filename (`fork-build.yml`) and do not reset this counter or
publish an older draft over a newer version. Re-running a published build must not
replace its assets. Inspect the signed APK and draft release notes, then publish
the draft as an experimental prerelease.

The release environment permits only the release branch, requires a reviewer,
and disallows administrator bypass. Its only signing secrets are
ANDROID_KEYSTORE_BASE64 and ANDROID_KEYSTORE_PASSWORD. Never expose them to
build jobs, pull requests, or the publication job. Keep a local encrypted backup
of the original key and password. Do not approve unreviewed workflow changes.
A signing certificate change requires an explicit migration plan.

### Release recovery

Do not change workflow files or the default branch while a release is running
or awaiting approval. GitHub may reject release creation for a built commit
with different workflow files, even with contents: write. Do not broaden the
workflow token, introduce a personal token, or retarget the release to a
different commit to avoid this restriction.

If signing succeeded but draft creation failed, download the exact signed
artifact from the reviewed run before its retention expires. Verify the APK
SHA-256 against the signing job output, its package, version, certificate,
and source-commit.txt against the run. The maintainer can create a draft
prerelease manually through GitHub with the exact source commit and unused
version tag, upload the APK and checksum, and review it before publishing.
Alternatively dispatch a new release from the current revision and review
its signing deployment. Never overwrite an existing version or tag.

## Upstream-only inherited files

These files are inherited from upstream and are inert in the fork. Do not run them or call
them from fork workflows:

- `.github/release/android/**` (upstream Play signing, publishing and artifact scripts)
- `.github/release/relay/**` (upstream relay deployment scripts)
- `.github/release/notes.sh` (upstream release notes helper)
- `android/docs/releasing.md` (upstream Play release process documentation)
- `.github/CODEOWNERS` (upstream review ownership)

Keep them for upstream documentation context unless a repository-wide search confirms that no
fork workflow, script or doc needs them; only then consider deleting them. Do not weaken
signing or workflow guards.

## Local signing and distribution

Use a permanent fork-owned signing key. Keep it outside the repository, restrict
its filesystem permissions and maintain an encrypted, independently recoverable
backup. Never publish the key, password, pairing tokens, personal logs or server
configuration. Never regenerate the signing key for routine updates.

Build unsigned APKs without credentials. Verify the input and align the APK before
signing with Android SDK zipalign and apksigner. Verify the output certificate and
alignment, application ID, release flags and version code, and generate SHA-256.
Keep a record of the exact source commit, version, certificate digest, APK digest,
test reports and R8 mapping locally. Do not include private diagnostic data in public
artifacts.

Use the public OCX package ID `io.github.eugenereim.ocx` and the same
signing certificate for all updates. Earlier OCX builds used
`io.github.eugenereim.opencode` and, before that, other private test IDs; those
builds are not public update targets. Increase versionCode for
each public release; prefer the cloud workflow counter to avoid collisions. The
version name should identify the fork version and the release notes should
identify the upstream revision. Treat unsigned CI artifacts as build
outputs, not trusted installable releases.

Publish signed APKs and checksums as experimental GitHub prereleases only after
review. Preserve all MIT and bundled third-party license notices. Use clear
unofficial branding; do not claim affiliation or use upstream Play release credentials.
Do not promise an update schedule, device compatibility or security support that
the maintainer cannot provide.

## Risks and stopping conditions

- Upstream security fixes and protocol changes may require prompt integration.
- Changes to core storage and text rendering are especially likely to conflict.
- Separate Android package data does not migrate automatically between the official app,
  earlier OCX builds and this package ID.
- A lost signing key prevents seamless updates of existing installations.
- User-supplied fonts are untrusted; keep bounded validation and Android security
  updates. An optional font must never block normal app rendering.
- Keep generated translations subject to native-speaker review.
- Public distribution creates maintenance expectations; keep releases experimental
  until broader device and real-world testing is available.

If maintaining the downstream patch set becomes costly, prefer freezing new
features and offering improvements to upstream over developing an incompatible
client.
