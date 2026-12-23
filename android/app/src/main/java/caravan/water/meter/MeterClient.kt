package caravan.water.meter

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.io.IOException

private const val TAG = "MeterClient"

/**
 * Talks to one meter over GATT. Every operation waits for its callback before the next
 * starts (the official app crashes because it doesn't), and the whole exchange is retried
 * because BLE at the edge of range often fails service discovery on the first try.
 */
class MeterClient(private val context: Context) {

    suspend fun <T> withMeter(address: String, attempts: Int = 3, block: suspend (Session) -> T): T {
        var last: Exception? = null
        for (attempt in 1..attempts) {
            val session = Session(context, address)
            try {
                session.open()
                return block(session)
            } catch (e: TimeoutCancellationException) {
                last = IOException("meter did not answer in time", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
            } finally {
                session.close()
            }
            Log.w(TAG, "attempt $attempt failed: ${last?.message}")
            if (attempt < attempts) delay(2_000)
        }
        throw last ?: IOException("could not reach meter")
    }

    suspend fun read(address: String): Reading = withMeter(address) { it.read() }

    /** Sets the used counter to 0, so remaining goes back to the tank capacity. Returns the new reading. */
    suspend fun resetUsed(address: String): Reading = withMeter(address) {
        it.request(Eflow.CMD_USED, write = true, data = ByteArray(4))
        it.read()
    }

    @SuppressLint("MissingPermission") // Callers check BLUETOOTH_CONNECT first.
    class Session(private val context: Context, private val address: String) {
        private val notifications = Channel<ByteArray>(Channel.UNLIMITED)
        private val connected = CompletableDeferred<Unit>()
        private val discovered = CompletableDeferred<Unit>()
        @Volatile private var pending: CompletableDeferred<Int>? = null
        private var gatt: BluetoothGatt? = null

        private val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    connected.complete(Unit)
                    g.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    val e = IOException("disconnected (status $status)")
                    connected.completeExceptionally(e)
                    discovered.completeExceptionally(e)
                    pending?.completeExceptionally(e)
                    notifications.close(e)
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) discovered.complete(Unit)
                else discovered.completeExceptionally(IOException("service discovery failed ($status)"))
            }

            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
                pending?.complete(status)
            }

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                pending?.complete(status)
            }

            // API 33+ calls this one only.
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
                notifications.trySend(value.copyOf())
            }

            // API 31-32 call this one only.
            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                @Suppress("DEPRECATION")
                c.value?.let { notifications.trySend(it.copyOf()) }
            }
        }

        suspend fun open() {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
                ?: throw IOException("no Bluetooth adapter")
            if (!adapter.isEnabled) throw IOException("Bluetooth is off")
            val device = adapter.getRemoteDevice(address)
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
                ?: throw IOException("connectGatt failed")
            withTimeout(20_000) {
                connected.await()
                discovered.await()
            }
            val g = gatt!!
            val service = g.getService(Eflow.SERVICE) ?: throw IOException("not an eFlow meter")
            val notify = service.getCharacteristic(Eflow.NOTIFY) ?: throw IOException("no notify characteristic")
            if (!g.setCharacteristicNotification(notify, true)) throw IOException("could not enable notifications")
            val cccd = notify.getDescriptor(Eflow.CCCD) ?: throw IOException("no CCCD")
            gattOp {
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(cccd)
                }
            }
        }

        private suspend fun gattOp(start: () -> Boolean) {
            val done = CompletableDeferred<Int>()
            pending = done
            try {
                if (!start()) throw IOException("GATT busy")
                val status = withTimeout(5_000) { done.await() }
                if (status != BluetoothGatt.GATT_SUCCESS) throw IOException("GATT operation failed ($status)")
            } finally {
                pending = null
            }
        }

        suspend fun request(cmd: Int, write: Boolean = false, data: ByteArray? = null): ByteArray {
            val g = gatt ?: throw IOException("not connected")
            val ch = g.getService(Eflow.SERVICE)?.getCharacteristic(Eflow.WRITE)
                ?: throw IOException("no write characteristic")
            while (notifications.tryReceive().isSuccess) { /* drop stale replies */ }
            val frame = Eflow.frame(cmd, write, data)
            gattOp {
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeCharacteristic(ch, frame, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                        BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    @Suppress("DEPRECATION")
                    ch.value = frame
                    @Suppress("DEPRECATION")
                    g.writeCharacteristic(ch)
                }
            }
            return withTimeout(5_000) {
                var reply: ByteArray
                do {
                    reply = notifications.receive()
                } while (!Eflow.isReplyTo(reply, cmd))
                reply
            }
        }

        suspend fun read(): Reading {
            val capacity = Eflow.u32(request(Eflow.CMD_CAPACITY))
            val used = Eflow.u32(request(Eflow.CMD_USED))
            val pulse = Eflow.u32(request(Eflow.CMD_PULSE_UNIT))
            val battery = Eflow.u16(request(Eflow.CMD_BATTERY))
            return Reading(capacity, used, battery, Eflow.isLitres(pulse))
        }

        fun close() {
            gatt?.let {
                try {
                    it.disconnect()
                } finally {
                    it.close()
                }
            }
            gatt = null
        }
    }
}
