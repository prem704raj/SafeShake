package com.premraj.safeshake.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import android.provider.ContactsContract
import android.hardware.Sensor
import android.hardware.SensorManager
import com.premraj.safeshake.core.SafetyRuntime
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.premraj.safeshake.core.FlashlightController
import com.premraj.safeshake.core.PermissionCoordinator
import com.premraj.safeshake.data.AppSettings
import com.premraj.safeshake.data.ContactRepository
import com.premraj.safeshake.data.SettingsRepository
import com.premraj.safeshake.data.TrustedContact
import com.premraj.safeshake.emergency.SosState
import com.premraj.safeshake.feature.test.TestGestureSession
import com.premraj.safeshake.sensor.GestureAction
import com.premraj.safeshake.sensor.GestureBurstInterpreter
import com.premraj.safeshake.sensor.Sensitivity
import com.premraj.safeshake.service.SafetyMonitoringService
import kotlinx.coroutines.launch
import java.util.Locale

private enum class AppTab(val label: String) {
    HOME("Home"),
    CONTACTS("Contacts"),
    TEST("Test"),
    AUDIO("Audio"),
    SETTINGS("Settings"),
}

@Composable
fun SafeShakeApp() {
    val context = LocalContext.current
    val repository = remember { SettingsRepository(context) }
    val contactRepository = remember { ContactRepository(context) }
    val settings by repository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val contacts by contactRepository.contacts.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberSafeScope()
    var selectedTab by remember { mutableStateOf(AppTab.HOME) }
    var pendingArm by remember { mutableStateOf(false) }
    var armError by remember { mutableStateOf("") }
    refreshOnResume()

    fun arm() {
        try {
            startSafetyMode(context, settings.sosLocationEnabled, settings.recordingEnabled)
            armError = ""
        } catch (_: RuntimeException) {
            armError = "Safety Mode could not start. Check permissions and try arming again."
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (pendingArm) {
            pendingArm = false
            if (granted && PermissionCoordinator.notificationsGranted(context)) arm() else armError = "Notifications are required for Safety Mode. Enable SafeShake and its notification channels in phone settings."
        }
    }

    fun requestArm() {
        if (PermissionCoordinator.notificationsGranted(context)) {
            arm()
        } else if (!PermissionCoordinator.notificationRuntimeGranted(context)) {
            pendingArm = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            armError = "Enable SafeShake notifications and both notification channels in phone settings, then arm again."
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Text(tabGlyph(tab)) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (selectedTab) {
                AppTab.HOME -> HomeScreen(
                    settings = settings,
                    contactsCount = contacts.size,
                    primaryContact = contacts.firstOrNull(),
                    armError = armError,
                    notificationsReady = PermissionCoordinator.notificationsGranted(context),
                    flashlightAvailable = remember { FlashlightController(context).isAvailable() },
                    onArm = ::requestArm,
                    onDisarm = { stopSafetyMode(context) },
                    onCancelSos = { sendSafetyServiceAction(context, SafetyMonitoringService.ACTION_CANCEL_SOS) },
                    onEndSos = { sendSafetyServiceAction(context, SafetyMonitoringService.ACTION_END_SOS) },
                    onOpenContacts = { selectedTab = AppTab.CONTACTS },
                    onOpenTest = { selectedTab = AppTab.TEST },
                    onOpenSettings = { selectedTab = AppTab.SETTINGS },
                    onStartSos = { sendSafetyServiceAction(context, SafetyMonitoringService.ACTION_REQUEST_SOS) },
                )

                AppTab.CONTACTS -> ContactsScreen(
                    contacts = contacts,
                    repository = contactRepository,
                )

                AppTab.TEST -> TestScreen(settings)
                AppTab.AUDIO -> RecordingsScreen()

                AppTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    repository = repository,
                    onSensitivityChanged = { sensitivity ->
                        scope.launch { repository.setSensitivity(sensitivity) }
                    },
                    onFlashlightGestureChanged = { enabled ->
                        scope.launch { repository.setFlashlightGestureEnabled(enabled) }
                    },
                    onSirenChanged = { enabled ->
                        scope.launch { repository.setSosSirenEnabled(enabled) }
                    },
                    onStrobeChanged = { enabled ->
                        scope.launch { repository.setSosStrobeEnabled(enabled) }
                    },
                )
            }
        }
    }
}

private fun tabGlyph(tab: AppTab): String = when (tab) {
    AppTab.HOME -> "●"
    AppTab.CONTACTS -> "♧"
    AppTab.TEST -> "⌁"
    AppTab.AUDIO -> "♪"
    AppTab.SETTINGS -> "⚙"
}

