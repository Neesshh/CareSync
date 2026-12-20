package com.caresync.app.ui.components


import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/*
* CareSyncScreenLayout: Template for screens when changing pages
* (profile, main dashboard, alarm)
* This is optional anc just needs to add the content in like placeholderHome.kt
* holds topbar here as default
*
* Structure:
* ScreenLayout (parent)
* |
* V *Note content is run after the TopBar
* Topbar + Content (children)
*
*/
@Composable
fun CareSyncScreenLayout(
    title: String,
    onMenuClick : () -> Unit,
    onProfileClick: () -> Unit,
    content: @Composable () -> Unit
)
{
    Column(
        modifier = Modifier.fillMaxSize(),
    ){
        CareSyncTopBar(
            title = title,
            onMenuClick = onMenuClick,
            onProfileClick = onProfileClick,
            isProfilePage = false,
        )

        content()
    }
}