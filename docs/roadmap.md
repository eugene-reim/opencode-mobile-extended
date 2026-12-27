# OpenCode Extended roadmap

OCX is a maintained downstream patch set of [OpenCode Mobile](https://github.com/anomalyco/opencode-mobile), focused on the Android app under `android/`. The [issue tracker](https://github.com/eugene-reim/opencode-mobile-extended/issues) is the source of truth for individual tasks and their status. The roadmap has no fixed release dates.

## Delivered: 0.2.0 Custom Fonts

[0.2.0-ocx.1 (build 1009)](https://github.com/eugene-reim/opencode-mobile-extended/releases/tag/fork-build-1009) was released as a prerelease on 2026-12-27. It is based on `anomalyco/opencode-mobile` `dev` at `d69d73fec` and built from source commit `390f9b816c660c136af520ba00fb41fd3153971c`. This release uses the separate applicationId `io.github.eugenereim.ocx`; earlier OCX builds used `io.github.eugenereim.opencode` and do not update in place.

Delivered scope:

- Independent custom interface font, code font and additional symbol font roles.
- Unified Settings > Appearance > Fonts screen.
- TTF and OTF import via the system file picker.
- Preview, save, cancel, reset and recovery controls.
- Localization across 62 locales.
- Integrated QA, signed release and device validation.

Issues #8, #9, #10, #11 and #12 are Done and closed, along with umbrella issue #5.

Compatibility validation on API 33 and API 35 isolated AVDs passed full app-level release validation with 0.2.0-ocx.1 build 1009, API 34 covered by physical device validation from #12, and older native fixtures were reused.

[Milestone](https://github.com/eugene-reim/opencode-mobile-extended/milestone/3) |
[Parent issue #5](https://github.com/eugene-reim/opencode-mobile-extended/issues/5) |
[Architecture document](../android/docs/features/custom-fonts-design.md) |
[Upstream issue #102](https://github.com/anomalyco/opencode-mobile/issues/102)

## Earlier delivered: first public experimental release

[0.1.0-ocx.2 (build 1008)](https://github.com/eugene-reim/opencode-mobile-extended/releases/tag/fork-build-1008) introduced additional symbol fonts, separate application identity, OCX branding and reviewed signed distribution.

## Current: post-0.2.0 follow-up

[Milestone](https://github.com/eugene-reim/opencode-mobile-extended/milestone/1)

Issues #1, #2 and #4 are Done and closed. The remaining follow-up item is:

- [#3](https://github.com/eugene-reim/opencode-mobile-extended/issues/3): Evaluate CI efficiency without weakening release checks (Backlog).

## Next: discovery

[Milestone](https://github.com/eugene-reim/opencode-mobile-extended/milestone/2)

- [#6](https://github.com/eugene-reim/opencode-mobile-extended/issues/6): Audit scrolling and streaming performance (Backlog).
- [#7](https://github.com/eugene-reim/opencode-mobile-extended/issues/7): Audit mobile usability (Backlog).

Discovery items are proposals, not implementation or release commitments. Promote them to planned work after scope, evidence and acceptance criteria are reviewed.

## Maintainer project

[OpenCode Extended - Development](https://github.com/users/eugene-reim/projects/3)
is the maintainer's GitHub Projects board. It is currently private; public Issues
and milestones remain accessible to contributors. One project contains the Kanban,
Backlog, Bug Tracker, Roadmap, Release QA and History views. Do not duplicate issues into
separate boards. The bug tracker filters the `bug` label, and Release QA filters
`status:needs-verification`. History shows closed issues. Created, Updated and
Closed are automatic timestamps; planned dates are optional, not release promises.

Use the project's Status field for delivery state:

- Backlog: not scheduled.
- Ready: reviewed and ready to start.
- In Progress: actively being implemented or investigated.
- Verification: implementation or evidence awaiting validation.
- Waiting: an explicit dependency or external event is blocking progress.
- Done: acceptance criteria met and issue closed.

When creating a downstream issue, check whether it was automatically added to
the project; add it only if absent, then set its status. Use sub-issues for
coherent parts of a larger feature.
Move an existing issue rather than creating duplicate draft cards. Use labels
for area, type, priority and verification/investigation needs; milestones for
release scope. Update the issue with test evidence, blockers and next steps before
moving status. Agents should preserve the user's existing project and verify
access before project changes. If project access is unavailable, update the
issue when authorized and report the missing project access instead of guessing.

## Working with issues

Use one issue per coherent change. Keep upstream defects and OCX-specific work distinct. Use area labels for routing, priority labels for scheduling, and status labels to identify work that requires investigation or verification. Link changes and test evidence to the issue; close it only after the acceptance criteria are met. Do not expose private server data in public issues.

See [downstream maintenance](fork-maintenance.md) for branch, testing and release policy.
