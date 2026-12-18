package app.pizza.coach

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** One transaction includes state, diary and extra timers. A validated prior
 * transaction remains available if the primary is truncated or unreadable. */
internal class PizzaJournal(private val dir: File) {
    data class Data(val state: JSONObject, val diary: JSONArray)
    data class Loaded(val data: Data?, val recovered: Boolean, val damaged: Boolean)
    private val current = File(dir, "pizza-session.json")
    private val previous = File(dir, "pizza-session.previous.json")
    private val legacyState = File(dir, "pizza-state.json")
    private val legacyDiary = File(dir, "pizza-diary.json")
    fun exists() = listOf(current, previous, legacyState, legacyDiary).any { it.exists() }
    private fun read(file: File): Data? = runCatching {
        val o = JSONObject(file.readText())
        require(o.optInt("schema") == 1)
        Data(o.getJSONObject("state"), o.getJSONArray("diary"))
    }.getOrNull()
    fun load(): Loaded {
        read(current)?.let { return Loaded(it, false, false) }
        read(previous)?.let { return Loaded(it, true, false) }
        // Never silently revert to an old migration snapshot after journal loss.
        if (current.exists() || previous.exists()) return Loaded(null, false, true)
        val state = if (legacyState.exists()) runCatching { JSONObject(legacyState.readText()) }.getOrNull() else JSONObject()
        val diary = if (legacyDiary.exists()) runCatching { JSONArray(legacyDiary.readText()) }.getOrNull() else JSONArray()
        if (state == null || diary == null) return Loaded(Data(state ?: JSONObject(), diary ?: JSONArray()), false, true)
        return Loaded(Data(state, diary), false, false)
    }
    fun write(data: Data, replaceDamaged: Boolean = false): Boolean = synchronized(lock) {
        try {
            val old = read(current)
            val backup = read(previous)
            val loaded = load()
            if (loaded.damaged && !replaceDamaged) return@synchronized false
            val encoded = encode(data)
            if (old != null && encode(old) == encoded) return@synchronized true
            // Preserve unreadable originals when explicit backup restoration is requested.
            if (replaceDamaged && loaded.damaged) {
                val suffix = ".damaged-" + System.currentTimeMillis()
                listOf(current, previous, legacyState, legacyDiary).filter { it.exists() }.forEach {
                    Files.copy(it.toPath(), File(dir, it.name + suffix).toPath())
                }
            }
            if (old != null) atomicText(previous, encode(old))
            else if (backup == null && !replaceDamaged && (legacyState.exists() || legacyDiary.exists())) {
                loaded.data?.let { atomicText(previous, encode(it)) }
            }
            atomicText(current, encoded)
            // First successful write establishes a recovery point too.
            if (!previous.exists()) runCatching { atomicText(previous, encode(data)) }
            true
        } catch (_: Exception) { false }
    }
    private fun encode(data: Data) = JSONObject().put("schema",1).put("state",data.state).put("diary",data.diary).toString()
    companion object {
        private val lock = Any()
        fun atomicText(file: File, text: String) {
            val temp = File.createTempFile(file.name, ".tmp", file.parentFile)
            try {
                FileOutputStream(temp).use { it.write(text.toByteArray(Charsets.UTF_8)); it.fd.sync() }
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally { temp.delete() }
        }
    }
}
