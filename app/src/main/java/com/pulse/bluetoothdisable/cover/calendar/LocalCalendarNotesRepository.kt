package com.pulse.bluetoothdisable.cover.calendar

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** Own local calendar; no CalendarContract, account, permission or network access. */
class LocalCalendarNotesRepository(context: Context) : CalendarNotesRepository {
    private val appContext = context.applicationContext
    private val file = AtomicFile(File(appContext.filesDir, FILE_NAME))

    override fun notes(): List<CalendarNote> = synchronized(lock) { readNotes() }

    override fun save(date: LocalDate, text: String, id: String?): CalendarNote = synchronized(lock) {
        val existing = id?.let { noteId -> readNotes().firstOrNull { it.id == noteId } }
        require(id == null || existing != null)
        saveNote(existing?.copy(date = date, text = text, tags = CalendarNotePolicy.tagsAfterEdit(existing, text),
            styles = CalendarTextStyles.afterEdit(existing.text, text, existing.styles))
            ?: CalendarNote("", date, text, 0, 0, tags = CalendarNotePolicy.tags(text)), create = id == null)
    }

    override fun saveNote(note: CalendarNote, create: Boolean): CalendarNote = synchronized(lock) {
        val notes = readNotes().toMutableList()
        val previous = if (create) null else notes.firstOrNull { it.id == note.id }
        require(create || previous != null)
        if (!CalendarNotePolicy.validTime(note)) {
            throw CalendarNoteValidationException(CalendarNotePolicy.Violation.INVALID_TIME)
        }
        val normalized = CalendarNotePolicy.normalize(note.text)
        CalendarNotePolicy.validate(note.date, normalized, notes, previous?.id)?.let {
            throw CalendarNoteValidationException(it)
        }
        val clock = System.currentTimeMillis()
        val latest = notes.maxOfOrNull { maxOf(it.createdAt, it.updatedAt) }
        val timestamp = if (latest != null && clock <= latest) latest + 1 else clock
        val saved = note.copy(
            id = previous?.id ?: UUID.randomUUID().toString(),
            text = normalized,
            styles = CalendarTextStyles.trim(note.text, note.styles),
            createdAt = previous?.createdAt ?: timestamp,
            updatedAt = timestamp,
        )
        notes.removeAll { it.id == saved.id }
        notes.add(saved)
        writeNotes(CalendarNotePolicy.sorted(notes))
        saved
    }

    override fun delete(id: String) = synchronized(lock) {
        writeNotes(readNotes().filterNot { it.id == id })
    }

    override fun clear() = synchronized(lock) {
        runCatching { CalendarReminder.cancelAll(appContext) }
        CalendarDraftStore(appContext).clearAll()
        file.delete()
        CalendarNotesCipher.clearKey()
    }

    private fun readNotes(): List<CalendarNote> {
        val content = try {
            file.openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: FileNotFoundException) {
            return emptyList()
        }
        val array = JSONArray(CalendarNotesCipher.decrypt(content))
        return CalendarNotePolicy.sorted(
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                CalendarNote(
                    item.getString("id"),
                    LocalDate.parse(item.getString("date")),
                    item.getString("text"),
                    item.getLong("createdAt"),
                    item.getLong("updatedAt"),
                    title = item.optString("title", ""),
                    isAllDay = item.optBoolean("isAllDay", true),
                    startTime = item.optString("startTime", "09:00"),
                    endTime = item.optString("endTime", "10:00"),
                    repeatRule = item.optString("repeatRule", "none"),
                    category = item.optString("category", "personal"),
                    tags = item.optJSONArray("tags")?.let { tags ->
                        (0 until tags.length()).mapNotNull { tags.optString(it).takeIf(String::isNotEmpty) }
                    } ?: emptyList(),
                    reminder = item.optString("reminder", "none"),
                    isPinned = item.optBoolean("isPinned", false),
                    styles = item.optJSONArray("styles")?.let { array ->
                        CalendarTextStyles.valid((0 until array.length()).mapNotNull { index ->
                            array.optJSONObject(index)?.let { span ->
                                CalendarTextSpan(span.optInt("start", -1), span.optInt("end", -1), span.optString("style", ""), span.optString("url", ""))
                            }
                        }, item.getString("text").length)
                    } ?: emptyList(),
                )
            },
        )
    }

    private fun writeNotes(notes: List<CalendarNote>) {
        val json = JSONArray().apply {
            notes.forEach { note ->
                put(JSONObject().apply {
                    put("id", note.id)
                    put("date", note.date.toString())
                    put("text", note.text)
                    put("createdAt", note.createdAt)
                    put("updatedAt", note.updatedAt)
                    put("title", note.title)
                    put("body", note.text)
                    put("isAllDay", note.isAllDay)
                    put("startTime", note.startTime)
                    put("endTime", note.endTime)
                    put("repeatRule", note.repeatRule)
                    put("category", note.category)
                    put("tags", JSONArray(note.tags))
                    put("reminder", note.reminder)
                    put("isPinned", note.isPinned)
                    put("styles", JSONArray().apply {
                        note.styles.forEach { span -> put(JSONObject().apply {
                            put("start", span.start); put("end", span.end); put("style", span.style)
                            if (span.style == "link") put("url", span.url)
                        }) }
                    })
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

    companion object {
        const val FILE_NAME = "calendar_notes.json"
        private val lock = Any()
    }
}