@Composable
private fun HomeScreen(
    settings: AppSettings,
    contactsCount: Int,
    primaryContact: TrustedContact?,
    armError: String,
    notificationsReady: Boolean,
    flashlightAvailable: Boolean,
    onArm: () -> Unit,
    onDisarm: () -> Unit,
    onCancelSos: () -> Unit,
    onEndSos: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenTest: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartSos: () -> Unit,
) {
    val context = LocalContext.current
    val serviceMessage by SafetyRuntime.message.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "SafeShake",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Fast access to safety actions without unlocking your phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        StatusCard(
            armed = settings.isArmed,
            onArm = onArm,
            onDisarm = onDisarm,
        )
        if (armError.isNotBlank()) Text(armError, color = MaterialTheme.colorScheme.error)
        if (serviceMessage.isNotBlank()) Text(serviceMessage, color = MaterialTheme.colorScheme.error)
        BatteryWarning()

        if (settings.sosState != SosState.IDLE) {
            SosStateCard(
                state = settings.sosState,
                onCancel = onCancelSos,
                onEnd = onEndSos,
            )
            if (settings.sosState == SosState.ACTIVE && primaryContact != null) {
                OutlinedButton(onClick = { dialContact(context, primaryContact.phone) }) { Text("Call ${primaryContact.name}") }
            }
        }
        if (settings.sosDeliverySummary.isNotBlank()) Text(settings.sosDeliverySummary, style = MaterialTheme.typography.bodyMedium)
        LiveTrackingStatusCard()
        RecordingStatusCard()
        if (settings.isArmed && settings.sosState == SosState.IDLE) {
            OutlinedButton(onClick = onStartSos, modifier = Modifier.fillMaxWidth()) { Text("Start SOS countdown") }
            Text("Starts the real SOS flow and your configured contact alerts.", style = MaterialTheme.typography.bodySmall)
        }
        if (settings.sosState == SosState.ACTIVE && settings.sosLocationLink.isNotBlank()) {
            TextButton(onClick = { openExternal(context, Intent(Intent.ACTION_VIEW, settings.sosLocationLink.toUri())) }) { Text("View SOS location on Maps") }
        }

        SectionTitle("Gesture shortcuts")
        InfoCard(
            title = "2 shakes",
            body = if (settings.flashlightGestureEnabled) {
                "Toggle the flashlight while Safety Mode is armed."
            } else {
                "Flashlight shortcut is currently disabled."
            },
            trailing = "Flashlight",
        )
        InfoCard(
            title = "5 shakes",
            body = "Start a 5-second SOS countdown. Cancel from the app or emergency notification if triggered accidentally.",
            trailing = "SOS",
        )

        SectionTitle("Readiness")
        ReadinessRow("Accelerometer", "Required for shake detection", context.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null)
        ReadinessRow("Flashlight", "Used by the double-shake shortcut", flashlightAvailable)
        ReadinessRow("Notifications", "Shows when Safety Mode is running", notificationsReady)
        ReadinessRow("Trusted contacts", "$contactsCount of ${ContactRepository.MAX_CONTACTS} saved locally", contactsCount > 0)
        ReadinessRow("Emergency SMS", if (settings.sosSmsEnabled && PermissionCoordinator.smsGranted(context)) "Enabled — uses your default SMS SIM" else "Off or permission missing — configure in Settings", settings.sosSmsEnabled && PermissionCoordinator.smsGranted(context))
        ReadinessRow("SOS location", if (settings.sosLocationEnabled && PermissionCoordinator.locationGranted(context)) "Enabled — arm with phone location switched on" else "Off or permission missing — configure in Settings", settings.sosLocationEnabled && PermissionCoordinator.locationGranted(context))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = onOpenContacts,
            ) {
                Text("Contacts")
            }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = onOpenTest,
            ) {
                Text("Test gestures")
            }
        }
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpenSettings,
        ) {
            Text("Settings")
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SosStateCard(
    state: SosState,
    onCancel: () -> Unit,
    onEnd: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (state == SosState.COUNTDOWN) "SOS COUNTDOWN" else "SOS ACTIVE",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = if (state == SosState.COUNTDOWN) {
                    "The emergency sequence is waiting for the 5-second cancellation window to finish."
                } else {
                    "Local siren/strobe actions are running according to your SOS settings."
                },
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = if (state == SosState.COUNTDOWN) onCancel else onEnd,
            ) {
                Text(if (state == SosState.COUNTDOWN) "Cancel SOS" else "I'm safe — stop SOS")
            }
        }
    }
}

