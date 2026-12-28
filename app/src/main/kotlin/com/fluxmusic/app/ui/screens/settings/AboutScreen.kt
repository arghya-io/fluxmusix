/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.ui.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.fluxmusic.app.LocalPlayerAwareWindowInsets
import com.fluxmusic.app.R
import com.fluxmusic.app.ui.component.IconButton
import com.fluxmusic.app.ui.utils.backToMain

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val uri = LocalUriHandler.current
    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painterResource(R.drawable.fluxmusix_wordmark),
            contentDescription = "FluxMusix",
            modifier = Modifier.size(180.dp).clip(RoundedCornerShape(32.dp)),
        )
        Text("FluxMusix", style = MaterialTheme.typography.displaySmall)
        Text("by Arghya", color = MaterialTheme.colorScheme.onSurfaceVariant)
        AboutCard("Source code", "github.com/arghya-io/fluxmusix") {
            uri.openUri("https://github.com/arghya-io/fluxmusix")
        }
        AboutCard("Report an issue", "Tell us what broke") {
            uri.openUri("https://github.com/arghya-io/fluxmusix/issues")
        }
        AboutCard("Open-source license", "GPL-3.0") {
            uri.openUri("https://github.com/arghya-io/fluxmusix/blob/main/NOTICE")
        }
        AboutCard("Support Development", "Voluntary support for ongoing UI updates and maintenance") {
            uri.openUri("https://github.com/sponsors/arghya-io")
        }
        Text("FluxMusix is not affiliated with, funded, authorized, or endorsed by YouTube, Google LLC, or any of its subsidiaries. All trademarks belong to their respective owners.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    TopAppBar(
        title = { Text("About") },
        navigationIcon = {
            IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
            }
        },
        scrollBehavior = scrollBehavior,
    )
}

@Composable
private fun AboutCard(title: String, subtitle: String, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
