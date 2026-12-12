package com.aiphone.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.aiphone.launcher.ui.HomeScreen
import com.aiphone.launcher.ui.SettingsScreen
import com.aiphone.launcher.voice.VoiceInput

class MainActivity : ComponentActivity() {

    private val vm: AssistantViewModel by viewModels()
    private lateinit var voice: VoiceInput
    private var showSettings by mutableStateOf(false)

    private val askPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        voice = VoiceInput(
            this,
            onPartial = vm::setPartial,
            onFinal = vm::submit,
            onStopped = { error -> vm.setListening(false, error) },
        )

        askPermissions.launch(PERMISSIONS)
        showSettings = vm.needsSetup

        // A home screen never "exits": Back clears the conversation instead.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (showSettings) showSettings = false else vm.clear()
            }
        })

        setContent {
            val state by vm.state.collectAsState()
            if (showSettings) {
                SettingsScreen(
                    settings = vm.settings,
                    onDone = { vm.reloadSettings(); showSettings = false },
                    onNotificationAccess = { open(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                    onChooseHome = { open(AndroidSettings.ACTION_HOME_SETTINGS) },
                    onPhoneSettings = { open(AndroidSettings.ACTION_SETTINGS) },
                )
            } else {
                HomeScreen(
                    state = state,
                    onMic = ::toggleListening,
                    onSend = vm::submit,
                    onConfirm = vm::answerConfirmation,
                    onClear = vm::clear,
                    onOpenSettings = { showSettings = true },
                )
            }
        }
    }

    private fun toggleListening() {
        if (vm.state.value.listening) {
            voice.stop(); vm.setListening(false); return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            askPermissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO)); return
        }
        if (!voice.available) {
            vm.setListening(false, "This phone has no speech service. Type instead."); return
        }
        vm.setListening(true)
        voice.start()
    }

    private fun open(action: String) {
        startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onDestroy() {
        voice.destroy()
        super.onDestroy()
    }

    companion object {
        private val PERMISSIONS = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_SMS,
        )
    }
}
