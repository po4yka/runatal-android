# Theme Token Reference

Source of truth: `ui/theme/ExpressiveTokens.kt`, `ui/theme/Type.kt`, `ui/theme/Theme.kt`

## Access Patterns

```kotlin
// Shapes, elevations, motion
val shapes = RunicExpressiveTheme.shapes
val elevations = RunicExpressiveTheme.elevations
val motion = RunicExpressiveTheme.motion

// Type roles (runic-specific typography)
val typeRoles = RunicTypeRoles.current

// Composition locals
val reducedMotion = LocalReduceMotion.current
val runicFontScale = LocalRunicFontScale.current
val expressiveType = LocalRunicExpressiveType.current

// Colors -- always via MaterialTheme
MaterialTheme.colorScheme.primary
MaterialTheme.colorScheme.surfaceContainerHigh
// NEVER use raw Color(0xFF...) literals
```

The tables below give the purpose of each token. Read the current shape and elevation values in `ui/theme/ExpressiveTokens.kt`.

## Shape Tokens (`RunicExpressiveTheme.shapes`)

| Token | Use |
|-------|-----|
| `heroCard` | Featured cards |
| `contentCard` | Standard content cards |
| `collectionCard` | Grid and collection items |
| `panel` | Side and bottom panels |
| `bottomSheet` | Bottom sheets (top corners only) |
| `segmentedControl` | Outer segmented control |
| `segment` | Individual segments, action buttons |
| `dialog` | Dialogs |
| `skeleton` | Loading placeholders |
| `pill` | Badges and pills (fully rounded) |

## Elevation Tokens (`RunicExpressiveTheme.elevations`)

| Token | Use |
|-------|-----|
| `flat` | Flat surfaces, backgrounds |
| `card` | Standard cards |
| `raisedCard` | Emphasized cards |
| `pressedCard` | Pressed or active card |
| `overlay` | Dialogs, bottom sheets |

## Layout Tokens

| Group | Content |
|-------|---------|
| `RunicExpressiveTheme.spacing` | Gaps and padding, from `micro` to `spacious` |
| `RunicExpressiveTheme.strokes` | Border widths |
| `RunicExpressiveTheme.controls` | Control sizes, for example `minimumTouchTarget` |
| `RunicExpressiveTheme.icons` | Icon sizes |
| `RunicExpressiveTheme.topBars` | Top bar sizes |

## Motion Tokens (`RunicExpressiveTheme.motion`)

| Token | Value | Use |
|-------|-------|-----|
| `shortDurationMillis` | `220` | Quick transitions (color, toggle) |
| `mediumDurationMillis` | `420` | Enter/exit, fades, slides |
| `longDurationMillis` | `620` | Long sequences, shimmer base |
| `revealStepMillis` | `42` | Stagger delay for each line |
| `maxRevealDelayMillis` | `1600` | Cap on total reveal delay |
| `emphasizedEasing` | `FastOutSlowInEasing` | Enter animations, emphasis |
| `standardEasing` | `LinearOutSlowInEasing` | Standard transitions |

### Helper Methods

```kotlin
// Returns 0 when reducedMotion is true, otherwise returns base
motion.duration(reducedMotion, motion.shortDurationMillis)
motion.delay(reducedMotion, motion.revealStepMillis)
```

## Type Roles (`RunicTypeRoles.current`)

| Role | Base Style | Use |
|------|-----------|-----|
| `runicHero` | `displayMedium` (Bold) | Hero card runic text |
| `runicCard` | `headlineSmall` (SemiBold) | Card runic text |
| `runicCollection` | `titleLarge` (SemiBold) | Collection/grid runic text |

For other text, use `RunicTypeRoles.supporting(SupportingTextRole.X)`. For runic text, give `RunicText` a `role = RunicTextRole.X`.
The theme pack does not change the typography.

## Default Runic Metrics (`RunicTextRole.Default`)

Other roles have their own metrics; see `runicMetricsForRole()` in `Type.kt`. Select a role instead of a manual size.

| Script | Base Size | Letter Spacing | Line Height |
|--------|-----------|---------------|-------------|
| `ELDER_FUTHARK` | 33.sp | 0.35.sp | 44.sp |
| `YOUNGER_FUTHARK` | 31.sp | 0.15.sp | 42.sp |
| `CIRTH` | 35.sp | 0.25.sp | 46.sp |

`RunicText` multiplies the font size and the line height by `LocalRunicFontScale.current`. It does not scale the letter spacing.

## CompositionLocals

| Local | Type | Default | Source |
|-------|------|---------|--------|
| `LocalReduceMotion` | `Boolean` | `false` | `Theme.kt` |
| `LocalRunicFontScale` | `Float` | `1.0f` | `Theme.kt` |
| `LocalRunicExpressiveType` | `RunicExpressiveTypography` | stone pack | `Type.kt` |
| `LocalRunicShapeTokens` | `RunicShapeTokens` | defaults | `ExpressiveTokens.kt` |
| `LocalRunicElevationTokens` | `RunicElevationTokens` | defaults | `ExpressiveTokens.kt` |
| `LocalRunicMotionTokens` | `RunicMotionTokens` | defaults | `ExpressiveTokens.kt` |
