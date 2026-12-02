package com.example.alwaysonclock

import android.content.Context
import android.content.SharedPreferences
import kotlin.reflect.KProperty

internal class BoolPref(private val key: String, private val def: Boolean) {
    operator fun getValue(t: Prefs, p: KProperty<*>): Boolean = t.sp.getBoolean(key, def)
    operator fun setValue(t: Prefs, p: KProperty<*>, v: Boolean) {
        t.sp.edit().putBoolean(key, v).apply()
    }
}

internal class IntPref(private val key: String, private val def: Int) {
    operator fun getValue(t: Prefs, p: KProperty<*>): Int = t.sp.getInt(key, def)
    operator fun setValue(t: Prefs, p: KProperty<*>, v: Int) {
        t.sp.edit().putInt(key, v).apply()
    }
}

internal class FloatPref(private val key: String, private val def: Float) {
    operator fun getValue(t: Prefs, p: KProperty<*>): Float = t.sp.getFloat(key, def)
    operator fun setValue(t: Prefs, p: KProperty<*>, v: Float) {
        t.sp.edit().putFloat(key, v).apply()
    }
}

internal class StrPref(private val key: String, private val def: String) {
    operator fun getValue(t: Prefs, p: KProperty<*>): String = t.sp.getString(key, def) ?: def
    operator fun setValue(t: Prefs, p: KProperty<*>, v: String) {
        t.sp.edit().putString(key, v).apply()
    }
}

/** 설정 저장소. 서비스가 SharedPreferences 변경을 감지해서 바로 반영한다. */
class Prefs(ctx: Context) {
    internal val sp: SharedPreferences =
        ctx.applicationContext.getSharedPreferences("clock", Context.MODE_PRIVATE)

    var enabled by BoolPref("enabled", false)      // 부팅 시 자동 시작 여부
    var h24 by BoolPref("h24", false)
    var seconds by BoolPref("seconds", false)
    var weekday by BoolPref("weekday", false)
    var showDate by BoolPref("showDate", true)
    var weather by BoolPref("weather", true)
    var autoLoc by BoolPref("autoLoc", false)

    var scale by IntPref("scale", 100)             // 전체 크기 %
    var opacity by IntPref("opacity", 90)          // 배경 투명도 %
    var radius by IntPref("radius", 12)            // 모서리 dp
    var fgColor by IntPref("fgColor", 0xFFFFFFFF.toInt())
    var bgColor by IntPref("bgColor", 0xFF1E2227.toInt())

    var lat by FloatPref("lat", 37.42f)            // 기본: 성남
    var lon by FloatPref("lon", 127.127f)
    var autoLat by FloatPref("autoLat", 0f)
    var autoLon by FloatPref("autoLon", 0f)
    var autoPlace by StrPref("autoPlace", "")

    var x by IntPref("x", 60)
    var y by IntPref("y", 120)
}
