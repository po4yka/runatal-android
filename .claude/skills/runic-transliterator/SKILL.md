---
name: runic-transliterator
description: "Runic transliteration engine of the Runatal app: Elder Futhark, Younger Futhark and Cirth. Use to change a rune mapping, correct a transliteration bug, add a script, or work with stored glyphs and word breakdowns."
---

# Runic Transliteration Engine

Transliteration maps letters to runes. The historical translation engines in `domain/translation/` are a different feature, but they render through the same tables. A mapping change thus also changes translation output.

## Architecture

```
RunicTransliterator (interface: scriptName, transliterate)
  +-- ElderFutharkTransliterator    owns its tables
  +-- YoungerFutharkTransliterator  delegates to YoungerFutharkAlphabet
  +-- CirthTransliterator           delegates to CirthAlphabet (private-use code points)

TransliterationFactory (@Singleton)
  - create(script)
  - transliterate(text, script, youngerVariant = DEFAULT): String
  - transliterateWordByWord(text, script, youngerVariant = DEFAULT): TransliterationBreakdown
```

`YoungerFutharkVariant` is `LONG_BRANCH` or `SHORT_TWIG`.

## File locations

Paths are relative to `app/src/main/java/com/po4yka/runatal/`.

| What | Path |
|------|------|
| Interface, transliterators, factory | `domain/transliteration/` |
| Elder Futhark tables | `domain/transliteration/ElderFutharkTransliterator.kt` (`runicMap`, `digraphMap`) |
| Younger Futhark tables | `domain/transliteration/YoungerFutharkAlphabet.kt` (`longBranch`, `shortTwig`, `aliases`) |
| Cirth tables | `domain/transliteration/CirthAlphabet.kt` (`letters`, `sequences`) |
| Script enum | `domain/model/RunicScript.kt` |
| Stored renderings of a saved quote | `domain/usecase/addeditquote/EditableQuoteUseCases.kt` |
| Glyphs that the app and widget show | `domain/usecase/quote/ResolveQuoteRenderingUseCase.kt` |
| Data repairs after a mapping change | `data/local/migration/` |
| Cirth font notes (from the repository root) | `docs/fonts/CIRTH_FONT.md` |

## Change a mapping

1. Edit the table that owns the mapping. `shortTwig` depends on the key order of `longBranch`, so change the two together.
2. Add test cases for the changed letters and for each sequence that contains them.
3. Repair the stored data. Quotes store their rendered glyphs. When a stored value differs from the new output, `ResolveQuoteRenderingUseCase` treats it as custom and the word breakdown is empty. Add a migration that updates only the rows that equal the old derived output, so that glyphs edited by the user stay. Use the `room-migration` skill, and see `ElderFutharkSequenceMigration` for an example.
4. Increase the `engineVersion` of each affected engine in `HistoricalTranslationEngines.kt`. If you do not, cached translation records keep the old glyphs.
5. Run the tests of the script, the translation tests and both coverage gates:

```bash
./gradlew testDebugUnitTest --tests "*ElderFutharkTransliteratorTest"
./gradlew testDebugUnitTest --tests "*.domain.translation.*" --tests "*.data.translation.*"
./gradlew jacocoTransliterationCoverageVerification jacocoTranslationCoverageVerification
```

## Add a script

1. Add the enum value to `RunicScript`.
2. Create `NewScriptTransliterator @Inject constructor()`. Override `scriptName` and `transliterate(text)`. Put large glyph tables in a `NewScriptAlphabet` object.
3. Add the constructor parameter and the `when` branch to `TransliterationFactory`. Also update the direct constructor calls in `data/seed/QuoteSeedData.kt` and `ui/screens/onboarding/OnboardingScreen.kt`.
4. Run `rg -i cirth app/src/main` and add the new script where necessary: display names, stored text, type metrics, translation engines, use cases and screens. The References feature uses its own `ScriptTab` enum and string keys (`ReferencesViewModel`, `RuneDetailScreen`, `RuneReferenceSeedData`), so the compiler does not find a missing branch there.
5. A stored rendering needs a new `QuoteEntity` column. Use the `room-migration` skill.
6. Make sure that a bundled font has the glyphs.
7. Write the unit tests.

## Test pattern

Transliterators are pure functions, so tests need no mocks:

```kotlin
class NewScriptTransliteratorTest {
    private val transliterator = NewScriptTransliterator()

    @Test
    fun `transliterate a to RUNE_NAME`() {
        assertThat(transliterator.transliterate("a")).isEqualTo("\u16A8")
    }
}
```

Also test sequences before single letters, mixed case, punctuation, spaces and an empty string.
