package com.caresync.app.ui.home

import com.caresync.app.services.AlarmPermissionHelper
import android.Manifest
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private const val TAG = "AlarmPermissionPrompts"

/**
 * Triggers the native Android 13+ (API 33+) runtime POST_NOTIFICATIONS permission dialog
 * once on app launch when permission has not yet been granted.
 */
@Composable
fun NotificationPermissionPrompt(){
    val context = LocalContext.current
    var hasRequested by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Log.i(TAG, "POST_NOTIFICATIONS granted by user.")
        }else{
            Log.w(
                TAG,
                "POST_NOTIFICATIONS denied by user. Medication alerts will not display until enabled in Settings."
            )
        }
    }
    LaunchedEffect(Unit) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasRequested &&
            !AlarmPermissionHelper.hasNotificationPermission(context)
        ){
            hasRequested = true
            Log.d(TAG, "Requesting runtime POST_NOTIFICATIONS permission on launch.")
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/**
 * Displays actionable warning cards when exact alarms or notifications are missing, and refreshes
 * automatically when the user returns from android settings.
 * Note for future me: Drop this directly into the real Patient Home/ Settings screen once built.
 */
@Composable
fun AlarmPermissionsBanner(modifier: Modifier = Modifier){
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasNotifications by remember {
        mutableStateOf(AlarmPermissionHelper.hasNotificationPermission(context))
    }
    var canScheduleExact by remember {
        mutableStateOf(AlarmPermissionHelper.canScheduleExactAlarms(context))
    }
    // recheck permissions whenever the user returns from android settings or a system dailog.
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifications = AlarmPermissionHelper.hasNotificationPermission(context)
                canScheduleExact = AlarmPermissionHelper.canScheduleExactAlarms(context)
                Log.d(
                    TAG,
                    "Permission check on resume: notifications=$hasNotifications, exactAlarms=$canScheduleExact"
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (hasNotifications && canScheduleExact) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!canScheduleExact) {
            PermissionWarningCard(
                title = "Exact Alarms Required",
                message = "CareSync needs exact alarm access so medication reminders notify on time.",
                buttonText = "Fix in Settings",
                onActionClick = { AlarmPermissionHelper.openExactAlarmSettings(context) }
            )
        }

        if (!hasNotifications) {
            PermissionWarningCard(
                title = "Notifications Disabled",
                message = "Turn on notifications so CareSync can display medication reminder alerts.",
                buttonText = "Enable Notifications",
                onActionClick = { AlarmPermissionHelper.openNotificationSettings(context) }
            )
        }
    }
}

@Composable
private fun PermissionWarningCard(
    title: String,
    message: String,
    buttonText: String,
    onActionClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = onActionClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(buttonText)
            }
        }
    }
}
