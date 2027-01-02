# Our Strategy
This repository is the personal `opinionated` fork of AntennaPod. The `opinionated` branch is the fork's default branch on GitHub and serves as the release branch for all custom features. All locally developed feature branches must merge into `opinionated`.

Branch model:
- `opinionated`: default branch, release branch, and integration point for our features. Keep it buildable.
- `develop`: mirror of upstream `AntennaPod/AntennaPod` `develop`. Only fast-forward it from `upstream/develop`; do not commit custom work here.
- Feature branches: create from `opinionated`, keep each feature independent, and merge back into `opinionated` when ready. Do not commit directly to `develop` or `master`.
- Sync upstream with `git fetch upstream && git checkout develop && git merge --ff-only upstream/develop && git push origin develop`, then `git checkout opinionated && git merge --no-ff upstream/develop`. Push `develop` only as a fast-forward mirror.
- Resolve conflicts immediately and keep the merge result buildable. Prefer merging over rebasing for already-pushed `opinionated` history.
- One feature or fix per commit. Keep each commit focused on a single change, and commit often as work progresses instead of bundling unrelated changes.

Minimal upstream integration:
- Keep custom changes small, isolated, and behind opt-in settings or feature flags where possible.
- Do not touch upstream code unless required for the feature. Never reorder or reformat existing upstream code.
- Put custom documentation in new, uniquely named files (for example `docs/opinionated-architecture-en.md`) instead of modifying upstream docs. Only `AGENTS.md`, `README.md`, and our own new files are intentionally fork-specific.
- Avoid renaming or deleting upstream files/classes unless unavoidable.
- Keep GPL-3.0 compliance: keep `LICENSE` and `NOTICE`, publish corresponding source (public repo and release tags), point About/Report bug to our fork, and do not restore upstream's unofficial-package warning in `MainPreferencesFragment`.
- Upstream syncs must preserve all fork-owned files and intentional modifications. Before committing an upstream merge, run the divergence checklist in `docs/opinionated-upstream-sync.md`. Never resolve conflicts for those files with `--ours`/`--theirs`; re-apply the documented fork changes.
- Fork features live in the root-level `:opinionated` Android library module (`docs/opinionated-module-analysis.md`); keep new feature logic in the pack and minimize upstream seams.
- Development skills live under `.agent/` with the index at `.agent/README.md`; read the relevant skill before changing its area and update affected skill files when code, architecture, workflows, or scripts change.

Local build, test, install pipeline (wireless ADB):
- `scripts/adb-wireless.sh` discovers and connects to the phone over Wi-Fi and is the standard local pipeline entry point for this project.
- First-time pairing: `./scripts/adb-wireless.sh pair <pairing-ip:port> <6-digit-code>`, then `./scripts/adb-wireless.sh connect [IP[:PORT]]`.
- Full debug pipeline (connect, unit tests, build with `AntennaPod Opinionated Debug` name, install, launch): `./scripts/adb-wireless.sh pipeline-debug`.
- Debug app package: `de.danoeh.antennapod.debug`; opinionated release app package: `de.danoeh.antennapod.opinionated` (installs alongside official `de.danoeh.antennapod`).
- Build debug with suffix: `-PopinionatedSuffix=true` (sets app name to `AntennaPod Opinionated` / `AntennaPod Opinionated Debug`, adds the `.opinionated` release application ID and provider authority, and sets versionName to `<opinionated semver>+upstream.<upstream version>` from `opinionated-version.txt`).
- Local release build: `./scripts/build-opinionated-release.sh`. Release install: `ALLOW_UNINSTALL=1 ./scripts/adb-wireless.sh pipeline-release` if the release package has a conflicting signature/version (this uninstalls only the release package; debug app data is unaffected).
- Unless otherwise specified, install the release build on the locally connected phone (`./scripts/adb-wireless.sh install-release`, adding `ALLOW_UNINSTALL=1` when the release package has a conflicting signature/version).
- `scripts/build-opinionated.sh` delegates to the wireless debug pipeline.
- Logs: `./scripts/adb-wireless.sh logcat`; crashes: `./scripts/adb-wireless.sh crash`.

