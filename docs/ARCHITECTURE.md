# Runatal architecture

Runatal is an offline Android application. The [app](../app/build.gradle.kts) module contains the application.
The [macrobenchmark](../macrobenchmark/build.gradle.kts) test module runs in a separate process.
The [Kotlin source root](../app/src/main/java/com/po4yka/runatal/) contains the packages below.

## Screen and data flow

1. The activity-scoped `AppViewModel` waits for a committed preference snapshot. A read failure offers a retry and preserves the navigation stack. A Compose screen in `ui/screens` collects ViewModel state with `collectAsStateWithLifecycle()`. It sends user actions to the ViewModel.
2. The ViewModel calls a use case or repository. Hilt modules in `di` supply the implementations and dispatchers.
3. Room stores content. DataStore stores preferences. Changes flow back to the ViewModel and screen.
4. [Navigation 3](../app/src/main/java/com/po4yka/runatal/ui/navigation/NavGraph.kt) uses serializable keys in `Routes.kt` and an entry provider. Entry metadata identifies onboarding and the top-level tabs. Other entries use detail transitions. Windows narrower than 600 dp show the bottom bar. Wider windows use a Material 3 navigation rail. Both use the same back stack.
5. Screens collect transient messages only while the entry is resumed. Library and Archive retain undo receipts until the snackbar returns a result. The quote editor stores completion in `SavedStateHandle`. Recreation after an edit or deletion cannot repeat the mutation.

`domain` contains models, repository contracts, use cases, and text engines. It has no Android or data-layer imports.
All UI repository contracts are in `domain/repository`. Hilt binds them to the implementations in `data/repository` and `data/preferences`. The UI has no imports from `data`.
The [layer tests](../app/src/test/java/com/po4yka/runatal/architecture/LayerArchitectureTest.kt) check these boundaries and verify the class and method names in the hand-written baseline profile.

## Storage and upgrades

[RunatalDatabase](../app/src/main/java/com/po4yka/runatal/data/local/RunatalDatabase.kt) uses Room 3.
[DatabaseModule](../app/src/main/java/com/po4yka/runatal/di/DatabaseModule.kt) registers migrations.
Keep [exported schemas](../app/schemas/) in version control. Test upgrades from old schemas and verify the data as well as the table definitions.

- `data/local/dao` contains queries and transactions. Active history excludes inactive quotes before it applies the display limit.
- `data/seed` contains the built-in quotes, packs, and rune references. Stable keys identify pack entries across text changes. A user edit can detach a reused quote from a built-in pack.
- `data/preferences` reads and writes the DataStore that `DataStoreModule` supplies. The app and widget share reading preferences. Display observers retry after I/O errors. Startup, notification delivery and widget scheduling require successful reads. If the preferences file is corrupt, recovery disables reminders and selects manual widget refresh. It does not modify Room.
- The app applies the launcher icon after DataStore commits the selection. Android 13 and later update all aliases in one transaction. Older versions enable the selected alias first.

## How a quote becomes runes

[TransliterationFactory](../app/src/main/java/com/po4yka/runatal/domain/transliteration/TransliterationFactory.kt) selects a direct transliterator for Elder Futhark, Younger Futhark, or Cirth.
The quote stores its direct glyphs. When a mapping changes, migrate only values that match the previous generated output. Preserve custom values.

[ResolveQuoteRenderingUseCase](../app/src/main/java/com/po4yka/runatal/domain/usecase/quote/ResolveQuoteRenderingUseCase.kt) uses the saved mode, fidelity, and Younger variant.
Historical translation has separate records and engine and dataset versions.
The [translation guide](translation/IMPLEMENTED_ARCHITECTURE.md) describes the engines and [curation policy](translation/CURATION_POLICY.md).
Debug builds pre-load the experimental datasets. Release builds load them on demand for saved choices.
The translation repository runs cache decoding and translation on the injected default dispatcher.

## Background work

[RunatalApplication](../app/src/main/java/com/po4yka/runatal/RunatalApplication.kt) supplies the WorkManager configuration and starts application observers.
The manifest disables automatic WorkManager initialization. Hilt provides worker dependencies.

The Glance widget uses `ui/widget`. Its cache retains the selected active quote across process restarts.
The sync manager observes library and preference changes. Manual mode allows a tap to select a new quote.
Notification settings and delivery state are separate. The delivery path checks permission and channel availability.

## Verification

See [the build and test commands](../README.md) and [Android CI](../.github/workflows/ci.yml).
JVM tests include architecture rules, Robolectric database tests, ViewModel tests, and both text coverage gates.
Instrumented tests run on an emulator. A skipped instrumented test fails the job.

### Cold startup

Run `./gradlew :macrobenchmark:connectedBenchmarkAndroidTest` on a physical Android device with API 29 or later.
The target uses release optimizations, debug signing and a separate application ID. It does not use the installed app's data.
The test completes onboarding before measurement, measures five cold starts and checks that Today appears.
Compare startup metrics on the same device. CI compiles both APKs. The emulator runs the separate StrictMode test
for direct rendering. Emulator timings do not establish performance on a physical device.
