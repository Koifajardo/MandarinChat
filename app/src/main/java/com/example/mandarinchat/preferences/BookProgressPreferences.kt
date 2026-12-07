package com.example.mandarinchat.preferences

import android.content.Context
import android.content.SharedPreferences
import com.example.mandarinchat.data.BookProgress
import com.google.gson.Gson

object BookProgressPreferences {
    private const val PREFS_NAME = "book_progress_prefs"
    private const val KEY_CURRENT_BOOK = "current_book"
    private val gson = Gson()

    private fun getSharedPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun saveBookProgress(context: Context, progress: BookProgress) {
        val prefs = getSharedPreferences(context)
        val json = gson.toJson(progress)
        prefs.edit().putString(KEY_CURRENT_BOOK, json).apply()
    }

    fun getBookProgress(context: Context): BookProgress? {
        val prefs = getSharedPreferences(context)
        val json = prefs.getString(KEY_CURRENT_BOOK, null) ?: return null
        return try {
            gson.fromJson(json, BookProgress::class.java)
        } catch (e: Exception) {
            null
        }
    }

    fun clearBookProgress(context: Context) {
        val prefs = getSharedPreferences(context)
        prefs.edit().remove(KEY_CURRENT_BOOK).apply()
    }
}
