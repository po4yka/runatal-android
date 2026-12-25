# Runatal architecture

Runatal is an offline Android application. The repository has one Gradle module, [app](../app/build.gradle.kts).
The [Kotlin source root](../app/src/main/java/com/po4yka/runatal/) contains the packages below.

## Screen and data flow

1. A Compose screen in `ui/screens` collects ViewModel state with `collectAsStateWithLifecycle()`. It sends user actions to the ViewModel.
2. The ViewModel calls a use case or repository. Hilt modules in `di` supply the implementations and dispatchers.
3. Room stores content. DataStore stores preferences. Changes flow back to the ViewModel and screen.
4. [Navigation 3](../app/src/main/java/com/po4yka/runatal/ui/navigation/NavGraph.kt) uses serializable keys in `Routes.kt` and an entry provider. Entry metadata identifies onboarding and the top-level tabs. Other entries use detail transitions.

`domain` contains models, repository contracts, use cases, and text engines. It has no Android or data-layer imports.
`data/repository` contains the implementations and the archive, pack, and reference contracts.

## Storage and upgrades

[RunatalDatabase](../app/src/main/java/com/po4yka/runatal/data/local/RunatalDatabase.kt) uses Room 3.
[DatabaseModule](../app/src/main/java/com/po4yka/runatal/di/DatabaseModule.kt) registers migrations.
Keep [exported schemas](../app/schemas/) in version control. Test upgrades from old schemas and verify the data as well as the table definitions.

- `data/local/dao` contains queries and transactions. Active history excludes inactive quotes before it applies the display limit.
- `data/seed` contains the built-in quotes, packs, and rune references. Stable keys identify pack entries across text changes. A user edit can detach a reused quote from a built-in pack.
- `data/preferences` reads and writes the DataStore that `DataStoreModule` supplies. The app and widget share reading preferences.

## How a quote becomes runes

[TransliterationFactory](../app/src/main/java/com/po4yka/runatal/domain/transliteration/TransliterationFactory.kt) selects a direct transliterator for Elder Futhark, Younger Futhark, or Cirth.
The quote stores its direct glyphs. When a mapping changes, migrate only values that match the previous generated output. Preserve custom values.

[ResolveQuoteRenderingUseCase](../app/src/main/java/com/po4yka/runatal/domain/usecase/quote/ResolveQuoteRenderingUseCase.kt) uses the saved mode, fidelity, and Younger variant.
Historical translation has separate records and engine and dataset versions.
The [translation guide](translation/IMPLEMENTED_ARCHITECTURE.md) describes the engines and [curation policy](translation/CURATION_POLICY.md).
The experimental control is available in debug builds. Saved choices also apply in release builds.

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
