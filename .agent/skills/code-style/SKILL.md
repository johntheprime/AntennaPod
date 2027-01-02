---
name: code-style
description: Apply the repository's minimal-diff, Java/Android, resource, and testing conventions.
---

# Code Style

## Purpose

Use this skill while editing code to avoid unnecessary diff, style violations, and upstream merge conflicts.

## Rules

- Keep changes focused and minimal; do not reorder/reformat existing code or refactor unrelated code.
- Do not fix warnings outside code you wrote.
- Do not add comments to new code; do not remove existing comments.
- Never reference a class by full package name in code; add imports instead (existing exception around `android.R` IDs/resources is fine where unavoidable).
- Fork-only user-visible strings go in `opinionated/src/main/res/values/strings.xml` with unique `opinionated_` names.
- Shared/upstream user-visible strings go in `ui/i18n/src/main/res/values/strings.xml`.
- Edit only English `values/strings.xml`; never modify `values-*` translations.
- Java 21 toolchain with `-Werror`; avoid unused imports/variables, raw deprecation warnings, and new lint/checkstyle errors.
- New fork logic belongs in `:opinionated`; upstream modules only get minimal generic seams.
- Preserve existing preference keys/defaults when extending fork settings.
- Offload DB reads/writes off UI thread; use `DBReader`/`DBWriter`, EventBus, WorkManager, RxJava following surrounding code.

## Resources and UI

- Android XML resource files must match `android-xml-formatter` style used in CI (`res/layout/*.xml`).
- Material dialogs/builders and existing app theme patterns are used in `:opinionated` UI (`MaterialAlertDialogBuilder`, `MaterialTimePicker`, `Slider`, `PreferenceFragmentCompat`).
- Use `IntentUtils.openInBrowser` for external URLs.

## Testing

- Unit tests use JUnit 4; Robolectric for UI/preferences fragments and dialogs (`@RunWith(RobolectricTestRunner.class)`).
- Tests live under `opinionated/src/test/java/de/danoeh/antennapod/opinionated/...`.
- Run module tests with `./gradlew --console=plain :opinionated:testPlayDebugUnitTest`.
- Compile app before full device verification: `./gradlew --console=plain :app:assembleDebug`.
- Static checks: `:opinionated:checkstyle`, `:opinionated:lintPlayDebug`, `:opinionated:spotbugsPlayDebug` (and repo `./gradlew checkstyle lint` before PR when applicable).
- Add/extend tests for logic changes and fork UI behavior.

## Maintenance

Update when coding conventions, checkstyle/lint setup, test patterns, or string policies change.

See also: [Build, Test, and Device](../build-test-device/SKILL.md), [Fork Seams](../fork-seams/SKILL.md).
