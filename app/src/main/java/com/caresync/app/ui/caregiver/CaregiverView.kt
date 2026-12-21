package com.caresync.app.ui.caregiver

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.caresync.app.data.model.Name
import com.caresync.app.data.model.User
import com.caresync.app.data.model.UserProfile

@Composable
fun CaregiverView(currUserId: String, onSignOut: () -> Unit) {
    var screen by remember { mutableStateOf("patientSelect") }
    var currentPatient by remember {mutableStateOf<UserProfile?>(null)}


    when (screen) {
        "patientSelect" -> {
            PatientSelectScreen(
                profiles = getPatients(),
                onSignOut = onSignOut,
                onSelectProfile = {
                    currentPatient = it
                    screen = "dashboard"
                },
                onNewPressed = {
                    screen = "link_patient"
                }
            )
        }

        "dashboard" -> {
            currentPatient?.let {
                CaregiverDashboard(
                    it,
                    onBack = {
                        screen = "patientSelect"
                        currentPatient = null
                    }
                )
            }
        }

        "link_patient" -> {
            EnterCodeScreen(onBack = {
                screen = "patientSelect"
            })
        }
    }
}


fun createTestProfiles(): MutableList<UserProfile> {
    //region Temp Code for creating testing profiles
    //randomly generated list of names for testing
    val rawNames = listOf(
        "Dianne Rowe",
        "Clarissa Vincent",
        "Valentin Matthews",
        "Ed Mata",
        "Elliott Oliver",
        "Elliot Russell",
        "Jayleen Sosa",
        "Rudolph Hawkins",
        "Kathy Bates",
        "Emmalyn Landry"
    )

    // turn the names into UserProfiles that can be displayed
    val testProfiles = mutableListOf<UserProfile>()
    for(i in rawNames.indices) {
        val splitName = rawNames[i].split(" ")
        testProfiles.add(UserProfile(
            user = User(
                userId = i.toString(),
                name = Name(first = splitName[0], last = splitName[1])
            )
        ))
    }
    //endregion
    return testProfiles
}

fun getPatients(): MutableList<UserProfile> {
    //TODO: make this actually get the list of patients from Firestore
    return createTestProfiles()
}