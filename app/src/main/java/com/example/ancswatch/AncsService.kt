package com.example.ancswatch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.*
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.os.ParcelUuid
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream
import java.util.UUID

@Suppress("MissingPermission", "DEPRECATION")
class AncsService : Service() {

    companion object {
        val ANCS_SERVICE: UUID = UUID.fromString("7905F431-B5CE-4E99-A40F-4B1E122D00D0")
        val NOTIF_SOURCE: UUID = UUID.fromString("9FBF120D-6301-42D9-8C58-25E699A21DBD")
        val CONTROL_POINT: UUID = UUID.fromString("69D1D8F3-45E1-49A8-9821-9BBDFDAAD9D9")
        val DATA_SOURCE: UUID = UUID.fromString("22EAC6E9-24D6-4BB5-BE44-B36ACE7C7BFB")
        val CCC: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
        const val CHANNEL_FG = "ancs_fg"
        const val CHANNEL_MSG = "ancs_msg"
        const val RECONNECT_DELAY_MS = 5000L
    }

    private var gatt: BluetoothGatt? = null
    private var nextId = 1000
    private val buffer = ByteArrayOutputStream()
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    // Очередь запросов: чтобы одновременно шёл только один запрос атрибутов
    private val pendingUids = ArrayDeque<ByteArray>()
    private var requestInFlight = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_FG, "Связь с iPhone", NotificationManager.IMPORTANCE_MIN))
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MSG, "Сообщения", NotificationManager.IMPORTANCE_HIGH))
        val n = NotificationCompat.Builder(this, CHANNEL_FG)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Связь с iPhone активна")
            .setOngoing(true)
            .build()
        startForeground(1, n)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        running = true
        connect()
        return START_STICKY
    }

    private var gattServer: BluetoothGattServer? = null
    private var advertising = false

    private val advCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) { advertising = true }
        override fun onStartFailure(errorCode: Int) {
            advertising = false
            handler.postDelayed({ startAdvertising() }, RECONNECT_DELAY_MS)
        }
    }

    private val serverCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                if (device.bondState == BluetoothDevice.BOND_NONE) device.createBond()
                handler.postDelayed({
                    gatt?.close()
                    gatt = device.connectGatt(this@AncsService, false, callback, BluetoothDevice.TRANSPORT_LE)
                }, 1000)
            }
        }
    }

    // Часы рекламируют ANCS Service Solicitation, и iPhone сам подключается к ним
    private fun startAdvertising() {
        if (!running) return
        val adapter = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return
        val adv = adapter.bluetoothLeAdvertiser ?: return
        if (gattServer == null) {
            gattServer = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager)
                .openGattServer(this, serverCallback)
        }
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .addServiceSolicitationUuid(ParcelUuid(ANCS_SERVICE))
            .setIncludeDeviceName(false)
            .build()
        val scanResp = AdvertiseData.Builder().setIncludeDeviceName(true).build()
        adv.stopAdvertising(advCallback)
        adv.startAdvertising(settings, data, scanResp, advCallback)
    }

    private fun connect() = startAdvertising()

    private fun enableNotify(g: BluetoothGatt, uuid: UUID) {
        val ch = g.getService(ANCS_SERVICE)?.getCharacteristic(uuid) ?: return
        g.setCharacteristicNotification(ch, true)
        val d = ch.getDescriptor(CCC) ?: return
        d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        g.writeDescriptor(d)
    }

    private val callback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                pendingUids.clear(); requestInFlight = false; buffer.reset()
                g.close()
                handler.postDelayed({ connect() }, RECONNECT_DELAY_MS)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g.getService(ANCS_SERVICE) == null) {
                // ANCS не найден: на iPhone не разрешены уведомления для этих часов
                handler.postDelayed({ g.disconnect() }, RECONNECT_DELAY_MS)
                return
            }
            // Сначала Data Source, потом Notification Source
            enableNotify(g, DATA_SOURCE)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (d.characteristic.uuid == DATA_SOURCE) enableNotify(g, NOTIF_SOURCE)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            val v = c.value ?: return
            when (c.uuid) {
                NOTIF_SOURCE -> {
                    if (v.size < 8) return
                    val eventId = v[0].toInt()
                    val flags = v[1].toInt()
                    val preExisting = (flags and 0x04) != 0
                    if (eventId != 0 || preExisting) return   // только новые
                    pendingUids.addLast(v.copyOfRange(4, 8))
                    pump(g)
                }
                DATA_SOURCE -> {
                    buffer.write(v)
                    tryParse(g)
                }
            }
        }
    }

    private fun pump(g: BluetoothGatt) {
        if (requestInFlight) return
        val uid = pendingUids.removeFirstOrNull() ?: return
        val cp = g.getService(ANCS_SERVICE)?.getCharacteristic(CONTROL_POINT) ?: return
        val cmd = byteArrayOf(0x00) + uid + byteArrayOf(
            0x00,                       // идентификатор приложения
            0x01, 0x40, 0x00,           // заголовок, максимум 64
            0x03, 0x00, 0x01            // сообщение, максимум 256
        )
        buffer.reset()
        requestInFlight = true
        cp.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        cp.value = cmd
        g.writeCharacteristic(cp)
    }

    private fun tryParse(g: BluetoothGatt) {
        val b = buffer.toByteArray()
        if (b.size < 5) return
        var pos = 5
        var app = ""; var title = ""; var msg = ""
        var found = 0
        while (pos + 3 <= b.size && found < 3) {
            val id = b[pos].toInt() and 0xFF
            val len = (b[pos + 1].toInt() and 0xFF) or ((b[pos + 2].toInt() and 0xFF) shl 8)
            if (pos + 3 + len > b.size) return   // данные ещё не пришли полностью
            val s = String(b, pos + 3, len, Charsets.UTF_8)
            when (id) { 0 -> app = s; 1 -> title = s; 3 -> msg = s }
            pos += 3 + len
            found++
        }
        if (found < 3) return
        buffer.reset()
        requestInFlight = false
        showNotification(app, title, msg)
        pump(g)
    }

    private fun showNotification(app: String, title: String, msg: String) {
        val n = NotificationCompat.Builder(this, CHANNEL_MSG)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title.ifEmpty { app })
            .setContentText(msg)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .setSubText(app)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(nextId++, n)
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        gatt?.close(); gatt = null
        gattServer?.close(); gattServer = null
        super.onDestroy()
    }
}
