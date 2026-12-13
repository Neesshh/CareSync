package com.caresync.app.ui.caregiver

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.caresync.app.data.model.Name
import com.caresync.app.data.model.User
import com.caresync.app.data.model.UserProfile
import com.caresync.app.ui.theme.CareSyncTheme


@Composable
fun PatientSelectScreen(profiles: List<UserProfile>) {
    Scaffold(
        topBar = {
            PatientSearch()
        },
        bottomBar = {}
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            items(profiles) { profile ->
                PatientCard(profile)
            }
        }
    }

}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun PatientSelectScreenPreview() {
    var testProfiles = listOf(
        UserProfile(
            User(name = Name(first = "John", last = "Smith"))
        ),
        UserProfile(
            User(name = Name(first = "Jane", last = "Doe")),
            relation = "Mother"
        ),
    )
    testProfiles = testProfiles + testProfiles
    testProfiles = testProfiles + testProfiles
    testProfiles = testProfiles + testProfiles
    CareSyncTheme() {
        PatientSelectScreen(profiles = testProfiles)
    }
}


@Composable
fun PatientCard(
    user: UserProfile,
    onClick: () -> Unit = {}
) {
    Card(modifier = Modifier
        .padding(8.dp),
        onClick = onClick,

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
fun PatientSearch() {
    var text by rememberSaveable {mutableStateOf("Test")}
    TextField(

        modifier = Modifier
            .fillMaxWidth(),
        value = text,
        onValueChange = { newText ->
            text = newText
        },
        maxLines = 1
    )
}

@Composable
@Preview
fun PatientSearchPreview() {
    CareSyncTheme {
        PatientSearch()
    }
}
