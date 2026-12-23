package caravan.water.ui

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import caravan.water.meter.Eflow
import caravan.water.meter.MeterPresence
import caravan.water.meter.MeterRepository
import caravan.water.meter.MeterStore
import caravan.water.meter.MeterWork
import caravan.water.meter.UsageHistory
import caravan.water.meter.UsageLog
import caravan.water.widget.Widgets
import java.time.LocalDate
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    private var setupMessage by mutableStateOf<String?>(null)

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.BLUETOOTH_CONNECT] == false) {
            setupMessage = "Bluetooth permission is needed to read the meter."
        } else {
            refreshIfPaired()
        }
    }

    private val pairResult = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode != RESULT_OK) return@registerForActivityResult
        val address = addressFrom(res.data)
        if (address == null) {
            setupMessage = "Paired, but Android didn't say which meter. Try entering its address."
        } else {
            useMeter(address, observePresence = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val missing = buildList {
            if (!MeterRepository.hasPermission(this@MainActivity)) add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) permissions.launch(missing.toTypedArray())
        setContent {
            AppTheme {
                val state by MeterStore.flow(this).collectAsStateWithLifecycle()
                if (state.hasMeter) {
                    val history = remember(state.readAt) {
                        UsageHistory.daily(UsageLog.read(this), LocalDate.now(), 14, ZoneId.systemDefault())
                    }
                    AppShell(
                        state = state,
                        history = history,
                        onRefresh = { MeterWork.refreshNow(this) },
                        onReset = { MeterWork.resetNow(this) },
                        onChangeMeter = ::forgetMeter,
                    )
                } else {
                    SetupScreen(
                        message = setupMessage,
                        onPair = ::startPairing,
                        onManual = { useMeter(it, observePresence = false) },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshIfPaired()
    }

    private fun refreshIfPaired() {
        val s = MeterStore.current(this)
        val fresh = System.currentTimeMillis() - s.readAt < 2 * 60_000
        if (s.hasMeter && MeterRepository.hasPermission(this) && !fresh) MeterWork.refreshNow(this)
    }

    private fun useMeter(address: String, observePresence: Boolean) {
        MeterStore.update(this) { it.copy(address = address, reading = null, readAt = 0, error = null, errorAt = 0) }
        if (observePresence) MeterPresence.startObserving(this, address)
        MeterWork.scheduleHourly(this)
        MeterWork.refreshNow(this)
        Widgets.updateAll(this)
    }

    private fun forgetMeter() {
        MeterStore.update(this) { it.copy(address = null, reading = null, readAt = 0, error = null, errorAt = 0) }
        Widgets.updateAll(this)
    }

    private fun startPairing() {
        setupMessage = null
        val cdm = getSystemService(CompanionDeviceManager::class.java)
        if (cdm == null) {
            setupMessage = "This phone can't pair companion devices. Enter the address instead."
            return
        }
        val filter = BluetoothLeDeviceFilter.Builder()
            .setScanFilter(ScanFilter.Builder().setManufacturerData(Eflow.MANUFACTURER_ID, byteArrayOf()).build())
            .build()
        val request = AssociationRequest.Builder().addDeviceFilter(filter).setSingleDevice(false).build()
        val callback = object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) = launch(intentSender)

            @Deprecated("API 31-32 only")
            override fun onDeviceFound(intentSender: IntentSender) = launch(intentSender)

            override fun onFailure(error: CharSequence?) {
                setupMessage = "No meter found${error?.let { " ($it)" } ?: ""}. Is the old eFlow app closed?"
            }

            private fun launch(sender: IntentSender) = pairResult.launch(IntentSenderRequest.Builder(sender).build())
        }
        if (Build.VERSION.SDK_INT >= 33) {
            cdm.associate(request, mainExecutor, callback)
        } else {
            @Suppress("DEPRECATION")
            cdm.associate(request, callback, null)
        }
    }

    private fun addressFrom(data: Intent?): String? {
        data ?: return null
        if (Build.VERSION.SDK_INT >= 33) {
            data.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION, AssociationInfo::class.java)
                ?.deviceMacAddress?.toString()?.uppercase()?.let { return it }
        }
        val device: Parcelable? = if (Build.VERSION.SDK_INT >= 33) {
            data.getParcelableExtra(CompanionDeviceManager.EXTRA_DEVICE, Parcelable::class.java)
        } else {
            @Suppress("DEPRECATION")
            data.getParcelableExtra(CompanionDeviceManager.EXTRA_DEVICE)
        }
        return when (device) {
            is ScanResult -> device.device.address
            is BluetoothDevice -> device.address
            else -> null
        }
    }
}
