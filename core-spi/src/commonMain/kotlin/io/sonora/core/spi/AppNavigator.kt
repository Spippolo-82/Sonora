package io.sonora.core.spi

import kotlinx.coroutines.flow.StateFlow

/** A destination; implementations must be immutable so a back stack is a value. */
interface AppRoute

interface AppNavigator {
    /** Never empty; the last route is the one on screen. */
    val backStack: StateFlow<List<AppRoute>>

    fun navigate(route: AppRoute)

    /** Pops the top route; false, changing nothing, when only the root is left. */
    fun back(): Boolean

    /** Pops back to the topmost route matching [predicate]; false, changing nothing, when none does. */
    fun popTo(predicate: (AppRoute) -> Boolean): Boolean

    fun resetTo(root: AppRoute)
}
