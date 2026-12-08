package dev.kiritoxd.miaopu.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavController
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

@Composable
fun MiaopuApp(viewModel: MiaopuViewModel) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, context, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var toast: Toast? = null
            try {
                viewModel.refreshMessages.collect { message ->
                    toast?.cancel()
                    toast = Toast.makeText(context, message, Toast.LENGTH_SHORT).also { it.show() }
                }
            } finally {
                toast?.cancel()
            }
        }
    }
    val navController = rememberNavController<AppScreen>(AppScreen.Schedule)
    val navigator = remember(navController) { MiaopuNavigator(navController) }
    DisposableEffect(viewModel, navigator) {
        viewModel.attachNavigator(navigator)
        onDispose { viewModel.detachNavigator(navigator) }
    }
    val themeController = remember { ThemeController(ColorSchemeMode.System) }
    MiuixTheme(controller = themeController) {
        Box(Modifier.fillMaxSize()) {
            val cornerRadius = rememberNavSystemCornerRadius()
            val backdropColor = MiuixTheme.colorScheme.surface
            val navEffects = remember(cornerRadius, backdropColor) {
                NavDisplayEffects(
                    enableCornerClip = true,
                    cornerClipRadius = cornerRadius,
                    backdropColor = backdropColor,
                )
            }
            NavDisplay(
                navController = navController,
                modifier = Modifier.fillMaxSize(),
                onBack = viewModel::goBack,
                transition = NavTransitions.MiuixDefault,
                effects = navEffects,
            ) {
                entry<AppScreen.Schedule>(contentKey = { it.navigationContentKey }) { ScheduleScreen(viewModel) }
                entry<AppScreen.Subscriptions>(contentKey = { it.navigationContentKey }) { SubscriptionScreen(viewModel) }
                entry<AppScreen.Ratings>(contentKey = { it.navigationContentKey }) { screen ->
                    val match = remember(screen.match) { screen.match.toModel() }
                    RatingsScreen(viewModel, match)
                }
                entry<AppScreen.Stage>(contentKey = { it.navigationContentKey }) { screen ->
                    val match = remember(screen.match) { screen.match.toModel() }
                    val stage = remember(screen.stage) { screen.stage.toModel() }
                    MatchStageScreen(
                        viewModel = viewModel,
                        match = match,
                        stage = stage,
                        stageNumber = screen.stageNumber,
                        showStageNumber = screen.returnToStagePicker,
                    )
                }
                entry<AppScreen.Comments>(contentKey = { it.navigationContentKey }) { screen ->
                    val target = remember(screen.target) { screen.target.toModel() }
                    CommentsScreen(viewModel, target)
                }
                entry<AppScreen.Web>(contentKey = { it.navigationContentKey }) { screen ->
                    HupuWebScreen(
                        title = screen.title,
                        url = screen.url,
                        login = screen.login,
                        onBack = viewModel::goBack,
                        onLoginDetected = viewModel::finishLogin,
                    )
                }
            }

            AnimatedVisibility(
                visible = viewModel.message != null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(16.dp),
            ) {
                Card(
                    onClick = viewModel::dismissMessage,
                    showIndication = true,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    cornerRadius = 18.dp,
                ) {
                    Text(text = viewModel.message.orEmpty())
                }
            }
        }
    }
}
