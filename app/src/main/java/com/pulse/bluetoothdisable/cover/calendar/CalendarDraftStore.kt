package com.pulse.bluetoothdisable.cover.calendar

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Encrypted persistent drafts. Drafts are local user data and are never backed up or transferred. */
class CalendarDraftStore(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.filesDir, FILE_NAME))

    fun text(date: LocalDate, noteId: String? = null): String? = draft(date, noteId)?.text

    fun draft(date: LocalDate, noteId: String? = null): CalendarDraft? = synchronized(lock) {
        readDrafts()[key(date, noteId)]
    }

    fun putRich(date: LocalDate, noteId: String?, text: String, editor: CalendarNote) = synchronized(lock) {
        require(text.length <= CalendarNotePolicy.MAX_TEXT_LENGTH)
        val drafts = readDrafts().toMutableMap()
        drafts[key(date, noteId)] = CalendarDraft(date, noteId, text, editor.copy(text = text))
        writeDrafts(drafts)
    }

    fun put(date: LocalDate, noteId: String? = null, text: String) = synchronized(lock) {
        require(text.length <= CalendarNotePolicy.MAX_TEXT_LENGTH)
        val drafts = readDrafts().toMutableMap()
        val key = key(date, noteId)
        if (text.isEmpty()) {
            drafts.remove(key)
        } else {
            drafts[key] = CalendarDraft(date, noteId, text)
        }
        writeDrafts(drafts)
    }

    fun remove(date: LocalDate, noteId: String? = null) = synchronized(lock) {
        val drafts = readDrafts().toMutableMap()
        if (drafts.remove(key(date, noteId)) != null) writeDrafts(drafts)
    }

    fun clearAll() = synchronized(lock) {
        file.delete()
    }

    private fun readDrafts(): Map<String, CalendarDraft> {
        val content = try {
            file.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: FileNotFoundException) {
            return emptyMap()
        }
        val array = JSONArray(CalendarNotesCipher.decrypt(content))
        return buildMap {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val date = LocalDate.parse(item.getString("date"))
                // Android's JSONObject.optString returns the literal "null" for JSON null.
                val noteId = if (item.isNull("noteId")) null else item.getString("noteId").ifEmpty { null }
                val text = item.getString("text")
                val editor = item.optJSONObject("editor")?.let { saved ->
                    CalendarNote(
                        noteId ?: "", date, text, 0, 0,
                        title = saved.optString("title", ""),
                        isAllDay = saved.optBoolean("isAllDay", true),
                        startTime = saved.optString("startTime", "09:00"),
                        endTime = saved.optString("endTime", "10:00"),
                        repeatRule = saved.optString("repeatRule", "none"),
                        category = saved.optString("category", "personal"),
                        reminder = saved.optString("reminder", "none"),
                        isPinned = saved.optBoolean("isPinned", false),
                        styles = saved.optJSONArray("styles")?.let { styles ->
                            CalendarTextStyles.valid((0 until styles.length()).mapNotNull { index ->
                                styles.optJSONObject(index)?.let { span ->
                                    CalendarTextSpan(span.optInt("start", -1), span.optInt("end", -1), span.optString("style", ""), span.optString("url", ""))
                                }
                            }, text.length)
                        } ?: emptyList(),
                    )
                }
                val draft = CalendarDraft(date, noteId, text, editor)
                put(key(date, noteId), draft)
            }
        }
    }

    private fun writeDrafts(drafts: Map<String, CalendarDraft>) {
        if (drafts.isEmpty()) {
            file.delete()
            return
        }
        val json = JSONArray().apply {
            drafts.values.forEach { draft ->
                put(JSONObject().apply {
                    put("date", draft.date.toString())
                    put("noteId", draft.noteId ?: "")
                    put("text", draft.text)
                    draft.editor?.let { note -> put("editor", JSONObject().apply {
                        put("title", note.title)
                        put("isAllDay", note.isAllDay)
                        put("startTime", note.startTime)
                        put("endTime", note.endTime)
                        put("repeatRule", note.repeatRule)
                        put("category", note.category)
                        put("reminder", note.reminder)
                        put("isPinned", note.isPinned)
                        put("styles", JSONArray().apply {
                            note.styles.forEach { span -> put(JSONObject().apply {
                                put("start", span.start); put("end", span.end); put("style", span.style)
                                if (span.style == "link") put("url", span.url)
                            }) }
                        })
                    }) }
                })
            }
        }.toString()
        val data = CalendarNotesCipher.encrypt(json)
        val stream = file.startWrite()
        try {
            stream.write(data)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }

    private fun key(date: LocalDate, noteId: String?): String =
        noteId?.let { "edit:$it" } ?: "new:$date"

    companion object {
        const val FILE_NAME = "calendar_drafts.json"
        private val lock = Any()
    }
}

data class CalendarDraft(
    val date: LocalDate,
    val noteId: String?,
    val text: String,
    val editor: CalendarNote? = null,
)
