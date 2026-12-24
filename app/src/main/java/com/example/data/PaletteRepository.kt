package com.example.data

import android.content.Context
import com.example.model.DefaultPalette
import com.example.model.SavedPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Persists user-created palettes locally in palettes.json alongside built-in starter palettes.
 */
class PaletteRepository(private val context: Context) {

    private val file: File
        get() = File(context.filesDir, "palettes.json")

    fun builtInPalettes(): List<SavedPalette> = listOf(
        SavedPalette(
            id = "builtin_default",
            name = "PixTrace 32",
            colors = DefaultPalette.swatches,
            builtIn = true
        ),
        SavedPalette(
            id = "builtin_retro16",
            name = "Retro 16",
            colors = listOf(
                0xFF140C1C.toInt(), 0xFF442434.toInt(), 0xFF30346D.toInt(), 0xFF4E4A4E.toInt(),
                0xFF854C30.toInt(), 0xFF346524.toInt(), 0xFFD04648.toInt(), 0xFF757161.toInt(),
                0xFF597DCE.toInt(), 0xFFD27D2C.toInt(), 0xFF8595A1.toInt(), 0xFF6DAA2C.toInt(),
                0xFFD2AA99.toInt(), 0xFF6DC2CA.toInt(), 0xFFDAD45E.toInt(), 0xFFDEEED6.toInt()
            ),
            builtIn = true
        ),
        SavedPalette(
            id = "builtin_pastel",
            name = "Pastel Soft",
            colors = listOf(
                0xFF2D2A32.toInt(), 0xFF5B5566.toInt(), 0xFFFAF3DD.toInt(), 0xFFFFFFFF.toInt(),
                0xFFFFB5A7.toInt(), 0xFFFCD5CE.toInt(), 0xFFF8EDEB.toInt(), 0xFFF9DCC4.toInt(),
                0xFFFEC89A.toInt(), 0xFFB8F2E6.toInt(), 0xFFAED9E0.toInt(), 0xFFA2D2FF.toInt(),
                0xFFCDB4DB.toInt(), 0xFFFFC8DD.toInt(), 0xFFCDEAC0.toInt(), 0xFFFFF1A8.toInt()
            ),
            builtIn = true
        ),
        SavedPalette(
            id = "builtin_gameboy",
            name = "Handheld 4",
            colors = listOf(
                0xFF0F380F.toInt(),
                0xFF306230.toInt(),
                0xFF8BAC0F.toInt(),
                0xFF9BBC0F.toInt()
            ),
            builtIn = true
        )
    )

    suspend fun loadAllPalettes(): List<SavedPalette> = withContext(Dispatchers.IO) {
        val custom = readCustomPalettes()
        builtInPalettes() + custom
    }

    suspend fun saveCustomPalettes(palettes: List<SavedPalette>) = withContext(Dispatchers.IO) {
        writeCustomPalettes(palettes.filterNot { it.builtIn })
    }

    suspend fun createCustomPalette(name: String, colors: List<Int>): SavedPalette {
        val cleaned = name.trim().ifEmpty { "My Palette" }
        val palette = SavedPalette(
            id = "user_${UUID.randomUUID().toString().take(8)}",
            name = cleaned,
            colors = colors.distinct(),
            builtIn = false
        )
        return palette
    }

    private fun readCustomPalettes(): List<SavedPalette> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            val result = ArrayList<SavedPalette>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = obj.optString("name", "Custom Palette")
                val colorsArr = obj.optJSONArray("colors") ?: JSONArray()
                val colors = ArrayList<Int>(colorsArr.length())
                for (j in 0 until colorsArr.length()) {
                    colors.add(colorsArr.optLong(j).toInt())
                }
                result.add(SavedPalette(id = id, name = name, colors = colors, builtIn = false))
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun writeCustomPalettes(customPalettes: List<SavedPalette>) {
        runCatching {
            val arr = JSONArray()
            customPalettes.forEach { pal ->
                val colorsArr = JSONArray()
                pal.colors.forEach { colorsArr.put(it.toLong() and 0xFFFFFFFFL) }
                arr.put(JSONObject().apply {
                    put("id", pal.id)
                    put("name", pal.name)
                    put("colors", colorsArr)
                })
            }
            val temp = File(file.parentFile, "palettes.json.tmp")
            temp.writeText(arr.toString())
            if (file.exists()) file.delete()
            temp.renameTo(file)
        }
    }
}
