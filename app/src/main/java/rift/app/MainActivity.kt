package rift.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                @Suppress("DEPRECATION")
                val maxMode = windowManager.defaultDisplay?.supportedModes?.maxByOrNull { it.refreshRate }
                if (maxMode != null) {
                    window.attributes = window.attributes.apply { preferredDisplayModeId = maxMode.modeId }
                }
            } catch (e: Exception) {}
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(0xFF080612.toInt())
        }

        val title = TextView(this).apply {
            text = "DIMENSIONAL RIFT // 144Hz"
            textSize = 20f
            setTextColor(0xFF00F0FF.toInt())
            setPadding(0, 0, 0, 32)
        }

        val btnStart = Button(this).apply {
            text = "Активировать разлом на экране"
            textSize = 15f
            setOnClickListener { checkAndStart() }
        }

        val btnStop = Button(this).apply {
            text = "Закрыть портал"
            textSize = 14f
            setOnClickListener { stopService(Intent(this@MainActivity, RiftService::class.java)) }
        }

        val btnTheme = Button(this).apply {
            text = "Измерение (Космос / Бездна / Матрица)"
            textSize = 13f
            setOnClickListener { RiftService.instance?.nextTheme() }
        }

        val btnPin = Button(this).apply {
            text = "Режим: По тапу / Постоянный портал"
            textSize = 13f
            setOnClickListener { RiftService.instance?.togglePin() }
        }

        layout.addView(title)
        layout.addView(btnStart)
        layout.addView(btnStop)
        layout.addView(btnTheme)
        layout.addView(btnPin)
        setContentView(layout)
    }

    private fun checkAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Разреши показ поверх других окон!", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val i = Intent(this, RiftService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
        moveTaskToBack(true)
    }
} class RiftService : Service(), SensorEventListener {
    private lateinit var wm: WindowManager
    private lateinit var web: WebView
    private lateinit var touchSensor: View
    private lateinit var sensorManager: SensorManager

    companion object {
        var instance: RiftService? = null
    }

    fun nextTheme() {
        if (::web.isInitialized) web.evaluateJavascript("window.nextTheme && window.nextTheme()", null)
    }

    fun togglePin() {
        if (::web.isInitialized) web.evaluateJavascript("window.togglePin && window.togglePin()", null)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP_RIFT") {
            stopSelf()
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER && ::web.isInitialized) {
            val tx = event.values[0]
            val ty = event.values[1]
            web.evaluateJavascript("window.setTilt && window.setTilt($tx, $ty)", null)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onCreate() {
        super.onCreate()
        instance = this
        val chId = "rift_ch"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(chId, "Dimensional Rift", NotificationManager.IMPORTANCE_LOW)
            )
        }

        val stopIntent = Intent(this, RiftService::class.java).apply { action = "STOP_RIFT" }
        val stopPending = PendingIntent.getService(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        startForeground(
            8,
            NotificationCompat.Builder(this, chId)
                .setContentTitle("Квантовый разлом активен")
                .setContentText("Нажми СТОП, чтобы закрыть")
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "СТОП", stopPending)
                .build()
        )

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val webParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            flag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    @Suppress("DEPRECATION")
                    val maxMode = wm.defaultDisplay?.supportedModes?.maxByOrNull { it.refreshRate }
                    if (maxMode != null) preferredDisplayModeId = maxMode.modeId
                } catch (e: Exception) {}
            }
        }

        web = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            webViewClient = WebViewClient()
            loadUrl("file:///android_asset/index.html")
        }

        val sensorParams = WindowManager.LayoutParams(
            1, 1, flag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }

        touchSensor = View(this).apply {
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_OUTSIDE) {
                    web.evaluateJavascript("window.onTap && window.onTap(${e.rawX}, ${e.rawY})", null)
                }
                false
            }
        }

        wm.addView(web, webParams)
        wm.addView(touchSensor, sensorParams)
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        if (::web.isInitialized) { wm.removeView(web); web.destroy() }
        if (::touchSensor.isInitialized) wm.removeView(touchSensor)
    }
}
