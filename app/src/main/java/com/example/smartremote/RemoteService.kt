package com.example.smartremote

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.example.smartremote.ui.RemoteViewModel

// The activity and service must share one socket, even when the task is recreated.
class RemoteApplication : Application(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    val remote by lazy {
        ViewModelProvider(this, RemoteViewModel.factory(this))[RemoteViewModel::class.java]
    }
}

class RemoteService : Service() {
    private val remote get() = (application as RemoteApplication).remote

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        val channel = "tv_connection"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, "TV connection", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        val disconnect = PendingIntent.getService(this, 1,
            Intent(this, RemoteService::class.java).setAction(DISCONNECT),
            PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, channel)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Smart Remote")
            .setContentText("Keeping your TV connection active over Wi-Fi")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Disconnect", disconnect).build())
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(1, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == DISCONNECT) remote.disconnect()
        if (!remote.resumePairedSession()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    companion object {
        private const val DISCONNECT = "com.example.smartremote.DISCONNECT"
    }
}
