package com.example.mandarinchat.youtube

import android.content.Context
import android.util.Log
import com.example.mandarinchat.data.YoutubePracticeDeck
import com.google.gson.Gson
import java.io.File

/**
 * Guarda cada repaso de YouTube como un JSON en filesDir/youtube_practice/<videoId>.json
 */
object YoutubePracticeStore {

    private const val DIR_NAME = "youtube_practice"
    private val gson = Gson()

    private fun dir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun fileFor(context: Context, videoId: String): File =
        File(dir(context), "$videoId.json")

    fun save(context: Context, deck: YoutubePracticeDeck) {
        val target = fileFor(context, deck.videoId)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            tmp.writeText(gson.toJson(deck))
            if (!tmp.renameTo(target)) {
                // renameTo puede fallar si el destino existe en algunos dispositivos
                target.delete()
                tmp.renameTo(target)
            }
        } catch (e: Exception) {
            Log.e("YoutubePracticeStore", "Error guardando repaso: ${e.message}", e)
        }
    }

    fun load(context: Context, videoId: String): YoutubePracticeDeck? {
        val file = fileFor(context, videoId)
        if (!file.exists()) return null
        return parse(file)
    }

    fun loadAll(context: Context): List<YoutubePracticeDeck> {
        return dir(context).listFiles { f -> f.extension == "json" }
            ?.mapNotNull { parse(it) }
            ?.sortedByDescending { it.createdAt }
            ?: emptyList()
    }

    fun delete(context: Context, videoId: String) {
        fileFor(context, videoId).delete()
    }

    private fun parse(file: File): YoutubePracticeDeck? {
        return try {
            gson.fromJson(file.readText(), YoutubePracticeDeck::class.java)
        } catch (e: Exception) {
            Log.e("YoutubePracticeStore", "Repaso corrupto: ${file.name}", e)
            null
        }
    }
}
