/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.ui.utils

import androidx.navigation.NavController
import com.fluxmusic.app.ui.screens.Screens

fun NavController.backToMain() {
    val mainRoutes = Screens.MainScreens.map { it.route }

    while (previousBackStackEntry != null &&
        currentBackStackEntry?.destination?.route !in mainRoutes
    ) {
        popBackStack()
    }
}
