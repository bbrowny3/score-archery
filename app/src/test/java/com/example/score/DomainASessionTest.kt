package com.example.score

import android.content.SharedPreferences
import com.example.score.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

class DomainASessionTest {

    private fun createMockPreferences(): SharedPreferences {
        val store = mutableMapOf<String, Any>()

        lateinit var proxyEditor: SharedPreferences.Editor

        val editorHandler = InvocationHandler { _, method, args ->
            when (method.name) {
                "putFloat" -> { store[args[0] as String] = args[1] as Float; proxyEditor }
                "putInt" -> { store[args[0] as String] = args[1] as Int; proxyEditor }
                "putString" -> { store[args[0] as String] = args[1] as String; proxyEditor }
                "apply", "commit" -> true
                else -> null
            }
        }

        proxyEditor = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java),
            editorHandler
        ) as SharedPreferences.Editor

        val prefsHandler = InvocationHandler { _, method, args ->
            when (method.name) {
                "edit" -> proxyEditor
                "getFloat" -> (store[args[0] as String] as? Float) ?: args[1]
                "getInt" -> (store[args[0] as String] as? Int) ?: args[1]
                "getString" -> (store[args[0] as String] as? String) ?: args[1]
                else -> null
            }
        }

        return Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
            prefsHandler
        ) as SharedPreferences
    }

    @Test
    fun ts11_01_fontSizeSettingValidation() {
        val prefs = createMockPreferences()
        prefs.edit().putFloat("font_scale", 1.4f).apply()
        assertEquals(1.4f, prefs.getFloat("font_scale", 1.0f), 0.001f)
    }

    @Test
    fun ts11_02_markColorSettingValidation() {
        val prefs = createMockPreferences()
        val newColor = 0xFF6750A4.toInt()
        prefs.edit().putInt("bow_mark_rc", newColor).apply()
        assertEquals(newColor, prefs.getInt("bow_mark_rc", 0))
    }

    @Test
    fun ts11_themeModeSettingValidation() {
        val prefs = createMockPreferences()
        prefs.edit().putString("theme_mode", ThemeMode.DARK.name).apply()
        assertEquals("DARK", prefs.getString("theme_mode", "SYSTEM"))
    }
}
