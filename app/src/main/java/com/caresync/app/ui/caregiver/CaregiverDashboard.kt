package com.caresync.app.ui.caregiver

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import com.caresync.app.data.model.Name
import com.caresync.app.data.model.User
import com.caresync.app.data.model.UserProfile
import com.caresync.app.ui.theme.CareSyncTheme

@Composable
fun CaregiverDashboard(
    patient: UserProfile,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            Row {
                Button(
                    onClick = {onBack()}
                ) {
                    Text("BACK")
                }
                Text("CAREGIVER DASHBOARD WIP", style = MaterialTheme.typography.headlineMedium)
            }
        },
        bottomBar = {},
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter

        ){
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ){
                Image(painter = painterResource(patient.profileImage), contentDescription = "")
                Text(patient.displayName.first)
                Text(patient.displayName.last)
            }
        }
    }
}


@Preview
@Composable
fun CaregiverDashboardPreview()
{
    val testPatient = UserProfile(User(name = Name(first = "John", last = "Smith")))
    CareSyncTheme {
        CaregiverDashboard(testPatient, onBack = {})
    }
}


