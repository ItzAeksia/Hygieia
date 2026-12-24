package io.github.itzaeksia.hygieia.alarm

import android.util.AtomicFile
import io.github.itzaeksia.hygieia.engine.Event
import io.github.itzaeksia.hygieia.engine.Saved
import io.github.itzaeksia.hygieia.engine.State
import org.json.JSONObject
import java.io.File

/** The small file that makes ringing possible before the phone is unlocked. Writes are all or nothing. */
class Store(private val file: File) {
    private val safe = AtomicFile(file)

    /** Null if the file is there but can't be read. It's set aside, never thrown away. */
    fun read(): State? = try {
        if (!file.exists() && !File(file.path + ".bak").exists()) State() else Saved.read(safe.readFully().toString(Charsets.UTF_8))
    } catch (_: Exception) {
        file.renameTo(File(file.path + ".unreadable"))
        null
    }

    fun write(state: State) {
        val out = safe.startWrite()
        try {
            out.write(Saved.write(state).toByteArray())
            safe.finishWrite(out)
        } catch (e: Exception) {
            safe.failWrite(out)
            throw e
        }
    }
}

/** The full log, one line per event. It sits in the normal storage, so it can only be opened after unlocking. */
class Log(private val file: File) {
    fun read(): List<Event> = if (!file.exists()) emptyList() else
        // A line cut short by the battery dying is skipped.
        file.readLines().mapNotNull { line -> runCatching { Saved.event(JSONObject(line)) }.getOrNull() }

    /** Safe to repeat: an event that's already here isn't added again. */
    fun add(events: List<Event>) {
        val old = read()
        val last = old.lastOrNull()?.number ?: 0
        val new = events.filter { it.number > last }
        if (old.size + new.size > MOST) file.writeText((old + new).takeLast(KEEP).joinToString("") { "${Saved.event(it)}\n" })
        else file.appendText(new.joinToString("") { "${Saved.event(it)}\n" }.let { if (old.isEmpty()) it else "\n$it" })
    }

    private companion object {
        const val MOST = 5_000
        const val KEEP = 4_000
    }
}
