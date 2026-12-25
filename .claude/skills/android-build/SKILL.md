---
name: android-build
description: "Build, test, lint, coverage and CI commands for the Runatal Android app. Use for any Gradle task, for an APK or AAB, for unit or instrumented tests, for Detekt, lint or JaCoCo, and to debug a CI failure."
---

# Android Build

## Commands

```bash
# Build
./gradlew assembleDebug              # Debug APK
./gradlew assembleRelease            # Release APK (needs signing)
./gradlew bundleRelease              # AAB for Google Play

# Test
./gradlew testDebugUnitTest --tests "*ClassName"   # One test class
./gradlew testDebugUnitTest          # Debug JVM tests
./gradlew testReleaseUnitTest        # Release JVM tests
./gradlew connectedDebugAndroidTest  # Instrumented tests (needs an emulator)

# Coverage
./gradlew testDebugUnitTest jacocoProjectCoverageReport   # Project report
./gradlew jacocoTransliterationCoverageVerification       # Transliteration gate
./gradlew jacocoTranslationCoverageVerification           # Translation gate

# Static analysis
./gradlew detekt                     # Zero issues allowed
./gradlew lintDebug                  # Android lint

# Combined
./gradlew check                      # Detekt, lint, unit tests and both coverage gates
```

- `check` does not build the APK or run the instrumented tests. CI does both.
- If `build-gate` is installed, start each heavy command with it: `build-gate -- ./gradlew testDebugUnitTest`.

## Key build facts

- **Module**: `:app` only
- **SDK levels**: `app/build.gradle.kts`
- **JDK**: 21 runs Gradle (`gradle/gradle-daemon-jvm.properties`); the bytecode target is Java 17
- **Gradle version**: `gradle/wrapper/gradle-wrapper.properties`; the configuration cache is on
- **Library and plugin versions**: `gradle/libs.versions.toml`

## Detekt rules

`detekt.yml` is the source of truth. These thresholds cause most failures:

- `MaxLineLength`: 120 (imports and packages are excluded)
- `LongMethod`: 100 lines. Files `*Screen.kt` and `*Widget.kt` in `ui/` are excluded; other composables are not
- `LongParameterList`: 8 for functions, 7 for constructors. Default parameters, data classes and `@Composable` functions are ignored
- `TooManyFunctions`: 15 for each file, class or interface, 11 for each object or enum. `dao/` and `repository/` are excluded
- KDoc is necessary for public classes and functions, except in tests and `*Screen.kt`

If `@Suppress("RuleName")` is necessary, add a comment with the reason.

## Coverage

Two line-coverage gates run in `check` and in CI. Both count JVM unit tests only. Their thresholds are in `app/build.gradle.kts`.

- `jacocoTransliterationCoverageVerification`: `domain/transliteration`
- `jacocoTranslationCoverageVerification`: the translation engines, repository, dataset provider, backfill worker and `TranslationViewModel`

`jacocoProjectCoverageReport` only reports. Its output is `app/build/reports/jacoco/projectCoverage/html/index.html`.

## CI (`.github/workflows/ci.yml`)

- `dependency-check`, `lint`, `test` and `instrumented-test` start independently. `build` waits for the first three.
- `release-check` builds the APK and AAB, checks the versions and tests signing with a temporary key.
- `test` runs the unit tests and both coverage gates.
- `instrumented-test` runs on an emulator on Ubuntu for pull requests, `main` and manual runs. It fails if a test is skipped. It also uploads the merged coverage to Codecov.
- Unresolved debug dependencies fail the job. Pull requests must also pass dependency review at high severity.

## Troubleshooting

- **KSP error**: read the first `e: [ksp]` message and correct the annotated source. KSP has its own version numbers, so its version does not equal the Kotlin version. Run `clean` only when there is evidence of a stale cache.
- **Room schema mismatch**: run `./gradlew kspDebugKotlin` and examine the JSON diff in `app/schemas/`.
- **`preBuild` fails in `validateTranslationCuration`**: a row in `app/src/main/translationSeed/translation/` breaks `docs/translation/CURATION_POLICY.md`.
- **Configuration cache error**: run the task with `--no-configuration-cache` to find out if the cache is the cause.