@Composable
private fun StatusCard(
    armed: Boolean,
    onArm: () -> Unit,
    onDisarm: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (armed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (armed) "SAFETY MODE ARMED" else "SAFETY MODE DISARMED",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (armed) {
                    "Shake monitoring is active. You can lock the phone and keep it in your pocket."
                } else {
                    "Arm Safety Mode before you go out. Android will show a persistent notification while monitoring is active."
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = if (armed) onDisarm else onArm,
            ) {
                Text(if (armed) "Disarm Safety Mode" else "Arm Safety Mode")
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String, trailing: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ReadinessRow(title: String, body: String, ready: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (ready) "✓" else "!", color = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ContactsScreen(
    contacts: List<TrustedContact>,
    repository: ContactRepository,
) {
    val context = LocalContext.current
    val scope = rememberSafeScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    val phonePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use
            val selectedName = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME))
            val selectedPhone = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER))
            scope.launch {
                val added = repository.add(selectedName.orEmpty(), selectedPhone.orEmpty())
                message = if (added) "Trusted contact added." else "That contact is already saved, invalid, or the list is full."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Trusted contacts", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Save up to ${ContactRepository.MAX_CONTACTS} people you trust. SOS SMS goes to all saved contacts when enabled. The primary contact is used for the call shortcut.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = contacts.size < ContactRepository.MAX_CONTACTS,
            onClick = {
                phonePicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
            },
        ) {
            Text("Pick from phone")
        }

        SectionTitle("Add manually")
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            singleLine = true,
        )
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
        )
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = contacts.size < ContactRepository.MAX_CONTACTS && phone.isNotBlank(),
            onClick = {
                scope.launch {
                    val added = repository.add(name, phone)
                    if (added) {
                        name = ""
                        phone = ""
                        message = "Trusted contact added."
                    } else {
                        message = "Enter a valid number, avoid duplicates, and keep the list to ${ContactRepository.MAX_CONTACTS}."
                    }
                }
            },
        ) {
            Text("Add trusted contact")
        }

        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }

        SectionTitle("Saved contacts (${contacts.size}/${ContactRepository.MAX_CONTACTS})")
        if (contacts.isEmpty()) {
            InfoCard(
                title = "No trusted contacts yet",
                body = "Add at least one contact before enabling emergency SMS in Settings.",
                trailing = "0 saved",
            )
        } else {
            contacts.forEach { contact ->
                ContactCard(
                    contact = contact,
                    primary = contact.id == contacts.first().id,
                    onMakePrimary = { scope.launch { repository.makePrimary(contact.id) } },
                    onRemove = {
                        scope.launch {
                            repository.remove(contact.id)
                            message = "${contact.name} removed."
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ContactCard(
    contact: TrustedContact,
    primary: Boolean,
    onMakePrimary: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(contact.name, fontWeight = FontWeight.SemiBold)
                Text(contact.phone, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (primary) Text("Primary call contact", style = MaterialTheme.typography.labelSmall)
            }
            if (!primary) TextButton(onClick = onMakePrimary) { Text("Make primary") }
            TextButton(onClick = onRemove) {
                Text("Remove")
            }
        }
    }
}

@Composable
private fun TestScreen(settings: AppSettings) {
    val context = LocalContext.current
    var testing by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf(true) }
    var acceleration by remember { mutableFloatStateOf(0f) }
    var peakCount by remember { mutableIntStateOf(0) }
    var flashlightGestureCount by remember { mutableIntStateOf(0) }
    var sosGestureCount by remember { mutableIntStateOf(0) }
    val interpreter = remember(settings.sensitivity) { GestureBurstInterpreter() }

    val session = remember(settings.sensitivity) {
        TestGestureSession(
            context = context,
            sensitivityProvider = { settings.sensitivity },
            onSample = { sample ->
                acceleration = sample.linearAcceleration
                val now = SystemClock.elapsedRealtime()
                val action = if (sample.peakDetected) {
                    peakCount += 1
                    interpreter.recordPeak(now)
                } else {
                    interpreter.resolveIdle(now)
                }
                when (action) {
                    GestureAction.FLASHLIGHT -> flashlightGestureCount += 1
                    GestureAction.SOS -> sosGestureCount += 1
                    null -> Unit
                }
            },
        )
    }

    DisposableEffect(session, testing, settings.isArmed) {
        if (testing && !settings.isArmed) {
            available = session.start()
        } else {
            session.stop()
        }
        onDispose { session.stop() }
    }

    LaunchedEffect(settings.isArmed) {
        if (settings.isArmed) testing = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Gesture test", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Test detection without toggling the flashlight. Safety Mode must be disarmed during testing.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Linear acceleration", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = String.format(Locale.getDefault(), "%.1f m/s²", acceleration),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(14.dp))
                Text("Peaks detected: $peakCount")
                Text("2-shake flashlight gestures: $flashlightGestureCount", fontWeight = FontWeight.SemiBold)
                Text("5-shake SOS gestures: $sosGestureCount", fontWeight = FontWeight.SemiBold)
            }
        }

        if (settings.isArmed) {
            Text("Disarm Safety Mode from Home before starting Test Mode.", color = MaterialTheme.colorScheme.error)
        } else if (!available) {
            Text("No accelerometer is available on this device.", color = MaterialTheme.colorScheme.error)
        }

        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = !settings.isArmed,
            onClick = {
                peakCount = 0
                flashlightGestureCount = 0
                sosGestureCount = 0
                interpreter.reset()
                testing = !testing
            },
        ) {
            Text(if (testing) "Stop test" else "Start test")
        }

        InfoCard(
            title = "Current sensitivity: ${settings.sensitivity.displayName}",
            body = "Try normal walking, then 2 deliberate shakes and 5 deliberate shakes. Two shakes resolve after a short pause so a 5-shake SOS burst cannot trigger the flashlight first.",
            trailing = "${settings.sensitivity.thresholdMps2} m/s²",
        )
    }
}

