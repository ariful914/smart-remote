package com.example.smartremote

import android.app.DownloadManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import android.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.example.smartremote.ui.RemoteScreen
import com.example.smartremote.ui.theme.SmartRemoteTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private val television by lazy {
        resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK ==
            android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }
    private val remote get() = (application as RemoteApplication).remote

    override fun onStart() {
        super.onStart()
        if (!television) remote.onVisible()
    }

    override fun onStop() {
        if (!television) remote.onHidden()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SmartRemoteTheme {
                if (television) {
                    com.example.smartremote.ui.TvReceiverScreen(
                        openApps = intent.action == Intent.ACTION_VIEW && intent.dataString == "smartremote://apps"
                    )
                } else {
                    RemoteScreen(viewModel = remote)
                }
            }
        }
        checkForUpdate()
    }

    private fun checkForUpdate() {
        // Keep development runs in Android Studio from checking production releases.
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) return
        lifecycleScope.launch {
            val update = withContext(Dispatchers.IO) {
                runCatching { GitHubUpdater.findUpdate(packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()) }
            }.getOrElse {
                // A failed or offline check must not block app startup.
                return@launch
            } ?: return@launch

            AlertDialog.Builder(this@MainActivity)
                .setTitle("Smart Remote update available")
                .setMessage("Version ${update.version} is ready to download.")
                .setPositiveButton("Download and install") { _, _ -> downloadAndInstall(update) }
                .setNegativeButton("Later", null)
                .show()
        }
    }

    private fun downloadAndInstall(update: ReleaseUpdate) {
        if (android.os.Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, "Allow Smart Remote to install updates, then tap Download and install again.",
                Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")))
            return
        }

        lifecycleScope.launch {
            val downloadId = withContext(Dispatchers.IO) {
                runCatching { GitHubUpdater.download(this@MainActivity, update) }
            }.getOrElse {
                Toast.makeText(this@MainActivity, "Could not start the update download.",
                    Toast.LENGTH_LONG).show()
                return@launch
            }
            Toast.makeText(this@MainActivity, "Downloading Smart Remote update…",
                Toast.LENGTH_SHORT).show()
            val manager = getSystemService(DownloadManager::class.java)
            while (true) {
                val query = DownloadManager.Query().setFilterById(downloadId)
                val cursor = manager.query(query)
                val status: Int
                val reason: Int
                cursor.use {
                    if (!it.moveToFirst()) return@launch
                    status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                }
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    val apk = manager.getUriForDownloadedFile(downloadId) ?: return@launch
                    val installer = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(apk, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        startActivity(installer)
                    } catch (_: Exception) {
                        Toast.makeText(this@MainActivity, "Could not open Android's installer.",
                            Toast.LENGTH_LONG).show()
                    }
                    return@launch
                }
                if (status == DownloadManager.STATUS_FAILED) {
                    Toast.makeText(this@MainActivity, "Update download failed ($reason).",
                        Toast.LENGTH_LONG).show()
                    return@launch
                }
                delay(750)
            }
        }
    }
}
