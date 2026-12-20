package com.caresync.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.caresync.app.data.model.Name

@Preview(showBackground = true)
@Composable
fun UserLinks(){
    CareSyncScreenLayout(
        title = "Linked Users",
        onMenuClick = {},
        onProfileClick = {}
    )
    {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        )
        {
            ExpandableCard(
                Name("Test", "Testes", "Testing"),
                isExpanded = false
            )

        }
    }
}