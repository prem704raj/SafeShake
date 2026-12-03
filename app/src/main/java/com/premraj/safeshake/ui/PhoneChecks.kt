package com.premraj.safeshake.ui

import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.LocationManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.location.LocationManagerCompat
import com.premraj.safeshake.BuildConfig
import com.premraj.safeshake.core.BatteryPolicy
import com.premraj.safeshake.core.BatteryStatus
import com.premraj.safeshake.core.PermissionCoordinator
import com.premraj.safeshake.data.AppSettings
import com.premraj.safeshake.data.SettingsRepository
import com.premraj.safeshake.core.SafetyRuntime
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun rememberSafeScope(): CoroutineScope = rememberCoroutineScope {
    CoroutineExceptionHandler { _, _ -> SafetyRuntime.message.value = "The requested change could not be saved or completed. Check phone storage and try again." }
}

@Composable
internal fun RecentSosDataControls(repository: SettingsRepository) {
    val settings by repository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val scope = rememberSafeScope()
    var confirming by remember { mutableStateOf(false) }
    TextButton(enabled = !settings.isArmed, onClick = { confirming = true }) { Text("Clear recent local SOS result") }
    if (confirming) AlertDialog(onDismissRequest = { confirming = false }, title = { Text("Clear the recent SOS result?") },
        text = { Text("Clears the saved SMS result and Maps link on this phone. It does not recall messages, delete audio or remove a guardian's copies. Pending remote closure and deletion requests remain available to retry.") },
        confirmButton = { TextButton(onClick = { confirming = false; scope.launch { repository.clearSosDeliveryStatus() } }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } })
}

@Composable
internal fun BatteryWarning() {
    val context = LocalContext.current; val refreshed = refreshOnResume()
    val battery = remember(refreshed) { BatteryStatus.read(context) }
    if (BatteryPolicy.low(battery.percent, battery.charging) || battery.saver) {
        Text("${if (BatteryPolicy.low(battery.percent, battery.charging)) "Battery is low (${battery.percent}%). " else ""}${if (battery.saver) "Battery saver is on. " else ""}Charge your phone and test Safety Mode under these conditions.", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun PhoneChecks(settings: AppSettings) {
    val context = LocalContext.current; val refreshed = refreshOnResume()
    val battery = remember(refreshed) { BatteryStatus.read(context) }
    var feedback by remember { mutableStateOf("") }
    val sensor = context.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
    val locationOn = LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Phone checks", style = MaterialTheme.typography.titleMedium)
            Text("Shake sensor: ${if (sensor) "available" else "unavailable — Safety Mode cannot arm"}")
            Text("Notifications: ${if (PermissionCoordinator.notificationsGranted(context)) "enabled" else "blocked — enable before arming"}")
            Text("Battery: ${battery.percent?.let { "$it%" } ?: "unknown"}${if (battery.charging) " • charging" else ""} • saver ${if (battery.saver) "on" else "off"}")
            Text("SOS location: ${if (!settings.sosLocationEnabled) "off" else if (!PermissionCoordinator.locationGranted(context)) "permission missing" else if (!locationOn) "phone location switched off" else "permission granted — re-arm to prepare"}")
            Text("SOS microphone: ${if (!settings.recordingEnabled) "off" else if (!PermissionCoordinator.microphoneGranted(context)) "permission missing" else "permission granted — re-arm to prepare"}")
            Text("These checks show phone settings, not a guarantee of alert delivery. After permissions change, disarm and re-arm. Android may stop the process after revocation; force-stop or reboot requires opening the app and arming again.", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                if (!openExternal(context, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))) feedback = "Notification settings could not open. Open SafeShake in your phone's Settings app."
            }) { Text("Phone notification settings") }
            OutlinedButton(onClick = {
                if (!openExternal(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))) feedback = "Battery settings could not open. Use your phone's Settings app."
            }) { Text("Phone battery settings") }
            TextButton(onClick = { context.startActivity(Intent(context, com.premraj.safeshake.PrivacyPolicyActivity::class.java)) }) { Text("Read privacy policy") }
            Text("SafeShake ${BuildConfig.VERSION_NAME} • Android ${android.os.Build.VERSION.RELEASE}", style = MaterialTheme.typography.bodySmall)
            if (feedback.isNotBlank()) Text(feedback)
        }
    }
}
