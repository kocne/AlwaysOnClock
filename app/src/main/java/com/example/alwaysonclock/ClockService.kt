package com.example.alwaysonclock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

/** 항상 위 시계를 그리는 포그라운드 서비스 (다른 앱 위에 표시) */
class ClockService : Service() {

    private data class Weather(val temp: Int, val code: Int)

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private lateinit var lp: WindowManager.LayoutParams
    private var clockView: ClockView? = null
    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var weather: Weather? = null
    @Volatile private var weatherOkAt = 0L
    @Volatile private var fetching = false
    @Volatile private var locAt = 0L

    private var dragStartX = 0f
    private var dragStartY = 0f
    private var winStartX = 0
    private var winStartY = 0

    private val tick = object : Runnable {
        override fun run() {
            refreshView()
            handler.postDelayed(this, 250)
        }
    }
    private val weatherTick = Runnable { fetchWeather() }

    private val ignoredKeys = setOf("x", "y", "autoLat", "autoLon", "autoPlace", "enabled")
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key in ignoredKeys) return@OnSharedPreferenceChangeListener
        handler.post {
            clockView?.applyStyle()
            if (key == "autoLoc") locAt = 0L
            if (key == "lat" || key == "lon" || key == "weather" || key == "autoLoc") fetchWeather()
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs.sp.registerOnSharedPreferenceChangeListener(prefListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.enabled = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!Settings.canDrawOverlays(this)) {      // 권한이 없으면 표시할 수 없음
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        prefs.enabled = true
        if (clockView == null) {
            showOverlay()
            handler.post(tick)
            fetchWeather()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        prefs.sp.unregisterOnSharedPreferenceChangeListener(prefListener)
        clockView?.let {
            try { wm.removeView(it) } catch (_: Exception) { }
        }
        clockView = null
        super.onDestroy()
    }

    // ---------- 알림 (포그라운드 서비스 필수) ----------
    private fun startInForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "항상 위 시계", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, ClockService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val action = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "중지", stop
        ).build()
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle("항상 위 시계 실행 중")
            .setContentText("눌러서 설정 열기")
            .setContentIntent(open)
            .addAction(action)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTI_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTI_ID, n)
        }
    }

    // ---------- 오버레이 ----------
    private fun showOverlay() {
        val view = ClockView(this, prefs)
        lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = prefs.x
        lp.y = prefs.y

        // 두 번 탭: 설정 화면 열기
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onDoubleTap(e: MotionEvent): Boolean {
                val i = Intent(this@ClockService, MainActivity::class.java)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
                return true
            }
        })
        // 드래그로 이동, 놓으면 위치 저장
        view.setOnTouchListener { v, ev ->
            detector.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartX = ev.rawX
                    dragStartY = ev.rawY
                    winStartX = lp.x
                    winStartY = lp.y
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = winStartX + (ev.rawX - dragStartX).toInt()
                    lp.y = winStartY + (ev.rawY - dragStartY).toInt()
                    wm.updateViewLayout(v, lp)
                }
                MotionEvent.ACTION_UP -> {
                    prefs.x = lp.x
                    prefs.y = lp.y
                }
            }
            true
        }
        wm.addView(view, lp)
        clockView = view
    }

    private fun refreshView() {
        val label = weatherLabel()
        clockView?.update(Calendar.getInstance(), label)
    }

    // ---------- 날씨 (Open-Meteo, 키 불필요) ----------
    private fun weatherLabel(): String {
        val w = weather ?: return ""
        val stale = System.currentTimeMillis() - weatherOkAt > 40 * 60 * 1000L
        return emoji(w.code) + " " + w.temp + "°C" + (if (stale) "?" else "")
    }

    private fun emoji(code: Int): String = when (code) {
        0 -> "☀"
        1, 2 -> "⛅"
        3 -> "☁"
        45, 48 -> "🌫"
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> "🌧"
        71, 73, 75, 77, 85, 86 -> "❄"
        95, 96, 99 -> "⛈"
        else -> "☁"
    }

    private fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "alwayson-clock-android/1.0")
        try {
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun fetchWeather() {
        if (!prefs.weather || fetching) return
        fetching = true
        Thread {
            var ok = false
            try {
                var lat = prefs.lat.toDouble()
                var lon = prefs.lon.toDouble()
                if (prefs.autoLoc) {
                    if (prefs.autoPlace.isNotEmpty()) {
                        lat = prefs.autoLat.toDouble()
                        lon = prefs.autoLon.toDouble()
                    }
                    if (System.currentTimeMillis() - locAt > 30 * 60 * 1000L) {
                        try {
                            val j = JSONObject(httpGet("https://ipwho.is/"))
                            if (j.optBoolean("success", true)) {
                                lat = j.getDouble("latitude")
                                lon = j.getDouble("longitude")
                                prefs.autoLat = lat.toFloat()
                                prefs.autoLon = lon.toFloat()
                                prefs.autoPlace = j.optString("city", "").ifEmpty { "자동" }
                                locAt = System.currentTimeMillis()
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
                val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,weather_code&timezone=auto"
                val cur = JSONObject(httpGet(url)).getJSONObject("current")
                weather = Weather(
                    Math.round(cur.getDouble("temperature_2m")).toInt(),
                    cur.getInt("weather_code")
                )
                weatherOkAt = System.currentTimeMillis()
                ok = true
            } catch (_: Exception) {
            }
            handler.post {
                fetching = false
                handler.removeCallbacks(weatherTick)
                handler.postDelayed(weatherTick, if (ok) 10 * 60 * 1000L else 30 * 1000L)
            }
        }.start()
    }

    companion object {
        const val ACTION_STOP = "com.example.alwaysonclock.STOP"
        private const val CHANNEL = "clock"
        private const val NOTI_ID = 1
    }
}
