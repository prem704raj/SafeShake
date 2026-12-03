package com.premraj.safeshake

import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.premraj.safeshake.ui.theme.SafeShakeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PrivacyPolicyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SafeShakeTheme {
                var paragraphs by remember { mutableStateOf<List<String>>(emptyList()) }
                LaunchedEffect(Unit) {
                    paragraphs = withContext(Dispatchers.IO) { assets.open("privacy_policy.txt").bufferedReader().use { it.readText() }.split("\n\n").filter(String::isNotBlank) }
                }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Privacy policy", style = MaterialTheme.typography.headlineMedium)
                        TextButton(onClick = { finish() }) { Text("Back to SafeShake") }
                        Text(if (BuildConfig.PUBLISHER_NAME.isBlank()) "Development build: publisher and privacy contact details are pending." else "Publisher: ${BuildConfig.PUBLISHER_NAME}")
                        if (BuildConfig.SUPPORT_EMAIL.isNotBlank()) Text("Privacy contact: ${BuildConfig.SUPPORT_EMAIL}")
                        val url = BuildConfig.PRIVACY_URL.toUri()
                        if (url.scheme == "https" && !url.host.isNullOrBlank() && url.userInfo == null) {
                            OutlinedButton(onClick = { runCatching { startActivity(Intent(Intent.ACTION_VIEW, url)) } }) { Text("Open published policy") }
                        }
                        paragraphs.forEach { Text(it.trim()) }
                    }
                }
            }
        }
    }
}
