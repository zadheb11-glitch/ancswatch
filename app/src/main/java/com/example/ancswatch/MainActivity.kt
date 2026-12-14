package com.example.ancswatch

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private lateinit var status: TextView

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.all { it }) startAncs()
        else status.text = "Нужны разрешения Bluetooth и уведомлений"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = TextView(this).apply {
            text = "ANCS Watch\nНажмите «Старт»"
            gravity = Gravity.CENTER
            textSize = 14f
        }
        val start = Button(this).apply {
            text = "Старт"
            setOnClickListener { permLauncher.launch(requiredPermissions()) }
        }
        val stop = Button(this).apply {
            text = "Стоп"
            setOnClickListener {
                stopService(Intent(this@MainActivity, AncsService::class.java))
                status.text = "Остановлено"
            }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            addView(status); addView(start); addView(stop)
        })
    }

    private fun requiredPermissions() = arrayOf(
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.POST_NOTIFICATIONS,
        Manifest.permission.ACCESS_FINE_LOCATION
    )

    private fun startAncs() {
        ContextCompat.startForegroundService(this, Intent(this, AncsService::class.java))
        status.text = "Служба запущена.\nПроверьте, что на iPhone включено «Показывать уведомления» для часов."
    }
}
