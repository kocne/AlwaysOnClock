package com.example.alwaysonclock

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar
import java.util.Locale

/** 화면에 떠 있는 시계: [시간][날씨 / AM·PM] + 날짜 */
class ClockView(ctx: Context, private val p: Prefs) : LinearLayout(ctx) {
    private val timeTv = TextView(ctx)
    private val ampmTv = TextView(ctx)
    private val weatherTv = TextView(ctx)
    private val dateTv = TextView(ctx)
    private val right = LinearLayout(ctx)
    private val density = ctx.resources.displayMetrics.density
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val match = ViewGroup.LayoutParams.MATCH_PARENT

    init {
        this.orientation = LinearLayout.VERTICAL
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL

        right.orientation = LinearLayout.VERTICAL
        right.addView(weatherTv, LinearLayout.LayoutParams(wrap, wrap))
        // 날씨는 위, AM/PM 은 아래로 밀어냄
        right.addView(View(ctx), LinearLayout.LayoutParams(1, 0, 1f))
        right.addView(ampmTv, LinearLayout.LayoutParams(wrap, wrap))

        row.addView(timeTv, LinearLayout.LayoutParams(wrap, wrap))
        row.addView(right, LinearLayout.LayoutParams(wrap, match))

        this.addView(row, LinearLayout.LayoutParams(wrap, wrap))
        this.addView(dateTv, LinearLayout.LayoutParams(wrap, wrap))

        for (tv in listOf(timeTv, ampmTv, weatherTv, dateTv)) {
            tv.includeFontPadding = false
        }
        dateTv.gravity = Gravity.CENTER_HORIZONTAL
        applyStyle()
    }

    /** 설정(크기/색/투명도/모서리 등) 반영 */
    fun applyStyle() {
        val k = p.scale / 100f
        timeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f * k)
        ampmTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * k)     // 시간의 1/4
        weatherTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * k)
        dateTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * k)
        for (tv in listOf(timeTv, ampmTv, weatherTv, dateTv)) tv.setTextColor(p.fgColor)

        val alpha = (p.opacity.coerceIn(0, 100) * 255) / 100
        val bg = GradientDrawable()
        bg.setColor(Color.argb(alpha, Color.red(p.bgColor), Color.green(p.bgColor), Color.blue(p.bgColor)))
        bg.cornerRadius = p.radius * density * k
        this.background = bg

        val padH = (18 * density * k).toInt()
        val padV = (10 * density * k).toInt()
        this.setPadding(padH, padV, padH, padV)

        val rp = right.layoutParams as LinearLayout.LayoutParams
        rp.leftMargin = (10 * density * k).toInt()
        right.layoutParams = rp
        val dp = dateTv.layoutParams as LinearLayout.LayoutParams
        dp.topMargin = (6 * density * k).toInt()
        dateTv.layoutParams = dp

        dateTv.visibility = if (p.showDate) View.VISIBLE else View.GONE
        weatherTv.visibility = if (p.weather) View.VISIBLE else View.GONE
    }

    /** 0.25초마다 호출. 바뀐 글자만 갱신 */
    fun update(now: Calendar, weatherLabel: String) {
        val h = now.get(Calendar.HOUR_OF_DAY)
        val m = now.get(Calendar.MINUTE)
        val s = now.get(Calendar.SECOND)
        val sec = if (p.seconds) String.format(Locale.US, ":%02d", s) else ""
        val t: String
        val ap: String
        if (p.h24) {
            t = String.format(Locale.US, "%02d:%02d", h, m) + sec
            ap = ""
        } else {
            val hh = if (h % 12 == 0) 12 else h % 12
            t = String.format(Locale.US, "%d:%02d", hh, m) + sec
            ap = if (h < 12) "AM" else "PM"
        }
        var d = String.format(Locale.US, "%02d. %02d. %02d.",
            now.get(Calendar.YEAR) % 100, now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
        if (p.weekday) {
            val names = arrayOf("일", "월", "화", "수", "목", "금", "토")
            d += " (" + names[now.get(Calendar.DAY_OF_WEEK) - 1] + ")"
        }
        setIfChanged(timeTv, t)
        setIfChanged(ampmTv, ap)
        setIfChanged(dateTv, d)
        setIfChanged(weatherTv, weatherLabel)
        ampmTv.visibility = if (ap.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun setIfChanged(tv: TextView, text: String) {
        if (tv.text.toString() != text) tv.text = text
    }
}
