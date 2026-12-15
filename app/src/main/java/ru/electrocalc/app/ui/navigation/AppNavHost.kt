package ru.electrocalc.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import ru.electrocalc.app.feature.accounting.ui.AccountingScreen
import ru.electrocalc.app.feature.objects.ui.ObjectDetailScreen
import ru.electrocalc.app.feature.objects.ui.ObjectsScreen
import ru.electrocalc.app.feature.settings.ui.SettingsScreen

@Composable
fun AppNavHost(onRequestImport: () -> Unit) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = ObjectsGraph) {
        composable<ObjectsGraph> {
            ObjectsScreen(
                onOpen = { id -> nav.navigate(ObjectDetail(id)) },
                onImport = onRequestImport,
                onOpenAccounting = { nav.navigate(AccountingGraph) },
                onOpenSettings = { nav.navigate(SettingsGraph) },
            )
        }
        composable<ObjectDetail> { backStack ->
            val args = backStack.toRoute<ObjectDetail>()
            ObjectDetailScreen(
                id = args.id,
                onBack = { nav.popBackStack() },
                onGoAccounting = { nav.navigate(AccountingGraph) },
            )
        }
        composable<AccountingGraph> {
            AccountingScreen(onBack = { nav.popBackStack() })
        }
        composable<SettingsGraph> {
            SettingsScreen(onBack = { nav.popBackStack() })
        }
    }
}