package com.caresync.app.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.caresync.app.ui.theme.DeepNavy
import com.caresync.app.ui.theme.SkyBlue


@Preview(showBackground = true)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CareSyncTopBar
(
    title:String = "Test",
    onMenuClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    isProfilePage: Boolean = false,
    primary:Color = DeepNavy,
    secondary:Color = SkyBlue
)
{
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = secondary,
                    titleContentColor = primary,
                ),
                title = {
                    Text(title, maxLines = 1)
                },
                navigationIcon = {
                    IconButton(onClick = onMenuClick){
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "Open Navigation Menu"
                        )
                    }
                },
                actions = {
                    if (!isProfilePage){
                        IconButton(onClick = onProfileClick){
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "profile",
                            )
                        }
                    }
                },
                windowInsets = WindowInsets(0,0,0,0)
            )
}