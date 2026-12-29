package com.harshit.dynamicisland.feature.notes

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

@Immutable
data class EssentialQuickNote(
    val id: String,
    val text: String,
    val createdAtMs: Long
)

/**
 * Offline-first local note store + Android ACTION_SEND (text/plain) bridge to Nothing's
 * Essential Space (`com.nothing.ntessentialspace`). Requires zero network permissions.
 */
object EssentialSpaceNoteManager {
    private const val TAG = "EssentialSpaceNotes"
    private const val PREFS_NAME = "essential_space_quick_notes"
    private const val KEY_NOTES_JSON = "notes_json"
    private const val MAX_NOTES = 30
    const val MAX_NOTE_LENGTH = 280
    const val ESSENTIAL_SPACE_PACKAGE = "com.nothing.ntessentialspace"

    private var prefs: SharedPreferences? = null

    private val _notesFlow = MutableStateFlow<List<EssentialQuickNote>>(emptyList())
    val notesFlow = _notesFlow.asStateFlow()

    private val _draftTextFlow = MutableStateFlow("")
    val draftTextFlow = _draftTextFlow.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _notesFlow.value = deserializeNotes(sp.getString(KEY_NOTES_JSON, null))
    }

    fun updateDraft(text: String) {
        _draftTextFlow.value = text.take(MAX_NOTE_LENGTH)
    }

    @Synchronized
    fun saveNote(context: Context, rawText: String): EssentialQuickNote? {
        init(context)
        val clean = sanitizeNoteText(rawText) ?: return null
        val note = EssentialQuickNote(
            id = UUID.randomUUID().toString(),
            text = clean,
            createdAtMs = System.currentTimeMillis()
        )
        val next = (listOf(note) + _notesFlow.value.filterNot { it.text == clean }).take(MAX_NOTES)
        _notesFlow.value = next
        _draftTextFlow.value = ""
        persistNotes(next)
        return note
    }

    @Synchronized
    fun deleteNote(context: Context, id: String) {
        init(context)
        val next = _notesFlow.value.filterNot { it.id == id }
        _notesFlow.value = next
        persistNotes(next)
    }

    @Synchronized
    fun clearAll(context: Context) {
        init(context)
        _notesFlow.value = emptyList()
        _draftTextFlow.value = ""
        persistNotes(emptyList())
    }

    private fun persistNotes(notes: List<EssentialQuickNote>) {
        val sp = prefs ?: return
        sp.edit().putString(KEY_NOTES_JSON, serializeNotes(notes)).apply()
    }

    fun isEssentialSpaceInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getLaunchIntentForPackage(ESSENTIAL_SPACE_PACKAGE) != null
        } catch (_: Throwable) {
            false
        }
    }

    fun launchEssentialSpace(context: Context): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(ESSENTIAL_SPACE_PACKAGE)
                ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to launch Essential Space: ${t.message}")
            false
        }
    }

    fun buildShareIntent(text: String): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text.trim())
            putExtra(Intent.EXTRA_SUBJECT, "Quick Note")
        }
        return Intent.createChooser(sendIntent, "Send to Essential Space").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun shareNote(context: Context, rawText: String): Boolean {
        val clean = sanitizeNoteText(rawText) ?: return false
        return try {
            context.startActivity(buildShareIntent(clean))
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to share note: ${t.message}")
            false
        }
    }

    fun sanitizeNoteText(raw: String): String? {
        val cleaned = raw.trim().take(MAX_NOTE_LENGTH)
        return cleaned.ifBlank { null }
    }

    fun serializeNotes(notes: List<EssentialQuickNote>): String {
        return notes.joinToString("\n") { n ->
            val safeId = escapeField(n.id)
            val safeText = escapeField(n.text)
            "$safeId\t${n.createdAtMs}\t$safeText"
        }
    }

    fun deserializeNotes(raw: String?): List<EssentialQuickNote> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val firstTab = line.indexOf('\t')
                if (firstTab <= 0) return@mapNotNull null
                val secondTab = line.indexOf('\t', firstTab + 1)
                if (secondTab <= firstTab + 1) return@mapNotNull null
                val id = unescapeField(line.substring(0, firstTab)).takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val created = line.substring(firstTab + 1, secondTab).toLongOrNull() ?: 0L
                val text = unescapeField(line.substring(secondTab + 1)).trim().takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                EssentialQuickNote(id = id, text = text, createdAtMs = created)
            }
            .take(MAX_NOTES)
            .toList()
    }

    private fun escapeField(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unescapeField(input: String): String = buildString(input.length) {
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '\\' && i + 1 < input.length) {
                when (input[i + 1]) {
                    '\\' -> append('\\')
                    't' -> append('\t')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(input[i + 1])
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }
}
