# Animation Patterns

These patterns come from the Runatal code. Each one has a reduced-motion path.
The named files are the source of truth; read them before you copy a pattern.

All examples start with these lines:

```kotlin
val reducedMotion = LocalReduceMotion.current
val motion = RunicExpressiveTheme.motion
```

## 1. Color Transition

From `SegmentedControl.kt`: change the content color with the selection.

```kotlin
val contentColor by animateColorAsState(
    targetValue = if (isSelected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    },
    animationSpec = tween(
        durationMillis = motion.duration(reducedMotion, motion.shortDurationMillis)
    ),
    label = "segmentContent"
)
```

Reduced motion: `motion.duration()` returns 0, so the color changes immediately.

## 2. Enter and Exit

From `QuoteScreen.kt`: fade and slide with `AnimatedVisibility`.

```kotlin
AnimatedVisibility(
    visible = visible,
    enter = if (reducedMotion) {
        EnterTransition.None
    } else {
        fadeIn(
            animationSpec = tween(
                durationMillis = motion.shortDurationMillis,
                easing = motion.standardEasing
            )
        ) + slideInVertically(
            animationSpec = tween(
                durationMillis = motion.shortDurationMillis,
                easing = motion.emphasizedEasing
            ),
            initialOffsetY = { -it / 2 }
        )
    }
) {
    // Content
}
```

Reduced motion: use `EnterTransition.None`, and `ExitTransition.None` for `exit`.

## 3. Line Reveal (Staggered)

From `HeroRunicText` and `HeroRunicLine` in `QuoteScreen.kt`: show the runic text one line at a time.

```kotlin
val lines = remember(text) { splitRunicDisplayLines(text) }

if (reducedMotion) {
    RunicText(text = text, role = RunicTextRole.QuoteHero, /* ... */)
    return
}

var revealedLineCount by remember(revealKey, text) { mutableIntStateOf(0) }
LaunchedEffect(revealKey, text) {
    revealedLineCount = 0
    lines.indices.forEach { index ->
        delay((motion.revealStepMillis * index).toLong())
        revealedLineCount = index + 1
    }
}

lines.forEachIndexed { index, line ->
    HeroRunicLine(text = line, visible = index < revealedLineCount, /* ... */)
}
```

`HeroRunicLine` animates alpha and vertical offset with `animateFloatAsState`, and applies them in `graphicsLayer`.
Thus the text does not recompose on each frame.

For a list with many items, limit the total delay as `RunicBottomSheet.kt` does:
`delayMillis = (order * 35).coerceAtMost(motion.maxRevealDelayMillis)`.

## 4. Shimmer Skeleton

From `LoadingSkeleton.kt`. Call `rememberShimmerBrush()` once and give the brush to all sibling skeletons, so that they move together. Do not write a new shimmer.

```kotlin
val brush = rememberShimmerBrush()
SkeletonRect(brush = brush)
SkeletonTextBlock(brush = brush)
```

Reduced motion: the function returns a flat color.
