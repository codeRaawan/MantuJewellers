package com.mantujewellers.billing

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.mantujewellers.billing.core.AndroidWebViewHolder
import com.mantujewellers.billing.notifications.BillNotificationHelper
import com.mantujewellers.billing.ui.MainViewModel
import com.mantujewellers.billing.ui.MantuRootApp
import com.mantujewellers.billing.ui.theme.DarkMaroon
import com.mantujewellers.billing.ui.theme.MantuJewellersTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import java.lang.ref.WeakReference

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val pendingNotificationBillId = MutableStateFlow<String?>(null)

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidWebViewHolder.currentActivity = WeakReference(this)
        BillNotificationHelper.ensureChannel(this)
        requestNotificationPermissionIfNeeded()
        handleIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(DarkMaroon.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(DarkMaroon.toArgb())
        )
        setContent {
            MantuJewellersTheme {
                val vm: MainViewModel = hiltViewModel()
                val notifBillId by pendingNotificationBillId.collectAsState()
                MantuRootApp(
                    controller = vm.controller,
                    pendingOpenBillId = notifBillId,
                    onConsumePendingOpenBillId = { pendingNotificationBillId.value = null },
                    registerBackHandler = { enabled, onBack ->
                        BackHandler(enabled = enabled, onBack = onBack)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        AndroidWebViewHolder.currentActivity = WeakReference(this)
    }

    private fun handleIntent(intent: Intent?) {
        val billId = intent?.getStringExtra(BillNotificationHelper.EXTRA_BILL_ID)
        if (!billId.isNullOrBlank()) {
            pendingNotificationBillId.value = billId
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
