package com.mantujewellers.billing.desktop

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.mantujewellers.billing.data.MantuRepository
import com.mantujewellers.billing.database.ShopSettingsEntity
import com.mantujewellers.billing.desktop.database.DesktopMantuDatabase
import com.mantujewellers.billing.desktop.security.DesktopCredentialStore
import com.mantujewellers.billing.desktop.sync.DesktopSyncCoordinator
import com.mantujewellers.billing.network.SupabaseApiClient
import com.mantujewellers.billing.sync.SyncProcessor
import com.mantujewellers.billing.ui.MantuAppController
import com.mantujewellers.billing.ui.MantuRootApp
import com.mantujewellers.billing.ui.theme.MantuJewellersTheme
import kotlinx.coroutines.runBlocking
import java.io.File

fun main() = application {
    val appDataDir = File(System.getProperty("user.home"), ".mantujewellers").apply { mkdirs() }
    val userFilesDir = File(System.getProperty("user.home"), "MantuJewellers").apply { mkdirs() }

    val db = DesktopMantuDatabase.create(File(appDataDir, "mantu_jewellers_billing.db"))
    runBlocking {
        if (db.shopSettingsDao().getSettings() == null) {
            db.shopSettingsDao().upsert(ShopSettingsEntity())
        }
    }

    val credentialStore = DesktopCredentialStore(appDataDir)
    val apiClient = SupabaseApiClient(credentialStore)
    val syncProcessor = SyncProcessor(
        db = db,
        api = apiClient,
        credentialStore = credentialStore
    )
    val syncCoordinator = DesktopSyncCoordinator(syncProcessor)
    if (credentialStore.getSession() != null) {
        syncCoordinator.schedulePeriodicSync()
        syncCoordinator.enqueueImmediateSync()
    }
    val repository = MantuRepository(db, credentialStore, syncCoordinator)
    val platform = DesktopPlatformBridge(userFilesDir)

    var backHandler: (() -> Unit)? = null
    val windowIcon = remember {
        Thread.currentThread().contextClassLoader.getResourceAsStream("app_icon.png")?.use { stream ->
            val img = org.jetbrains.skia.Image.makeFromEncoded(stream.readBytes()).toComposeImageBitmap()
            BitmapPainter(img)
        }
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Mantu Jewellers - Billing & Inventory",
        icon = windowIcon,
        state = rememberWindowState(width = 1120.dp, height = 820.dp),
        onKeyEvent = { event ->
            if (event.type == KeyEventType.KeyUp && event.key == Key.Escape) {
                backHandler?.invoke()
                backHandler != null
            } else {
                false
            }
        }
    ) {
        val scope = rememberCoroutineScope()
        val controller = remember {
            MantuAppController(
                scope = scope,
                platform = platform,
                repository = repository,
                db = db,
                apiClient = apiClient,
                credentialStore = credentialStore,
                syncCoordinator = syncCoordinator
            )
        }

        MantuJewellersTheme {
            MantuRootApp(
                controller = controller,
                useLeftSidebar = true,
                registerBackHandler = { enabled, onBack ->
                    if (enabled) {
                        backHandler = onBack
                    } else if (backHandler == onBack) {
                        backHandler = null
                    }
                }
            )
        }
    }
}
