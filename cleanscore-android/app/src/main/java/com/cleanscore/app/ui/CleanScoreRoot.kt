package com.cleanscore.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cleanscore.app.AppContainer
import com.cleanscore.app.billing.ProFeature
import com.cleanscore.app.ui.game.GameScreen
import com.cleanscore.app.ui.home.HomeScreen
import com.cleanscore.app.ui.pro.ProUpgradeSheet
import com.cleanscore.app.ui.settings.SettingsScreen
import com.cleanscore.app.ui.theme.LocalHapticsEnabled
import com.cleanscore.app.ui.theme.LocalSoundManager
import com.cleanscore.app.ui.victory.VictorySummaryScreen

/** Gate for Pro features. Never blocks a game: it only opens a dismissible upgrade sheet. */
class ProGate(val isPro: Boolean, private val onRequest: (ProFeature) -> Unit) {
    /** Runs [action] when Pro, otherwise shows the upgrade sheet for [feature]. */
    fun require(feature: ProFeature, action: () -> Unit) {
        if (isPro) action() else onRequest(feature)
    }

    fun showUpgrade(feature: ProFeature) = onRequest(feature)
}

val LocalProGate = staticCompositionLocalOf { ProGate(false) {} }
val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }
val LocalWindowWidth = staticCompositionLocalOf { WindowWidthSizeClass.Compact }
val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }

object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val GAME = "game/{gameId}"
    const val VICTORY = "victory/{gameId}"
    fun game(id: Long) = "game/$id"
    fun victory(id: Long) = "victory/$id"
}

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun CleanScoreRoot(container: AppContainer, windowSizeClass: WindowSizeClass) {
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val isPro by container.proManager.isPro.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var upgradeFeature by rememberSaveable { mutableStateOf<ProFeature?>(null) }
    val gate = remember(isPro) { ProGate(isPro) { upgradeFeature = it } }

    LaunchedEffect(Unit) {
        container.proManager.messages.collect { snackbar.showSnackbar(it) }
    }
    // Close the upgrade sheet automatically once Pro unlocks.
    LaunchedEffect(isPro) { if (isPro) upgradeFeature = null }

    CompositionLocalProvider(
        LocalAppContainer provides container,
        LocalProGate provides gate,
        LocalSoundManager provides container.sounds,
        LocalHapticsEnabled provides settings.hapticsEnabled,
        LocalWindowWidth provides windowSizeClass.widthSizeClass,
        LocalSnackbar provides snackbar,
    ) {
        Box(Modifier.fillMaxSize()) {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = Routes.HOME) {
                composable(Routes.HOME) {
                    HomeScreen(
                        onOpenGame = { nav.navigate(Routes.game(it)) },
                        onOpenVictory = { nav.navigate(Routes.victory(it)) },
                        onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(onBack = { nav.popBackStack() })
                }
                composable(Routes.GAME, arguments = listOf(navArgument("gameId") { type = NavType.LongType })) { entry ->
                    val id = entry.arguments?.getLong("gameId") ?: return@composable
                    GameScreen(
                        gameId = id,
                        onExit = { nav.popBackStack(Routes.HOME, inclusive = false) },
                        onFinished = {
                            nav.navigate(Routes.victory(id)) { popUpTo(Routes.HOME) }
                        },
                    )
                }
                composable(Routes.VICTORY, arguments = listOf(navArgument("gameId") { type = NavType.LongType })) { entry ->
                    val id = entry.arguments?.getLong("gameId") ?: return@composable
                    VictorySummaryScreen(
                        gameId = id,
                        onHome = { nav.popBackStack(Routes.HOME, inclusive = false) },
                        onOpenGame = { newId -> nav.navigate(Routes.game(newId)) { popUpTo(Routes.HOME) } },
                    )
                }
            }

            SnackbarHost(
                snackbar,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 72.dp),
            )

            upgradeFeature?.let { feature ->
                val activity = LocalContext.current.findActivity()
                val price by container.proManager.price.collectAsStateWithLifecycle()
                val busy by container.proManager.busy.collectAsStateWithLifecycle()
                ProUpgradeSheet(
                    highlighted = feature,
                    price = price,
                    busy = busy,
                    onBuy = { activity?.let { container.proManager.launchPurchase(it) } },
                    onRestore = { container.proManager.restorePurchases() },
                    onDismiss = { upgradeFeature = null },
                )
            }
        }
    }
}
