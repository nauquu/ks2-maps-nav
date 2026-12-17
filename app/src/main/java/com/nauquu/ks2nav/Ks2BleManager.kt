package com.nauquu.ks2nav

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

/**
 * Ket noi BLE toi Kieslect Ks2, ghi tuan tu vao 0x0AF6, nghe reply 0x0AF7.
 * Tu ket noi lai (autoConnect) khi rot. KS OS giu ket noi thi dong ho
 * khong quang ba va app nay khong noi duoc — phai buoc dung KS OS.
 */
@SuppressLint("MissingPermission")
class Ks2BleManager(private val context: Context) {

    companion object {
        // Ten BLE cua Ks2 co dang KS2_xxxx (xxxx = 4 hex cuoi cua MAC)
        fun isKs2(name: String?): Boolean =
            name != null && (name.startsWith("KS2_", true) || name.startsWith("Kieslect", true))
        val SERVICE: UUID = UUID.fromString("00000af0-0000-1000-8000-00805f9b34fb")
        val CHAR_WRITE: UUID = UUID.fromString("00000af6-0000-1000-8000-00805f9b34fb")
        val CHAR_NOTIFY: UUID = UUID.fromString("00000af7-0000-1000-8000-00805f9b34fb")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    enum class State { DISCONNECTED, CONNECTING, CONNECTED, READY }
    @Volatile var state: State = State.DISCONNECTED; private set
    var onStateChanged: ((State) -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private val queue = ConcurrentLinkedQueue<ByteArray>()
    @Volatile private var writing = false
    private val seq = AtomicInteger(1)
    @Volatile private var wantConnected = false
    private var scanning = false
    @Volatile private var lastAddress: String? = null

    fun nextSeq(): Int {
        var s = seq.getAndIncrement() and 0xFFFF
        if (s == 0) s = seq.getAndIncrement() and 0xFFFF
        return s
    }

    private fun setState(s: State) {
        state = s
        LogBus.add("BLE: $s")
        handler.post { onStateChanged?.invoke(s) }
    }

    fun connect() {
        wantConnected = true
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null || !adapter.isEnabled) {
            LogBus.add("Bluetooth dang tat")
            return
        }
        // Uu tien thiet bi Ks2 da bond (theo ten KS2_xxxx)
        val bonded = try { adapter.bondedDevices } catch (e: SecurityException) { emptySet() }
        val device = bonded.firstOrNull { isKs2(it.name) }
        if (device != null) {
            openGatt(device, autoConnect = false)
        } else {
            LogBus.add("Khong thay Ks2 trong danh sach bond, quet theo ten...")
            scan(adapter)
        }
    }

    fun disconnect() {
        wantConnected = false
        queue.clear(); writing = false
        try { gatt?.disconnect(); gatt?.close() } catch (_: Exception) {}
        gatt = null; writeChar = null
        setState(State.DISCONNECTED)
    }

    private fun scan(adapter: BluetoothAdapter) {
        if (scanning) return
        val scanner = adapter.bluetoothLeScanner ?: run {
            LogBus.add("Khong quet duoc BLE"); return
        }
        scanning = true
        setState(State.CONNECTING)
        scanner.startScan(object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.device.name ?: result.scanRecord?.deviceName
                if (isKs2(name)) {
                    try { scanner.stopScan(this) } catch (_: Exception) {}
                    scanning = false
                    openGatt(result.device, autoConnect = false)
                }
            }
            override fun onScanFailed(errorCode: Int) {
                scanning = false
                LogBus.add("Quet BLE loi $errorCode")
                setState(State.DISCONNECTED)
            }
        })
        handler.postDelayed({
            if (scanning) {
                scanning = false
                LogBus.add("Quet 20s khong thay Ks2 (KS OS dang giu ket noi?)")
                if (state == State.CONNECTING) setState(State.DISCONNECTED)
            }
        }, 20_000)
    }

    private fun openGatt(device: BluetoothDevice, autoConnect: Boolean) {
        lastAddress = device.address
        setState(State.CONNECTING)
        LogBus.add("Noi toi ${device.address} autoConnect=$autoConnect")
        gatt = device.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE)
    }

    /** Xep hang cac write cua mot goi logic, ghi tuan tu. */
    fun enqueue(writes: List<ByteArray>, label: String) {
        if (state != State.READY) {
            LogBus.add("Chua san sang, bo qua: $label")
            return
        }
        LogBus.add("Gui: $label (${writes.size} write)")
        queue.addAll(writes)
        pump()
    }

    fun sendCue(contact: String, text: String, repeats: Int = 1) {
        // Gui lap cach nhau 800ms de dong ho rung nhieu lan khi gan cho re
        for (i in 0 until repeats.coerceIn(1, 3)) {
            handler.postDelayed({
                enqueue(PacketBuilder.dynamicWrites(nextSeq(), contact, text), contact)
            }, i * 800L)
        }
    }

    private fun pump() {
        if (writing) return
        val next = queue.poll() ?: return
        val ch = writeChar ?: return
        val g = gatt ?: return
        writing = true
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(ch, next, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            ch.value = next
            @Suppress("DEPRECATION")
            ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            @Suppress("DEPRECATION")
            g.writeCharacteristic(ch)
        }
        if (!ok) {
            writing = false
            LogBus.add("writeCharacteristic that bai, thu lai sau 300ms")
            queue.add(next)
            handler.postDelayed({ pump() }, 300)
            return
        }
        // Watchdog: khong co callback thi mo khoa hang doi
        handler.postDelayed({
            if (writing) { writing = false; pump() }
        }, 2_000)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                setState(State.CONNECTED)
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                writeChar = null; writing = false; queue.clear()
                setState(State.DISCONNECTED)
                if (wantConnected) {
                    LogBus.add("Rot ket noi, thu noi lai sau 3s")
                    handler.postDelayed({
                        if (wantConnected && state == State.DISCONNECTED) {
                            try { g.close() } catch (_: Exception) {}
                            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE)
                                as BluetoothManager).adapter
                            val device = lastAddress?.let { adapter?.getRemoteDevice(it) }
                            if (device != null) openGatt(device, autoConnect = true)
                        }
                    }, 3_000)
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val svc = g.getService(SERVICE)
            val notify = svc?.getCharacteristic(CHAR_NOTIFY)
            writeChar = svc?.getCharacteristic(CHAR_WRITE)
            if (svc == null || notify == null || writeChar == null) {
                LogBus.add("Khong thay service 0x0AF0/0AF6/0AF7")
                return
            }
            g.setCharacteristicNotification(notify, true)
            val cccd = notify.getDescriptor(CCCD)
            if (cccd != null) {
                val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(cccd, value)
                else {
                    @Suppress("DEPRECATION") cccd.value = value
                    @Suppress("DEPRECATION") g.writeDescriptor(cccd)
                }
            } else {
                onReady()
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (d.uuid == CCCD) onReady()
        }

        private fun onReady() {
            setState(State.READY)
            // Bat tat ca loai thong bao moi lan ket noi cho chac
            enqueue(PacketBuilder.noticeStateAllOnWrites(nextSeq()), "notice-state bat tat ca")
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int
        ) {
            writing = false
            if (status != BluetoothGatt.GATT_SUCCESS) LogBus.add("Write loi status=$status")
            pump()
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            logNotify(ch.value)
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray
        ) = logNotify(value)

        private fun logNotify(value: ByteArray?) {
            if (value == null || value.isEmpty()) return
            // Chi log reply ngan (bang trang thai dai thi bo qua)
            if (value.size <= 24) LogBus.add("Reply 0AF7: ${PacketBuilder.hex(value)}")
        }
    }
}
