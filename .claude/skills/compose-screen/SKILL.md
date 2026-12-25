---
name: compose-screen
description: "Scaffold a Compose screen in the Runatal app: Navigation 3 route, UI state, Hilt ViewModel, NavGraph entry and ViewModel test. Use to add a screen, a ViewModel or a navigation route, or to pass an argument to a screen."
---

# Compose Screen Scaffold

For the UI code in the screen, use the `compose-ui` skill.

## Steps

1. Define the route in `ui/navigation/Routes.kt`.
2. Create the package `ui/screens/<name>/` with the UI state, the ViewModel and the screen.
3. Register the entry and the rank in `ui/navigation/NavGraph.kt`.
4. Write the ViewModel test in `app/src/test/.../ui/screens/<name>/`.
5. Run `detekt`, the new test, and the Konsist tests in `app/src/test/.../architecture/`.

Source paths are relative to `app/src/main/java/com/po4yka/runatal/`.

## 1. Route

Each route implements `NavKey`. Without it, the route cannot go on the back stack.

```kotlin
/** Brief description of the screen. */
@Serializable
data object FeatureRoute : NavKey

/**
 * Detail screen.
 *
 * @property id Item ID to display.
 */
@Serializable
data class FeatureDetailRoute(val id: Long) : NavKey
```

## 2. UI state

```kotlin
/** State of the feature screen. */
data class FeatureUiState(
    val items: List<Item> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)
```

Use a `data class` when states can overlap, for example loading with partial data. Use a `sealed interface` when they are exclusive.

## 3. ViewModel

```kotlin
/** Loads the items of the feature screen. */
@HiltViewModel
class FeatureViewModel @Inject constructor(
    private val repository: SomeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeatureUiState())

    /** Current screen state. */
    val uiState: StateFlow<FeatureUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.getDataFlow().collect { data ->
                    _uiState.update { it.copy(items = data, isLoading = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                showError(e)
            } catch (e: IllegalStateException) {
                showError(e)
            }
        }
    }

    private fun showError(e: Exception) {
        Log.e(TAG, "Failed to load items", e)
        _uiState.update { it.copy(isLoading = false, errorMessage = e.message) }
    }

    private companion object {
        const val TAG = "FeatureViewModel"
    }
}
```

- Catch specific exceptions. `CancellationException` is an `IllegalStateException`, so catch it first and rethrow it.
- Change the state with `_uiState.update { }`, which is atomic.
- The Konsist tests reject public mutable streams, lambda parameters in public functions, and imports of Compose, `ui.*` or Android UI classes.

### ViewModel with an argument

Use assisted injection, as `RuneDetailViewModel` does:

```kotlin
/** Loads one item. */
@HiltViewModel(assistedFactory = FeatureDetailViewModel.Factory::class)
class FeatureDetailViewModel @AssistedInject constructor(
    @Assisted private val featureId: Long,
    private val repository: SomeRepository
) : ViewModel() {

    /** Creates the ViewModel for one item. */
    @AssistedFactory
    interface Factory {
        /** Creates the ViewModel for [featureId]. */
        fun create(featureId: Long): FeatureDetailViewModel
    }
}
```

## 4. Screen

```kotlin
@Composable
fun FeatureScreen(
    onNavigateToDetail: (Long) -> Unit = {},
    viewModel: FeatureViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Compose UI
}

@Composable
fun FeatureDetailScreen(
    featureId: Long,
    onNavigateBack: () -> Unit = {},
    viewModel: FeatureDetailViewModel = hiltViewModel<FeatureDetailViewModel, FeatureDetailViewModel.Factory>(
        creationCallback = { factory -> factory.create(featureId) }
    )
) {
    // Compose UI
}
```

`hiltViewModel` comes from `androidx.hilt.lifecycle.viewmodel.compose`. Give the screen navigation callbacks, not the back stack.

## 5. NavGraph

Put the entry in `TopLevelEntries` or `DetailEntries`:

```kotlin
entry<FeatureRoute> {
    FeatureScreen(onNavigateToDetail = { id -> backStack.add(FeatureDetailRoute(id)) })
}

entry<FeatureDetailRoute> { route ->
    FeatureDetailScreen(
        featureId = route.id,
        onNavigateBack = { backStack.removeLastOrNull() }
    )
}
```

- Add the route name to `routeRankMap`.
- `routeRank()` and `routeKind()` match by substring, and the first match in map order wins. Select a name that does not contain the name of another route. For example, `AddEditQuoteRoute` contains `QuoteRoute` and gets its rank.
- For a top-level route, also update `showBottomBar`, the `destinations` list in `TopLevelBottomBar`, and `routeKind()`.

## 6. ViewModel test

```kotlin
@OptIn(ExperimentalCoroutinesApi::class)
class FeatureViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val repository = mockk<SomeRepository>()

    @Before
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `loads items from repository`() = runTest {
        val item = Item(id = 1L)
        every { repository.getDataFlow() } returns flowOf(listOf(item))

        val viewModel = FeatureViewModel(repository)
        assertThat(viewModel.uiState.value.isLoading).isTrue()
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.items).containsExactly(item)
        assertThat(viewModel.uiState.value.isLoading).isFalse()
    }
}
```

Also test the error path and each user action. Use Turbine when the order of the states is important.
