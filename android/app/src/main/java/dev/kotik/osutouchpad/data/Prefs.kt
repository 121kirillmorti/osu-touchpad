package dev.kotik.osutouchpad.data

import android.content.Context

/**
 * Настройки пульта. Всё локально, ничего никуда не уходит.
 */
class Prefs(context: Context) {

    private val sp = context.applicationContext.getSharedPreferences("osu_pad", Context.MODE_PRIVATE)

    /** Адрес ПК в виде "192.168.0.16:8765" или "127.0.0.1:8765". */
    var address: String
        get() = sp.getString("address", "") ?: ""
        set(value) = sp.edit().putString("address", value.trim()).apply()

    var swapped: Boolean
        get() = sp.getBoolean("swapped", false)
        set(value) = sp.edit().putBoolean("swapped", value).apply()

    var haptics: Boolean
        get() = sp.getBoolean("haptics", true)
        set(value) = sp.edit().putBoolean("haptics", value).apply()

    var counter: Boolean
        get() = sp.getBoolean("counter", true)
        set(value) = sp.edit().putBoolean("counter", value).apply()

    var amoled: Boolean
        get() = sp.getBoolean("amoled", false)
        set(value) = sp.edit().putBoolean("amoled", value).apply()

    var holdMode: HoldMode
        get() = HoldMode.from(sp.getString("hold_mode", null))
        set(value) = sp.edit().putString("hold_mode", value.name).apply()
}
