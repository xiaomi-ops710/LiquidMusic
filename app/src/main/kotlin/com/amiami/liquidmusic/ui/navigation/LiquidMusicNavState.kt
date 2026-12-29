package com.amiami.liquidmusic.ui.navigation

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.Saver

/**
 * Immutable navigation state preserving independent per-tab back stacks and a separate search stack.
 * Mirrors the LiquidDroid Showcase `GalleryRoutes` model while supporting all 21 LiquidMusic routes.
 */
@Immutable
data class LiquidMusicNavState(
    val activeTab: TopTab = TopTab.HOME,
    val tabStacks: Map<TopTab, List<LiquidMusicRoute>> = defaultTabStacks(),
    val searchStack: List<LiquidMusicRoute> = emptyList(),
) {
    val isSearching: Boolean
        get() = searchStack.isNotEmpty()

    val activeTabStack: List<LiquidMusicRoute>
        get() = tabStacks[activeTab].takeUnless { it.isNullOrEmpty() } ?: listOf(activeTab.rootRoute())

    val currentStack: List<LiquidMusicRoute>
        get() = if (isSearching) searchStack else activeTabStack

    val currentRoute: LiquidMusicRoute
        get() = currentStack.last()

    val canPop: Boolean
        get() = currentStack.size > 1 || isSearching || activeTab != TopTab.HOME

    fun selectTab(tab: TopTab): LiquidMusicNavState {
        if (!isSearching && activeTab == tab) {
            val root = listOf(tab.rootRoute())
            return if (activeTabStack == root) {
                this
            } else {
                copy(tabStacks = tabStacks + (tab to root))
            }
        }
        return copy(
            activeTab = tab,
            searchStack = emptyList(),
        )
    }

    fun openSearch(): LiquidMusicNavState =
        if (searchStack.isEmpty()) copy(searchStack = listOf(LiquidMusicRoute.Search)) else this

    fun closeSearch(): LiquidMusicNavState =
        if (searchStack.isEmpty()) this else copy(searchStack = emptyList())

    fun navigate(
        route: LiquidMusicRoute,
        fromSidebar: Boolean = false,
    ): LiquidMusicNavState {
        if (route == LiquidMusicRoute.Search) return openSearch()
        if (route.isRootTab) {
            return if (fromSidebar) {
                val root = listOf(route.ownerTab.rootRoute())
                copy(
                    activeTab = route.ownerTab,
                    tabStacks = tabStacks + (route.ownerTab to root),
                    searchStack = emptyList(),
                )
            } else {
                selectTab(route.ownerTab)
            }
        }
        if (isSearching && !fromSidebar) {
            if (searchStack.lastOrNull() == route) return this
            return copy(searchStack = searchStack + route)
        }
        if (fromSidebar) {
            val branch = listOf(route.ownerTab.rootRoute(), route)
            return copy(
                activeTab = route.ownerTab,
                tabStacks = tabStacks + (route.ownerTab to branch),
                searchStack = emptyList(),
            )
        }
        val stack = activeTabStack
        if (stack.lastOrNull() == route) return this
        return copy(tabStacks = tabStacks + (activeTab to (stack + route)))
    }

    fun popBack(): LiquidMusicNavState = when {
        currentStack.size > 1 -> popToPrefix(currentStack.dropLast(1))
        isSearching -> copy(searchStack = emptyList())
        activeTab != TopTab.HOME -> copy(activeTab = TopTab.HOME)
        else -> this
    }

    fun popToPrefix(prefix: List<LiquidMusicRoute>): LiquidMusicNavState {
        if (prefix.isEmpty() || prefix.size >= currentStack.size) return this
        if (currentStack.take(prefix.size) != prefix) return this
        return if (isSearching) {
            copy(searchStack = prefix)
        } else {
            copy(tabStacks = tabStacks + (activeTab to prefix))
        }
    }

    companion object {
        fun defaultTabStacks(): Map<TopTab, List<LiquidMusicRoute>> =
            TopTab.entries.associateWith { listOf(it.rootRoute()) }
    }
}

/**
 * Length-prefixed Saveable state encoder so arbitrary route parameters (colons, pipes, commas,
 * Japanese text) round-trip cleanly across configuration changes and process recreation.
 */
val LiquidMusicNavStateSaver: Saver<LiquidMusicNavState, List<String>> = Saver(
    save = { state ->
        buildList {
            add(state.activeTab.name)
            for (tab in TopTab.entries) {
                val stack = state.tabStacks[tab].takeUnless { it.isNullOrEmpty() } ?: listOf(tab.rootRoute())
                add(stack.size.toString())
                stack.forEach { add(it.routeKey) }
            }
            add(state.searchStack.size.toString())
            state.searchStack.forEach { add(it.routeKey) }
        }
    },
    restore = { saved ->
        runCatching {
            var cursor = 0
            val activeTab = TopTab.entries.firstOrNull { it.name == saved.getOrNull(cursor) } ?: TopTab.HOME
            cursor++
            val stacks = mutableMapOf<TopTab, List<LiquidMusicRoute>>()
            for (tab in TopTab.entries) {
                val count = saved.getOrNull(cursor)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                cursor++
                val entries = if (count > 0 && cursor + count <= saved.size) {
                    saved.subList(cursor, cursor + count).map { LiquidMusicRoute.fromRouteKey(it) }
                } else {
                    listOf(tab.rootRoute())
                }
                cursor += count.coerceAtMost((saved.size - cursor).coerceAtLeast(0))
                stacks[tab] = if (entries.isEmpty()) listOf(tab.rootRoute()) else entries
            }
            val searchCount = saved.getOrNull(cursor)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            cursor++
            val searchEntries = if (searchCount > 0 && cursor + searchCount <= saved.size) {
                saved.subList(cursor, cursor + searchCount).map { LiquidMusicRoute.fromRouteKey(it) }
            } else {
                emptyList()
            }
            LiquidMusicNavState(
                activeTab = activeTab,
                tabStacks = stacks,
                searchStack = searchEntries,
            )
        }.getOrDefault(LiquidMusicNavState())
    },
)