@Composable
private fun SettingsScreen(
    settings: AppSettings,
    repository: SettingsRepository,
    onSensitivityChanged: (Sensitivity) -> Unit,
    onFlashlightGestureChanged: (Boolean) -> Unit,
    onSirenChanged: (Boolean) -> Unit,
    onStrobeChanged: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        PhoneChecks(settings)
        RecentSosDataControls(repository)

        SectionTitle("Shake sensitivity")
        Text(
            "Start with Normal. Use Low if ordinary movement triggers gestures, or High if deliberate shakes are missed.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Sensitivity.entries.forEach { sensitivity ->
                FilterChip(
                    selected = settings.sensitivity == sensitivity,
                    onClick = { onSensitivityChanged(sensitivity) },
                    label = { Text(sensitivity.displayName) },
                )
            }
        }

        SectionTitle("Gesture actions")
        SettingSwitchRow(
            title = "Double-shake flashlight",
            body = "Toggle the phone flashlight while Safety Mode is armed.",
            checked = settings.flashlightGestureEnabled,
            onCheckedChange = onFlashlightGestureChanged,
        )

        SectionTitle("SOS actions")
        SettingSwitchRow(
            title = "Emergency siren",
            body = "Play a loud local alarm after the 5-second SOS countdown finishes.",
            checked = settings.sosSirenEnabled,
            onCheckedChange = onSirenChanged,
        )
        SettingSwitchRow(
            title = "Flashlight strobe",
            body = "Pulse the flashlight while SOS is active when a torch is available.",
            checked = settings.sosStrobeEnabled,
            onCheckedChange = onStrobeChanged,
        )

        SectionTitle("Privacy")
        EmergencySetup(settings, repository)
        LiveTrackingSetup(settings, repository)
        RecordingSetup(settings, repository)
        InfoCard(
            title = "On-device monitoring",
            body = "Shake detection and contacts stay on your phone. SOS SMS uses your mobile carrier. Optional live sharing sends your position to your configured server. Optional SOS recordings stay encrypted locally; audio backup requires a separate opt-in.",
            trailing = "Privacy",
        )
        Text(
            "SMS requires a default SIM and cellular service. Location may be unavailable indoors. The app reports sent, failed or unconfirmed attempts; contact receipt is not guaranteed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            modifier = Modifier.semantics { contentDescription = title },
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

private fun startSafetyMode(context: Context, locationEnabled: Boolean, recordingEnabled: Boolean) {
    val intent = Intent(context, SafetyMonitoringService::class.java).apply {
        action = SafetyMonitoringService.ACTION_START
        putExtra(SafetyMonitoringService.EXTRA_LOCATION_READY, locationEnabled && PermissionCoordinator.locationGranted(context) && androidx.core.location.LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java)))
        putExtra(SafetyMonitoringService.EXTRA_MICROPHONE_READY, recordingEnabled && PermissionCoordinator.microphoneGranted(context))
    }
    ContextCompat.startForegroundService(context, intent)
}

private fun stopSafetyMode(context: Context) {
    val intent = Intent(context, SafetyMonitoringService::class.java).apply {
        action = SafetyMonitoringService.ACTION_STOP
    }
    context.startService(intent)
}

private fun sendSafetyServiceAction(context: Context, action: String) {
    context.startService(
        Intent(context, SafetyMonitoringService::class.java).apply {
            this.action = action
        },
    )
}
