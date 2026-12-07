package com.craig.claudewatch

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("claude_watch", Context.MODE_PRIVATE)

    var apiKey: String
        get() = sp.getString("api_key", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.DEFAULT_API_KEY
        set(v) = sp.edit().putString("api_key", v.trim()).apply()

    var model: String
        get() = sp.getString("model", MODELS[1].id) ?: MODELS[1].id
        set(v) = sp.edit().putString("model", v).apply()

    var speak: Boolean
        get() = sp.getBoolean("speak", true)
        set(v) = sp.edit().putBoolean("speak", v).apply()

    var webSearch: Boolean
        get() = sp.getBoolean("web_search", true)
        set(v) = sp.edit().putBoolean("web_search", v).apply()

    companion object {
        data class Model(val id: String, val label: String)

        val MODELS = listOf(
            Model("claude-haiku-5-5", "Haiku 5.5 (fastest)"),
            Model("claude-sonnet-5-5", "Sonnet 5.5 (balanced)"),
            Model("claude-opus-5-5", "Opus 5.5 (smartest)"),
        )

        fun labelFor(id: String) = MODELS.firstOrNull { it.id == id }?.label ?: id
    }
}
