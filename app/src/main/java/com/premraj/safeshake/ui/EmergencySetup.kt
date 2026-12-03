package com.premraj.safeshake.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.premraj.safeshake.core.EmergencyLocationManager
import com.premraj.safeshake.core.PermissionCoordinator
import com.premraj.safeshake.data.AppSettings
import com.premraj.safeshake.data.SettingsRepository
import com.premraj.safeshake.emergency.EmergencyMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun EmergencySetup(settings: AppSettings, repository: SettingsRepository) {
    val context = LocalContext.current
    val scope = rememberSafeScope()
    refreshOnResume()
    var consent by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf("") }
    var previewBusy by remember { mutableStateOf(false) }
    val smsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch { repository.setSosSmsEnabled(granted) }
        feedback = if (granted) "Automatic SOS SMS enabled." else "SMS permission denied. You can still use the call shortcut."
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val granted = PermissionCoordinator.locationGranted(context)
        scope.launch { repository.setSosLocationEnabled(granted) }
        feedback = if (granted) "SOS location enabled. Approximate location is also supported." else "Location permission denied. SOS can send a message without location."
    }
    Text("Contact alerts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text("After the 5-second SOS countdown, SafeShake can send an automated SMS to your saved contacts. SMS charges may apply. Call opens the dialer for your primary contact.")
    SwitchRow("Automatic SOS SMS", settings.sosSmsEnabled, !settings.isArmed) { enabled ->
        if (enabled) consent = "sms" else scope.launch { repository.setSosSmsEnabled(false) }
    }
    Text(if (PermissionCoordinator.smsGranted(context)) "SMS permission granted" else "SMS permission needed", style = MaterialTheme.typography.bodySmall)
    SwitchRow("Include SOS location", settings.sosLocationEnabled, !settings.isArmed) { enabled ->
        if (enabled) consent = "location" else scope.launch { repository.setSosLocationEnabled(false) }
    }
    Text(if (PermissionCoordinator.locationGranted(context)) "${if (PermissionCoordinator.fineLocationGranted(context)) "Precise" else "Approximate"} location permitted" else "Location permission needed", style = MaterialTheme.typography.bodySmall)
    Text("Location is requested during SOS or the preview below. A recent cached location may be used and is labelled with its time and accuracy. Contacts are sent a Maps link through SMS. Optional live sharing is configured separately below.", style = MaterialTheme.typography.bodySmall)
    if (settings.isArmed) Text("Disarm Safety Mode to change contact-alert options, then re-arm to apply them.", color = MaterialTheme.colorScheme.primary)
    if (feedback.isNotBlank()) Text(feedback, style = MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick = { openExternal(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }) {
        Text("Open permission settings")
    }
    OutlinedButton(
        enabled = PermissionCoordinator.locationGranted(context) && !previewBusy,
        onClick = {
            scope.launch {
                previewBusy = true
                try {
                    preview = EmergencyMessage.build(EmergencyLocationManager(context).getBestLocation())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    preview = "Location preview failed. Check location services and permissions."
                } finally { previewBusy = false }
            }
        },
    ) { Text(if (previewBusy) "Obtaining preview…" else "Preview location message (no SMS sent)") }
    if (preview.isNotBlank()) Text(preview, style = MaterialTheme.typography.bodySmall)

    if (consent != null) {
        val isSms = consent == "sms"
        AlertDialog(
            onDismissRequest = { consent = null },
            title = { Text(if (isSms) "Enable automatic emergency SMS?" else "Include your location in SOS?") },
            text = { Text(if (isSms) "SafeShake will send an automated emergency SMS to each saved trusted contact after an SOS countdown completes, including location if enabled. This uses your default SMS SIM and may incur carrier charges. Test Gesture mode never sends messages." else "While Safety Mode is armed, SafeShake prepares location access so it can get your location during SOS with the screen locked. It requests location only during SOS or a preview. The Maps link and fix time are shared with trusted contacts by SMS if SMS is enabled. Allow while using the app; approximate access is supported.") },
            confirmButton = { TextButton(onClick = {
                consent = null
                if (isSms) {
                    if (PermissionCoordinator.smsGranted(context)) scope.launch { repository.setSosSmsEnabled(true) }
                    else smsPermission.launch(Manifest.permission.SEND_SMS)
                } else {
                    if (PermissionCoordinator.locationGranted(context)) scope.launch { repository.setSosLocationEnabled(true) }
                    else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            }) { Text("Enable") } },
            dismissButton = { TextButton(onClick = { consent = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, modifier = Modifier.weight(1f).padding(top = 12.dp))
        Switch(modifier = Modifier.semantics { contentDescription = title }, checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

@Composable
internal fun refreshOnResume(): Int {
    var version by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) version++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return version
}

internal fun openExternal(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }

internal fun dialContact(context: Context, phone: String): Boolean =
    openExternal(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)))
