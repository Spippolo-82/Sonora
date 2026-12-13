package io.sonora.ui.navigation

import androidx.compose.runtime.Immutable
import io.sonora.core.spi.AppNavigator
import io.sonora.core.spi.AppRoute
import io.ymusic.ui.AppSection
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The root of every back stack: a top-level section of the app. */
@Immutable
data class SectionRoute(val section: AppSection) : AppRoute

/**
 * Every section keeps its own stack of pushed routes, so switching sections laterally leaves
 * each one where the user left it. A stack never holds its [SectionRoute].
 */
@Immutable
data class NavigationState(
    val section: AppSection,
    val stacks: Map<AppSection, List<AppRoute>> = emptyMap(),
) {
    fun stack(of: AppSection = section): List<AppRoute> = stacks[of].orEmpty()

    val top: AppRoute? get() = stack().lastOrNull()

    val backStack: List<AppRoute> get() = listOf(SectionRoute(section)) + stack()

    internal fun withStack(of: AppSection, routes: List<AppRoute>): NavigationState =
        copy(stacks = if (routes.isEmpty()) stacks - of else stacks + (of to routes))
}

/** [AppNavigator] over per-section stacks; every operation replaces the whole [state] at once. */
class SonoraNavigator(start: AppSection) : AppNavigator {
    private val lock = SynchronizedObject()
    private val mutableState = MutableStateFlow(NavigationState(start))
    private val mutableBackStack = MutableStateFlow(mutableState.value.backStack)

    val state: StateFlow<NavigationState> = mutableState.asStateFlow()

    override val backStack: StateFlow<List<AppRoute>> = mutableBackStack.asStateFlow()

    val section: AppSection get() = state.value.section

    fun stack(of: AppSection = section): List<AppRoute> = state.value.stack(of)

    fun top(of: AppSection = section): AppRoute? = stack(of).lastOrNull()

    fun switchSection(section: AppSection) = mutate { it.copy(section = section) }

    fun navigateTo(route: AppRoute, of: AppSection = section) = mutate { it.withStack(of, it.stack(of) + route) }

    /** Returns the route popped off [of]'s stack, null when it was empty. */
    fun pop(of: AppSection = section): AppRoute? {
        var popped: AppRoute? = null
        mutate { state ->
            val routes = state.stack(of)
            popped = routes.lastOrNull()
            state.withStack(of, routes.dropLast(1))
        }
        return popped
    }

    fun popToRoot(of: AppSection = section) = mutate { it.withStack(of, emptyList()) }

    /** Pushes [route] when [of]'s stack is empty. */
    fun replaceTop(route: AppRoute, of: AppSection = section) = mutate { it.withStack(of, it.stack(of).dropLast(1) + route) }

    /** Takes the topmost route of [of]'s stack matching [predicate] out of it. */
    fun remove(of: AppSection = section, predicate: (AppRoute) -> Boolean): AppRoute? {
        var removed: AppRoute? = null
        mutate { state ->
            val routes = state.stack(of)
            val at = routes.indexOfLast(predicate)
            removed = routes.getOrNull(at)
            if (at < 0) state else state.withStack(of, routes.filterIndexed { i, _ -> i != at })
        }
        return removed
    }

    /**
     * Single-top: raises the route matching [predicate] to the top of [of]'s stack with the state
     * it holds, or pushes [create]'s when there is none. Returns the route now on top.
     */
    fun bringToFront(of: AppSection = section, predicate: (AppRoute) -> Boolean, create: () -> AppRoute): AppRoute {
        lateinit var front: AppRoute
        mutate { state ->
            val routes = state.stack(of)
            val at = routes.indexOfLast(predicate)
            front = routes.getOrNull(at) ?: create()
            state.withStack(of, routes.filterIndexed { i, _ -> i != at } + front)
        }
        return front
    }

    override fun navigate(route: AppRoute) = when (route) {
        is SectionRoute -> switchSection(route.section)
        else -> navigateTo(route)
    }

    override fun back(): Boolean = pop() != null

    override fun popTo(predicate: (AppRoute) -> Boolean): Boolean {
        var found = false
        mutate { state ->
            val routes = state.backStack
            val at = routes.indexOfLast(predicate)
            found = at >= 0
            if (found) state.withStack(state.section, routes.subList(1, at + 1).toList()) else state
        }
        return found
    }

    override fun resetTo(root: AppRoute) = when (root) {
        is SectionRoute -> mutate { it.copy(section = root.section).withStack(root.section, emptyList()) }
        else -> mutate { it.withStack(it.section, listOf(root)) }
    }

    private inline fun mutate(transform: (NavigationState) -> NavigationState) = synchronized(lock) {
        val next = transform(mutableState.value)
        if (next != mutableState.value) {
            mutableState.value = next
            mutableBackStack.value = next.backStack
        }
    }
}
