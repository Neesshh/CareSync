package com.caresync.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.caresync.app.data.model.Name



@Preview(showBackground = true)
@Composable
fun ExpandableCard(
    name: Name = Name(first ="John", last ="Doe"),
    phoneNumber: String = "8008675309",
    isExpanded:Boolean = false,
    unlinkUser: () -> Unit = {},
)
{
    if (!isExpanded){
        ElevatedCard(
            elevation = CardDefaults.cardElevation(
                defaultElevation = 6.dp
            ),
            modifier = Modifier
                .height(50.dp)
                .fillMaxWidth(0.95f),

        ) {
            Text(
                text = name.first + " " + name.last,
                modifier = Modifier.padding(16.dp),
                textAlign = TextAlign.Center
            )
        }
    }
    else {
        ElevatedCard(
            elevation = CardDefaults.cardElevation(
                defaultElevation = 6.dp
            ),
            modifier = Modifier
                .height(100.dp)
                .fillMaxWidth(0.95f),

            ) {
            Text(
                text = name.first + " " + name.last,
                modifier = Modifier.padding(16.dp),
                textAlign = TextAlign.Justify
            )
            Text(
                text = phoneNumber,
                modifier = Modifier.padding(16.dp),
                fontSize = 10.sp,
                textAlign = TextAlign.Justify
            )
        }
    }

}