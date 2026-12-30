package com.example.smartremote.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Network
import android.net.NetworkRequest
import android.net.LinkProperties
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.smartremote.touchpad.TvTouchpadService
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.security.SecureRandom

@Composable
fun TvReceiverScreen(openApps: Boolean = false) {
    var apps by rememberSaveable { mutableStateOf(openApps) }
    if (apps) {
        TvAppsScreen { apps = false }
        return
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    var ip by remember { mutableStateOf<String?>(null) }
    val pin by TvTouchpadService.pairingPin.collectAsState()
    var enabled by remember { mutableStateOf(isTouchpadServiceEnabled(context)) }
    val connected by TvTouchpadService.connected.collectAsState()
    LaunchedEffect(lifecycle, enabled, connected) {
        if (enabled && !connected) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                // A peer can drop the connection after consuming a code but before receiving OK.
                while (!TvTouchpadService.connected.value) {
                    val code = newPin()
                    TvTouchpadService.pairingPin.value = code
                    try {
                        TvTouchpadService.pairingPin.first { it == null }
                        kotlinx.coroutines.delay(500)
                    } finally {
                        TvTouchpadService.pairingPin.compareAndSet(code, null)
                    }
                }
            }
        }
    }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            enabled = isTouchpadServiceEnabled(context)
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()
            val addresses = mutableMapOf<Network, String>()
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
                    val address = properties.linkAddresses.firstOrNull {
                        it.address is java.net.Inet4Address && it.address.isSiteLocalAddress
                    }?.address?.hostAddress
                    if (address == null) addresses.remove(network) else addresses[network] = address
                    ip = addresses.values.firstOrNull()
                }

                override fun onLost(network: Network) {
                    addresses.remove(network)
                    ip = addresses.values.firstOrNull()
                }
            }
            manager.registerNetworkCallback(request, callback, Handler(Looper.getMainLooper()))
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                manager.unregisterNetworkCallback(callback)
                ip = null
            }
        }
    }
    val qrValue = if (enabled && !connected && ip != null && pin != null) {
        "smartremote://touchpad?host=$ip&port=${TvTouchpadService.PORT}&pin=$pin"
    } else null
    val qr by produceState<Bitmap?>(null, qrValue) {
        value = null
        value = withContext(Dispatchers.Default) { qrValue?.let(::makeQr) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 36.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text("Smart Remote · TV Receiver", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Text(
                when {
                    !enabled -> "Enable the accessibility service to receive pointer gestures"
                    connected -> "Air mouse connected"
                    else -> "Receiver enabled · waiting for phone"
                },
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                qr?.let {
                    Card(shape = RoundedCornerShape(20.dp)) {
                        Image(it.asImageBitmap(), "Scan to pair Smart Remote touchpad",
                            Modifier.size(220.dp).padding(12.dp))
                    }
                }
                Spacer(Modifier.width(24.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Phone and TV on the same network", style = MaterialTheme.typography.titleMedium)
                    Text(ip?.let { "TV address: $it" } ?: "Connect to Wi-Fi or Ethernet", style = MaterialTheme.typography.bodyLarge)
                    if (enabled && !connected) Text(pin.orEmpty(), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                    Text("On your phone, select Find TV and pair using the TV code.")
                    if (enabled && !connected) Text("For Air mouse, scan this QR or enter the PIN above.")
                    if (!enabled) Text("Accessibility is optional and only needed for Air mouse.")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button({ apps = true }, Modifier.tvFocus()) { Text("TV apps") }
                OutlinedButton({
                    context.startActivity(Intent(context, com.example.smartremote.adshield.MainActivity::class.java))
                }, Modifier.tvFocus()) { Text("Ad & tracker filtering") }
                OutlinedButton({
                    try {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    } catch (_: RuntimeException) {
                        android.widget.Toast.makeText(context, "Open Accessibility in TV settings",
                            android.widget.Toast.LENGTH_SHORT).show()
                    }
                }, Modifier.tvFocus()) { Text(if (enabled) "Accessibility settings" else "Enable air mouse") }
            }
        }
    }
}

private fun makeQr(value: String): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 420, 420,
        mapOf(EncodeHintType.MARGIN to 1))
    val pixels = IntArray(matrix.width * matrix.height) { index ->
        if (matrix[index % matrix.width, index / matrix.width]) android.graphics.Color.BLACK
        else android.graphics.Color.WHITE
    }
    Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.RGB_565)
}.getOrNull()

private fun newPin() = (100000 + SecureRandom().nextInt(900000)).toString()

private fun isTouchpadServiceEnabled(context: Context): Boolean {
    val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
    return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { it.resolveInfo.serviceInfo.packageName == context.packageName &&
            it.resolveInfo.serviceInfo.name == TvTouchpadService::class.java.name }
}

