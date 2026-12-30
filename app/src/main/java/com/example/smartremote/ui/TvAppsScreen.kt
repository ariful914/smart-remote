package com.example.smartremote.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun Modifier.tvFocus(): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    onFocusChanged { focused = it.hasFocus }
        .border(3.dp, if (focused) Color.White else Color.Transparent, CircleShape)
}

private data class TvApp(val name: String, val pkg: String, val launch: Intent)

@Composable
internal fun TvAppsScreen(close: () -> Unit) {
    BackHandler(onBack = close)
    val context = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var apps by remember { mutableStateOf<List<TvApp>?>(null) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                pm.queryIntentActivities(launcher, 0).mapNotNull { info ->
                    val pkg = info.activityInfo.packageName
                    if (pkg == context.packageName || !info.activityInfo.exported) return@mapNotNull null
                    val launch = pm.getLeanbackLaunchIntentForPackage(pkg) ?: return@mapNotNull null
                    TvApp(info.loadLabel(pm).toString(), pkg, launch)
                }.distinctBy { it.pkg }.sortedBy { it.name.lowercase() }
            }
        }
    }

    fun open(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: RuntimeException) {
            Toast.makeText(context, "This action is unavailable on this TV", Toast.LENGTH_SHORT).show()
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 48.dp, vertical = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("TV apps", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                OutlinedButton(close, Modifier.tvFocus()) { Text("Receiver") }
            }
            Text("Select an app to launch it. Manage opens its Android settings.")
            Spacer(Modifier.height(16.dp))
            if (apps == null) LinearProgressIndicator()
            if (apps?.isEmpty() == true) Text("No other TV launcher apps found.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(apps.orEmpty(), key = { it.pkg }) { app ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button({ open(app.launch) }, Modifier.weight(1f).tvFocus()) { Text(app.name) }
                        OutlinedButton({
                            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", app.pkg, null)))
                        }, Modifier.tvFocus()) { Text("Manage") }
                    }
                }
            }
        }
    }
}
