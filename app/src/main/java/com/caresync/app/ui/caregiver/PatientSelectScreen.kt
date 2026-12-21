package com.caresync.app.ui.caregiver

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.caresync.app.R
import com.caresync.app.data.model.Name
import com.caresync.app.data.model.User
import com.caresync.app.data.model.UserProfile
import com.caresync.app.data.model.UserTrie
import com.caresync.app.ui.theme.CareSyncTheme


@Composable
fun PatientSelectScreen(
    profiles: List<UserProfile>,
    onSignOut: () -> Unit,
    onSelectProfile: (UserProfile) -> Unit,
    onNewPressed: () -> Unit
) {
    val patients = UserTrie()
    patients.insert(profiles)
    var search by remember {mutableStateOf("")}
    val profiles = patients.find(search)

    Scaffold(
        topBar = {
            Row {
                //Sign-out button
                Button(
                    modifier = Modifier
                        .align(Alignment.CenterVertically),
                    onClick = onSignOut,
                    contentPadding = PaddingValues(all=2.dp)
                ) {
                    Icon(
                        modifier = Modifier.size(24.dp),
                        painter = painterResource(R.drawable.ic_logout),
                        contentDescription = "sign-out icon"
                    )
                }
                PatientSearch(
                    modifier = Modifier.weight(1f),
                    value = "",
                    onValueChange = {
                    search = it
                })
                //new patient button
                Button(
                    modifier = Modifier.align(Alignment.CenterVertically),
                    onClick = onNewPressed,
                    contentPadding = PaddingValues(all=0.dp)
                ) {
                    Icon(
                        modifier = Modifier
                            .size(24.dp),
                        painter = painterResource(R.drawable.ic_positive_outline),
                        contentDescription = "new patient icon"
                    )
                }
            }
        },
        bottomBar = {}
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding)
        ) {
            items(profiles) { profile ->
                PatientCard(profile, onClick = { selectedProfile ->
                    onSelectProfile(selectedProfile)
                })
            }
        }
    }

}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun PatientSelectScreenPreview() {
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

    CareSyncTheme {
        PatientSelectScreen(
            profiles = testProfiles,
            onSelectProfile = {},
            onSignOut = {},
            onNewPressed = {}
        )
    }
}


@Composable
fun PatientCard(
    user: UserProfile,
    onClick: (UserProfile) -> Unit = {}
) {
    Card(modifier = Modifier
        .padding(8.dp)
        .clickable {
            onClick(user)
        }

    ) {
        Row (modifier = Modifier
            .padding(4.dp)
        ){
            Image(painterResource(id = user.profileImage), contentDescription = "",
                modifier = Modifier
                    .width(64.dp)
                    .padding(4.dp)
                    .clip(CircleShape)

            )
            Column(modifier = Modifier
                .padding(8.dp)
                .fillMaxWidth()
                .align(Alignment.CenterVertically)
            ){
                Text(text = user.displayName.first + " " + user.displayName.last,
                    style = MaterialTheme.typography.headlineSmall)
                Text(text = user.relation,
                    style = MaterialTheme.typography.labelMedium)
            }

        }
    }


}

@Preview
@Composable
fun PatientCardPreview() {
    val testUser = UserProfile(
        User(name = Name(first = "John", last="Smith")),
        relation = "Relation"
    )
    CareSyncTheme{
        PatientCard(testUser)
    }
}


@Composable
fun PatientSearch(modifier: Modifier = Modifier, value: String, onValueChange: (String) -> Unit) {
    var text by rememberSaveable {mutableStateOf(value = value)}
    TextField(

        modifier = modifier,
        value = text,
        onValueChange = { newText ->
            text = newText
            onValueChange(newText)
        },
        maxLines = 1
    )
}

@Composable
@Preview
fun PatientSearchPreview() {
    CareSyncTheme {
        PatientSearch(value = "", onValueChange = {})
    }
}