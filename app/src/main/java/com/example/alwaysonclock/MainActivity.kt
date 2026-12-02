package com.example.alwaysonclock

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** 설정 화면 (권한 허용, 시작/중지, 표시 옵션) */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var toggleBtn: Button
    private lateinit var root: LinearLayout
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val match = ViewGroup.LayoutParams.MATCH_PARENT

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        buildUi()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val granted = Settings.canDrawOverlays(this)
        status.text = if (granted) "상태: 다른 앱 위에 표시 권한 허용됨" else
            "상태: 권한 필요 - 아래 1번 버튼을 눌러 '다른 앱 위에 표시'를 허용하세요"
        toggleBtn.text = if (prefs.enabled) "시계 중지" else "시계 시작"
    }

    private fun title(text: String, size: Float = 16f): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setPadding(0, dp(14), 0, dp(4))
        t.setTextColor(Color.BLACK)
        root.addView(t, LinearLayout.LayoutParams(match, wrap))
        return t
    }

    private fun button(text: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.setOnClickListener { onClick() }
        root.addView(b, LinearLayout.LayoutParams(match, wrap))
        return b
    }

    private fun switchRow(label: String, get: () -> Boolean, set: (Boolean) -> Unit) {
        val s = Switch(this)
        s.text = label
        s.textSize = 16f
        s.isChecked = get()
        s.setOnCheckedChangeListener { _, v -> set(v) }
        s.setPadding(0, dp(8), 0, dp(8))
        root.addView(s, LinearLayout.LayoutParams(match, wrap))
    }

    private fun seekRow(label: String, min: Int, max: Int, suffix: String,
                        get: () -> Int, set: (Int) -> Unit) {
        val tv = TextView(this)
        tv.textSize = 16f
        tv.setTextColor(Color.BLACK)
        tv.text = "$label: ${get()}$suffix"
        tv.setPadding(0, dp(10), 0, 0)
        root.addView(tv, LinearLayout.LayoutParams(match, wrap))
        val sb = SeekBar(this)
        sb.max = max - min
        sb.progress = get() - min
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, progress: Int, fromUser: Boolean) {
                val v = progress + min
                tv.text = "$label: $v$suffix"
                if (fromUser) set(v)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        root.addView(sb, LinearLayout.LayoutParams(match, wrap))
    }

    private fun textField(hint: String, value: String, numeric: Boolean = false): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setText(value)
        e.setSingleLine(true)
        if (numeric) {
            e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or
                InputType.TYPE_NUMBER_FLAG_SIGNED
        }
        root.addView(e, LinearLayout.LayoutParams(match, wrap))
        return e
    }

    private fun hex(c: Int): String = String.format("#%06X", c and 0xFFFFFF)

    private fun buildUi() {
        val scroll = ScrollView(this)
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(24), dp(20), dp(24), dp(40))
        scroll.addView(root, ViewGroup.LayoutParams(match, wrap))
        setContentView(scroll)

        title("항상 위 시계", 26f)
        status = title("", 14f)

        button("1. 다른 앱 위에 표시 권한 허용") {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
        button("2. 배터리 최적화 제외 (시계가 꺼지지 않게)") {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        toggleBtn = button("시계 시작") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "먼저 1번 권한을 허용해 주세요", Toast.LENGTH_LONG).show()
            } else if (prefs.enabled) {
                stopService(Intent(this, ClockService::class.java))
                prefs.enabled = false
            } else {
                startForegroundService(Intent(this, ClockService::class.java))
                prefs.enabled = true
            }
            refreshStatus()
        }

        title("표시")
        switchRow("24시간제", { prefs.h24 }, { prefs.h24 = it })
        switchRow("초 표시", { prefs.seconds }, { prefs.seconds = it })
        switchRow("날짜 표시", { prefs.showDate }, { prefs.showDate = it })
        switchRow("요일 표시", { prefs.weekday }, { prefs.weekday = it })
        switchRow("날씨 표시", { prefs.weather }, { prefs.weather = it })

        title("모양")
        seekRow("전체 크기", 30, 300, "%", { prefs.scale }, { prefs.scale = it })
        seekRow("배경 투명도", 0, 100, "%", { prefs.opacity }, { prefs.opacity = it })
        seekRow("모서리 둥글기", 0, 60, "dp", { prefs.radius }, { prefs.radius = it })

        title("색 (예: #FFFFFF)")
        val fg = textField("글자색", hex(prefs.fgColor))
        val bg = textField("배경색", hex(prefs.bgColor))

        title("날씨 위치")
        switchRow("위치 자동 감지 (인터넷 IP 기반, 도시 단위)", { prefs.autoLoc }, { prefs.autoLoc = it })
        val lat = textField("위도 (수동)", prefs.lat.toString(), true)
        val lon = textField("경도 (수동)", prefs.lon.toString(), true)

        button("색 / 위치 적용") {
            try {
                prefs.fgColor = Color.parseColor(fg.text.toString().trim())
                prefs.bgColor = Color.parseColor(bg.text.toString().trim())
                val la = lat.text.toString().toFloat()
                val lo = lon.text.toString().toFloat()
                if (la < -90f || la > 90f || lo < -180f || lo > 180f) {
                    throw IllegalArgumentException("range")
                }
                prefs.lat = la
                prefs.lon = lo
                Toast.makeText(this, "적용했습니다", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "색(#RRGGBB) 또는 위도/경도 값이 올바르지 않습니다", Toast.LENGTH_LONG).show()
            }
        }

        title("사용 방법", 16f)
        val help = TextView(this)
        help.text = "• 시계를 손가락으로 끌어서 옮깁니다.\n" +
            "• 시계를 두 번 탭하면 이 설정 화면이 열립니다.\n" +
            "• 알림의 '중지'를 누르면 시계가 꺼집니다.\n" +
            "• 태블릿을 다시 켜면 이전에 켜 둔 경우 자동으로 시작됩니다."
        help.setTextColor(Color.DKGRAY)
        root.addView(help, LinearLayout.LayoutParams(match, wrap))
    }
}
