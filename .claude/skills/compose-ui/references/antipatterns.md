# Compose Antipatterns

8 common mistakes with before/after fixes specific to the Runatal codebase.

## 1. New List Instance on Each Recomposition

```kotlin
// BAD: a new list instance on each recomposition defeats strong skipping
QuoteList(items = quotes.map { it.text })

// GOOD: keep one instance while the input is the same
val items = remember(quotes) { quotes.map { it.text } }
QuoteList(items = items)
```

The compiler compares unstable parameters by instance, so a plain `List` parameter is correct here.
The project does not have `kotlinx.collections.immutable`. Ask before you add it.

## 2. Missing `remember` Keys

```kotlin
// BAD: stale when text changes
val lines = remember { splitRunicDisplayLines(text) }

// GOOD (from QuoteScreen.kt)
val lines = remember(text) { splitRunicDisplayLines(text) }
```

## 3. Side Effect in Composition

```kotlin
// BAD: Direct call during composition
@Composable
fun QuoteCard(viewModel: QuoteViewModel) {
    viewModel.trackView()  // Called on every recomposition!
    Text(text = "...")
}

// GOOD: Wrap in LaunchedEffect with proper key
@Composable
fun QuoteCard(quoteId: Long, onTrackView: (Long) -> Unit) {
    LaunchedEffect(quoteId) {
        onTrackView(quoteId)
    }
    Text(text = "...")
}
```

## 4. Backwards Write

```kotlin
// BAD: Writing state during composition triggers recomposition loop
@Composable
fun BadCounter(count: MutableState<Int>) {
    count.value = count.value + 1  // Backwards write!
    Text("Count: ${count.value}")
}

// GOOD: Use LaunchedEffect or event callback
@Composable
fun GoodCounter(onIncrement: () -> Unit) {
    LaunchedEffect(Unit) { onIncrement() }
}
```

## 5. Hardcoded Animation Duration

```kotlin
// BAD: Ignores theme tokens and reduced motion
animateColorAsState(
    targetValue = color,
    animationSpec = tween(durationMillis = 300)
)

// GOOD: Use motion tokens with reduced motion support
val reducedMotion = LocalReduceMotion.current
val motion = RunicExpressiveTheme.motion
animateColorAsState(
    targetValue = color,
    animationSpec = tween(
        durationMillis = motion.duration(reducedMotion, motion.shortDurationMillis)
    )
)
```

## 6. Missing contentDescription on Actionable Icon

```kotlin
// BAD: No accessibility info
IconButton(onClick = onShare) {
    Icon(imageVector = Icons.Default.Share, contentDescription = null)
}

// GOOD: Descriptive contentDescription
IconButton(onClick = onShare) {
    Icon(
        imageVector = Icons.Default.Share,
        contentDescription = "Share quote"
    )
}

// Use null when the icon is decorative, or when the button has the label,
// as RunicActionButton(accessibilityLabel = "Share quote") does
```

## 7. Business State in `remember`

```kotlin
// BAD: Business logic state managed in composition
@Composable
fun QuoteScreen() {
    var quotes by remember { mutableStateOf(emptyList<Quote>()) }
    var isLoading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        quotes = repository.getQuotes()
        isLoading = false
    }
}

// GOOD: ViewModel owns business state (from QuoteScreen.kt)
@Composable
fun QuoteScreen(viewModel: QuoteViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Only use remember for local UI state like dialog visibility
}
```

`remember { mutableStateOf() }` is fine for transient UI state only (dialog visibility, scroll position).

## 8. Eager State Read in Composition

```kotlin
// BAD: Reads state eagerly -- recomposes entire scope on every change
Box(modifier = Modifier.offset(x = offsetState.value.dp, y = 0.dp))

// GOOD: Lambda modifier defers read to layout phase
Box(modifier = Modifier.offset { IntOffset(offsetState.value, 0) })
```

This matters for frequently-changing values (scroll offsets, drag position, animation progress).
