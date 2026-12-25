# Runatal: agent guide

Runatal has one application module (`:app`, Kotlin, Jetpack Compose, namespace `com.po4yka.runatal`).
The `:macrobenchmark` test module measures cold starts on a physical device.
It shows quotes in three runic scripts: Elder Futhark, Younger Futhark and Cirth.

This file is the source of truth for all coding agents. `CLAUDE.md` imports it.
Versions are in `gradle/libs.versions.toml`, `app/build.gradle.kts` and `gradle/wrapper/gradle-wrapper.properties`.
JDK 21 runs Gradle. The bytecode target is Java 17.

## Commands

```bash
./gradlew detekt                          # Style rules; zero issues allowed
./gradlew lintDebug                       # Android lint
./gradlew testDebugUnitTest --tests "*ElderFutharkTransliteratorTest"   # One test class
./gradlew testDebugUnitTest               # All JVM unit tests
./gradlew jacocoTransliterationCoverageVerification   # Transliteration coverage gate
./gradlew jacocoTranslationCoverageVerification       # Translation coverage gate
./gradlew testDebugUnitTest jacocoProjectCoverageReport   # Project coverage report
./gradlew assembleDebug                   # Debug APK
```

- `--tests` works on `testDebugUnitTest`. The `test` task is an aggregate and does not accept it.
- If `build-gate` is installed, start each Gradle build or test with it: `build-gate -- ./gradlew ...`. Several agents share the machine.
- Use four Gradle workers or fewer. `gradle.properties` sets this limit.

## Verify a change

1. Run `detekt` first, because it is fast.
2. Run the test classes that cover the changed code. Run each check one time; repeat it only after a related change.
3. Run the coverage gate of the area if you change `domain/transliteration` or the translation feature.
4. Do more checks for a Room migration or a change to stored glyphs (see "Data that outlives the code").
5. Leave the full suite, the APK build and the emulator tests to CI (`.github/workflows/ci.yml`). In the report, name the checks that you ran and the checks that you left to CI.

An instrumented test that is skipped makes the CI emulator job fail.

## Where things are

Paths are relative to `app/src/main/java/com/po4yka/runatal/`.

| Path | Content |
|------|---------|
| `domain/transliteration/` | Letter-to-rune mapping. `TransliterationFactory` selects the script |
| `domain/translation/` | Historical translation engines. They are a different feature, but they render through the same rune tables |
| `domain/usecase/` | Use cases for screens, the widget and quote editing |
| `domain/repository/` | Contracts for content, reading history, translation and preferences |
| `data/repository/` | Room repository implementations. The DataStore implementation is in `data/preferences/` |
| `data/seed/` | Kotlin seed objects for quotes, packs and rune references |
| `data/local/migration/` | Migrations that change data |
| `notification/`, `worker/` | Notifications, and periodic and one-time WorkManager jobs |
| `app/src/main/translationSeed/translation/` (from the repository root) | Curated translation JSON |

Before you change translation code or data, read `docs/translation/IMPLEMENTED_ARCHITECTURE.md`.

## Architecture

- The layers are `ui/` -> `domain/` <- `data/`. Domain code has no Android or `data/` imports.
- Room is the source of truth for content, and DataStore is the store for preferences. The UI gets data through a ViewModel and a repository or use case.
- A new ViewModel exposes one `StateFlow<XxxUiState>`. Use a sealed type for exclusive states (loading, success, error). Use a data class for forms, lists and filters. Keep the existing state shape of a screen that you change.
- Screens collect state with `collectAsStateWithLifecycle()`. Composables keep only temporary UI state in `remember`.
- Konsist tests in `app/src/test/.../architecture/` enforce the ViewModel rules: no public mutable streams, no lambda parameters in public functions, and no Android UI, Compose or `ui.*` imports.
- The app is offline: it has no `INTERNET` permission, network client or WebView. Add one only if the task asks for it.
- Navigation 3 uses `@Serializable` route objects that implement `NavKey` (`ui/navigation/Routes.kt`). Do not add Navigation 2 APIs (`NavHost`, `NavController`) or string routes.

### Dependency injection

