# AntennaPod Opinionated Development Skills

These skills summarize how this fork is actually built, tested, released, and extended. They are derived from the upstream AntennaPod codebase plus the fork changes on `opinionated`.

## Skill Index

- [Architecture](skills/architecture/SKILL.md) - upstream AntennaPod module map, runtime data flows, and important implementation conventions.
- [Fork Seams](skills/fork-seams/SKILL.md) - `:opinionated` module boundaries, bootstrap hooks, and the rules for adding or preserving small upstream seams.
- [Fork Features](skills/fork-features/SKILL.md) - implemented fork behavior: auto-play and time-based volume rules, Xiaoyuzhou/Ximalaya subscriptions, What's new, spin-off screens, and queue continuation.
- [Build, Test, and Device](skills/build-test-device/SKILL.md) - Gradle builds, unit/static checks, wireless ADB workflow, installing debug/release APKs, and device debugging.
- [Release and Versioning](skills/release-versioning/SKILL.md) - semantic version bumps, curated release notes, signing, GitHub release workflow, and free/play flavors.
- [Upstream Sync](skills/upstream-sync/SKILL.md) - branch model, upstream fast-forward/merge process, fork divergence checklist, and GPL preservation.
- [Code Style](skills/code-style/SKILL.md) - minimal-diff rules, Java/Android conventions, strings/resources, imports, warnings, and tests.
- [Device Data Scripts](skills/device-data-scripts/SKILL.md) - rooted phone migration, download transfer, and queue repair scripts with data-safety rules.

## How Skills Evolve

1. Read the relevant skill(s) before changing their area.
2. When code, architecture, workflow, scripts, or user-visible behavior changes, update the affected `SKILL.md` file in the same change set.
3. Keep facts concrete: paths, class/method names, preferences keys, commands, and verification steps. Prefer current code over older docs when they disagree.
4. Add an entry to the evolution log below for meaningful changes to a skill or to a workflow it documents.

## Evolution Log

| Date | Change | Updated skills |
| --- | --- | --- |
| 2027-01-02 | Added initial skill set and What's new/release-notes workflow documentation. | All |
