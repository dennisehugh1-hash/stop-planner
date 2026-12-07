package com.gridrestore.app.data

import android.content.Context
import com.gridrestore.app.domain.AppSettings
import com.gridrestore.app.domain.DefaultNavApp

class PreferencesStore(context: Context) {
    private val sp = context.getSharedPreferences("grid_restore_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        defaultNavApp = runCatching {
            DefaultNavApp.valueOf(sp.getString("nav", DefaultNavApp.AMAP.name)!!)
        }.getOrDefault(DefaultNavApp.AMAP),
        avoidCongestion = sp.getBoolean("avoid", false),
        enableFaultSeverityWeight = sp.getBoolean("w_fault", false),
        enableCustomerPriorityWeight = sp.getBoolean("w_customer", false),
        amapWebKey = sp.getString("amap_key", "") ?: "",
        returnToStart = sp.getBoolean("return", false),
    )

    fun save(s: AppSettings) {
        sp.edit()
            .putString("nav", s.defaultNavApp.name)
            .putBoolean("avoid", s.avoidCongestion)
            .putBoolean("w_fault", s.enableFaultSeverityWeight)
            .putBoolean("w_customer", s.enableCustomerPriorityWeight)
            .putString("amap_key", s.amapWebKey)
            .putBoolean("return", s.returnToStart)
            .apply()
    }
}
