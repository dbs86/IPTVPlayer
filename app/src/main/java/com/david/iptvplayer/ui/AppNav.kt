package com.david.iptvplayer.ui

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.david.iptvplayer.ui.auth.AuthState
import com.david.iptvplayer.ui.auth.AuthViewModel
import com.david.iptvplayer.ui.auth.LoginScreen
import com.david.iptvplayer.ui.categories.CategoriesScreen
import com.david.iptvplayer.ui.common.CenterMessage
import com.david.iptvplayer.ui.home.HomeScreen
import com.david.iptvplayer.ui.movie.MovieDetailScreen
import com.david.iptvplayer.ui.player.PlayerScreen
import com.david.iptvplayer.ui.series.SeriesDetailScreen

object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val SERIES = "series/{id}"
    const val PLAYER = "player"
    const val CATEGORIES = "categories"
    const val MOVIE = "movie/{id}"
    fun movie(id: Int) = "movie/$id"
    fun series(id: Int) = "series/$id"
}

@Composable
fun AppNav(authVm: AuthViewModel = hiltViewModel()) {
    val state by authVm.state.collectAsStateWithLifecycle()
    if (state is AuthState.Loading) {
        CenterMessage { CircularProgressIndicator() }
    } else {
        NavRoot(authVm, state)
    }
}

@Composable
private fun NavRoot(authVm: AuthViewModel, state: AuthState) {
    val nav = rememberNavController()
    val start = remember { if (state is AuthState.LoggedIn) Routes.HOME else Routes.LOGIN }
    var handled by remember { mutableStateOf(state) }

    // Login / logout swap the whole back stack.
    LaunchedEffect(state) {
        if (state != handled) {
            handled = state
            val route = if (state is AuthState.LoggedIn) Routes.HOME else Routes.LOGIN
            nav.navigate(route) { popUpTo(nav.graph.id) { inclusive = true } }
        }
    }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.LOGIN) {
            LoginScreen(authVm)
        }
        composable(Routes.HOME) {
            HomeScreen(
                onPlay = { nav.navigate(Routes.PLAYER) },
                onOpenSeries = { nav.navigate(Routes.series(it)) },
                onOpenMovie = { nav.navigate(Routes.movie(it)) },
                onLogout = authVm::logout,
                onOpenCategories = { nav.navigate(Routes.CATEGORIES) },
            )
        }
        composable(
            route = Routes.MOVIE,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) {
            MovieDetailScreen(onPlay = { nav.navigate(Routes.PLAYER) })
        }
        composable(Routes.CATEGORIES) {
            CategoriesScreen()
        }
        composable(
            route = Routes.SERIES,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) {
            SeriesDetailScreen(onPlay = { nav.navigate(Routes.PLAYER) })
        }
        composable(Routes.PLAYER) {
            PlayerScreen(onExit = { nav.popBackStack() })
        }
    }
}
