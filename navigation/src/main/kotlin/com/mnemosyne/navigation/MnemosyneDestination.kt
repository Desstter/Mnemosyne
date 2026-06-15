package com.mnemosyne.navigation

/**
 * Single source of truth for navigation routes. Feature modules expose plain
 * composables with callbacks; only the app module binds them to these routes.
 */
sealed interface MnemosyneDestination {
    val route: String

    sealed interface TopLevel : MnemosyneDestination

    data object Timeline : TopLevel {
        override val route = "timeline"
    }

    data object Dashboard : TopLevel {
        override val route = "dashboard"
    }

    data object Capture : TopLevel {
        override val route = "capture"
    }

    data object Graph : TopLevel {
        override val route = "graph"
    }

    data object Insights : TopLevel {
        override val route = "insights"
    }

    data object Chat : TopLevel {
        override val route = "chat"
    }

    data object EntryDetail : MnemosyneDestination {
        const val ARG_ENTRY_ID = "entryId"
        override val route = "entry/{$ARG_ENTRY_ID}"
        fun routeFor(entryId: String) = "entry/$entryId"
    }

    data object Search : MnemosyneDestination {
        override val route = "search"
    }

    data object Settings : MnemosyneDestination {
        override val route = "settings"
    }

    data object Lock : MnemosyneDestination {
        override val route = "lock"
    }

    companion object {
        val topLevel: List<TopLevel> = listOf(Timeline, Dashboard, Capture, Graph, Insights, Chat)
    }
}