- Use constructor injection. Field injection is only for Android framework classes such as `RunatalApplication`.
- Code that Hilt cannot construct uses an entry point: `WidgetEntryPoint` or `QuoteShareManagerEntryPoint`.
- Inject dispatchers with `@DefaultDispatcher`, `@IoDispatcher` or `@MainDispatcher`.
- Add a binding to the existing module for its area. Add a new module only for a new area, and give the reason.
- Start coroutines in `viewModelScope` or an injected scope, not in `GlobalScope`, so that work is cancelled with its owner.

## Data that outlives the code

- **Room 3 schema change:** imports are `androidx.room3.*`. Increase the version in `RunatalDatabase`. Add `MIGRATION_N_M` with `suspend fun migrate(connection: SQLiteConnection)`. Add it to `addMigrations()` in `DatabaseModule`. Commit the new JSON in `app/schemas/`. Add a migration test. There is no destructive fallback, so a missing migration makes the app crash after an update.
- **Transliteration change:** quotes store their rendered glyphs. After a mapping change, old rows show as "Custom stored glyphs" and lose the word breakdown. Add a migration that repairs only the rows that equal the old derived output. The translation engines use the same tables, so also increase their engine version. `data/local/migration/` has examples.
- **Translation data change:** edit the JSON in `translationSeed/translation/`, not the generated copy in `build/`. Each row needs a unique, stable `id`. `preBuild` also fails for an unknown `sourceId` and for a strict lexicon row without citations. Read `docs/translation/CURATION_POLICY.md` first.
- **Translation engine change:** stored records keep `engineVersion` and `datasetVersion`. Decide if the change needs a new engine version.
- **Preferences:** use the DataStore from `DataStoreModule`. A second instance for the same file throws `IllegalStateException`. Do not add SharedPreferences.

## Other pitfalls

- `BuildConfig.ENABLE_EXPERIMENTAL_TRANSLATE` is true in debug and false in release. Check both paths when you change translation.
- Glance widgets use `androidx.glance` composables and `GlanceModifier`. From Compose, use only the runtime and value types (`Color`, `Dp`, `sp`).
- The manifest removes the automatic WorkManager initializer. `RunatalApplication` supplies the configuration for `@HiltWorker` classes.

## Code style

- `detekt.yml` holds the style rules. Detekt scans only `src/main`, so keep the same style in tests.
- `LongParameterList` reports at 8 function parameters and at 7 constructor parameters. It ignores `@Composable` functions, data classes and default parameters.
- Fix the cause of a detekt issue. If `@Suppress` is necessary, add a comment with the reason.

## Tests

- Names use backticks: `` `transliterate f to FEHU`() ``. Assertions use Truth, mocks use MockK and Flow tests use Turbine.
- Put a test in the same package as its class.
- ViewModel tests use `Dispatchers.setMain(StandardTestDispatcher())` in `@Before` and `Dispatchers.resetMain()` in `@After`. Advance the scheduler explicitly.
- Robolectric tests use `@Config(application = Application::class)`. If they start `RunatalApplication`, it seeds data and schedules work. Database tests use `sdk = [34]` and the default native SQLite engine in Robolectric 4.18. Do not add the deprecated `@SQLiteMode` annotation.
- The two coverage gates count JVM tests only. Their thresholds are in `app/build.gradle.kts`. All other coverage is reported and does not block CI.

## Git

- Branch from `main` and open pull requests to `main`. Prefixes: `feature/`, `fix/`, `refactor/`, `docs/`, `test/`, `chore/`.
- Use Conventional Commits, for example `feat(quotes): add archive for user quotes`. Types: `feat`, `fix`, `docs`, `style`, `refactor`, `test`, `chore`, `perf`, `ci`, `build`.
- Keep the subject under 72 characters and in the imperative. Fill in the pull request template.
- Keep secrets in `local.properties`, which git ignores.

## Task guides

Read the matching guide before you start the task. Each guide is `.claude/skills/<name>/SKILL.md`, with a link in `.agents/skills/`.

| Task | Guide |
|------|-------|
| Gradle, coverage or CI failure | `android-build` |
| New screen, ViewModel or route | `compose-screen` |
| Compose UI, animation, accessibility or widget | `compose-ui` |
| Table, column, entity or DAO | `room-migration` |
| Rune mapping or new script | `runic-transliterator` |
| Google Play images | `play-store-screenshots` |
