package com.example.smartremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.smartremote.ui.RemoteScreen
import com.example.smartremote.ui.theme.SmartRemoteTheme

class MainActivity : ComponentActivity() {
    private val remote get() = (application as RemoteApplication).remote

    override fun onStart() {
        super.onStart()
        remote.onVisible()
    }

    override fun onStop() {
        remote.onHidden()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SmartRemoteTheme {
                RemoteScreen(viewModel = remote)
            }
        }
    }
}
