package io.sonora.core.spi

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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

class BackStackNavigator(root: AppRoute) : AppNavigator {
    private val stack = MutableStateFlow(listOf(root))

    override val backStack: StateFlow<List<AppRoute>> = stack.asStateFlow()

    override fun navigate(route: AppRoute) = stack.update { it + route }

    override fun back(): Boolean {
        var popped = false
        stack.update { routes ->
            popped = routes.size > 1
            if (popped) routes.dropLast(1) else routes
        }
        return popped
    }

    override fun popTo(predicate: (AppRoute) -> Boolean): Boolean {
        var found = false
        stack.update { routes ->
            val at = routes.indexOfLast(predicate)
            found = at >= 0
            if (found) routes.subList(0, at + 1).toList() else routes
        }
        return found
    }

    override fun resetTo(root: AppRoute) {
        stack.value = listOf(root)
    }
}