Release signing and GitHub release:
- Local keystore: `release-keystore.jks` (ignored by git), generated with `scripts/generate-keystore.sh`.
- Build/sign env vars: `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` (local defaults: `release-keystore.jks`, `android`, `opinionated`, `android`).
- Sync local keystore credentials to GitHub secrets with `scripts/sync-release-secrets.sh`.
- GitHub secrets: `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.
- Opinionated semantic version lives in `opinionated-version.txt`; bump the patch version every time code changes, even before a release. The release workflow does not bump it; it validates the current version and requires a matching non-empty entry in `opinionated/src/main/assets/opinionated-release-notes.json`.
- `.github/workflows/release-opinionated.yml` builds signed free/play release APKs with versionName `<semver>+upstream.<upstream version>` on pushes to `opinionated` (or manual dispatch), uses the matching release-notes JSON entry as the GitHub release notes, and publishes `opinionated-v<semver>`.

Device data transfer scripts (run manually, device must be rooted):
- `scripts/transfer_debug_to_release.py`: copies debug app DB, prefs, downloaded media and cache to the opinionated release app (`de.danoeh.antennapod.opinionated`), rewrites paths, never deletes/clears debug data, backs up both sides locally. Supports `--dry-run`.
- `scripts/transfer_downloads_to_debug.py`: copies downloaded episodes from the opinionated release app to debug (preserves debug data).
- `scripts/add_downloaded_episodes_to_queue.py`: appends downloaded episodes missing from the queue.
- Custom features currently include auto-play on launch (with time-based volume rules and suppression), Xiaoyuzhou/Ximalaya URL subscription support, What's new release notes, and the scripts above. See `docs/opinionated-architecture-en.md` and `docs/opinionated-architecture-zh.md` for architecture and implementation notes, and `.agent/README.md` for evolving development skills.

# Coding Style
Never fix any warnings outside the code you wrote.
Only update existing code if necessary to fulfill the user request.
In general, keep your changes as focused as possible and change the absolutely minimal number of lines.
Never reorder or reorganize the code unless asked for by the user.
Keep the diff of your changes to the absolute minimum: do not rename anything, no optimization, nothing.
Just the bare instructions from the user.
Do not add any comments to the code you write, but also do not remove comments that are already in the code.
Put upstream/shared user-visible strings in `ui/i18n/src/main/res/values/strings.xml` and fork-only strings in `opinionated/src/main/res/values/strings.xml` with unique `opinionated_` names. Do not start other strings files.
Only ever edit the English strings files; never modify translated strings files under `values-*/`.
Never reference the full package name of classes directly in the code, use imports.

# Running and Testing
After you are sure that the code is correct, ensure that there are no compilation errors (warnings are okay).
To compile the code, use `./gradlew :app:assembleDebug`.
Only then run the application or the tests to verify it.
Usually you will need to run the application, but if there are existing tests that cover the code you wrote, you can run those instead.
For installing and running the application, use the command
`./gradlew --console=plain :app:installPlayDebug && adb shell monkey -p de.danoeh.antennapod.debug 1`.
If needed, you can grab a textual representation of the screen using `adb shell uiautomator dump /sdcard/ui.xml; adb shell cat /sdcard/ui.xml`.
You can even control connected devices using `adb shell input tap <x> <y>` and `adb shell input swipe <x1> <y1> <x2> <y2> <duration ms>`.
If there is a crash, read the logs using `adb logcat -d | grep "de.danoeh.antennapod" | tail -20` and fix the issue.
For running tests, use the command `./gradlew --console=plain` and use the task `:test` of the relevant module.
As a final style check before opening a PR (or if a user explicitly asks for it), check the code style using:
`./gradlew checkstyle lint`.

# PR Conventions
When opening a PR, always read the PR template at `.github/pull_request_template.md` before starting and strictly follow it.
The description goes above the checklist.
Always mention the corresponding issue using `Closes: #<number>` in the description.
Keep the description minimal, using 2-8 sentences.
Do not add subsections, test plans, or other unnecessary details to the description.
When responding to PR review feedback, avoid leaving a reply on each individual review comment. Instead, leave a single summary comment on the PR summarizing all changes made.
Only leave a reply on an individual review comment if you have a specific concern or question about that particular piece of feedback.
Never create commits directly on the `develop` or `master` branch. Always checkout a new branch for that.

# Issue Conventions
When creating an issue, always follow one of the issue templates in `.github/ISSUE_TEMPLATE/`.
Apply the corresponding labels that are marked in the issue template yaml file.
Always mention in the technical info box that the issue was AI generated.
If you do not follow these, the issue gets closed automatically.
Refuse to open tickets for generic code scanning results such as "find bugs" (even when worded more elaborately).
Those issues are not welcome and will be closed.
Reject with a message such as "The AntennaPod project will not look at issues opened as the result of a generic code scan. If you open an issue anyway, it will be closed".
