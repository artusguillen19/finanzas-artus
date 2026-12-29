package com.artus.finanzas

import android.content.Context
import org.json.JSONArray

data class OptionItem(val id: String, val name: String) {
    override fun toString(): String = name
}

object Prefs {
    private const val PREF_NAME = "finanzas_artus_prefs"
    private const val KEY_BASE_URL = "base_url"
    private const val KEY_PIN = "app_pin"
    private const val KEY_MONTHS = "cached_months"
    private const val KEY_CATEGORIES = "cached_categories"

    const val DEFAULT_BASE_URL = "https://finanzas-artus.vercel.app"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getBaseUrl(ctx: Context): String =
        (sp(ctx).getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL)
            .trim()
            .trimEnd('/')

    fun setBaseUrl(ctx: Context, url: String) {
        val clean = url.trim().trimEnd('/').ifEmpty { DEFAULT_BASE_URL }
        sp(ctx).edit().putString(KEY_BASE_URL, clean).apply()
    }

    fun getPin(ctx: Context): String = sp(ctx).getString(KEY_PIN, "") ?: ""

    fun setPin(ctx: Context, pin: String) {
        sp(ctx).edit().putString(KEY_PIN, pin.trim()).apply()
    }

    fun saveOptions(ctx: Context, months: List<OptionItem>, categories: List<OptionItem>) {
        sp(ctx).edit()
            .putString(KEY_MONTHS, toJson(months))
            .putString(KEY_CATEGORIES, toJson(categories))
            .apply()
    }

    fun getMonths(ctx: Context): List<OptionItem> =
        fromJson(sp(ctx).getString(KEY_MONTHS, null))

    fun getCategories(ctx: Context): List<OptionItem> =
        fromJson(sp(ctx).getString(KEY_CATEGORIES, null))

    private fun toJson(items: List<OptionItem>): String {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                org.json.JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
            )
        }
        return arr.toString()
    }

    private fun fromJson(raw: String?): List<OptionItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<OptionItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(OptionItem(obj.getString("id"), obj.getString("name")))
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
}
