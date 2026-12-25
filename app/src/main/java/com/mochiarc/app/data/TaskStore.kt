package com.mochiarc.app.data

import android.content.Context
import com.mochiarc.engine.CreateOptions
import com.mochiarc.engine.TaskKind
import com.mochiarc.engine.TaskRecord
import com.mochiarc.engine.TaskState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persists task records as JSON in private filesDir. WorkManager supplies
 * progress/state live; this store keeps labels, destination paths, passwords,
 * and finished history across process death.
 */
class TaskStore(context: Context) {

    private val file = File(context.filesDir, "tasks.json")
    private val lock = Any()

    @Volatile
    private var tasks: List<TaskRecord> = load()

    fun all(): List<TaskRecord> = synchronized(lock) { tasks }

    fun get(id: String): TaskRecord? = synchronized(lock) { tasks.firstOrNull { it.id == id } }

    fun upsert(record: TaskRecord) = synchronized(lock) {
        tasks = listOf(record) + tasks.filterNot { it.id == record.id }
        save()
    }

    fun update(id: String, transform: (TaskRecord) -> TaskRecord) = synchronized(lock) {
        tasks = tasks.map { if (it.id == id) transform(it) else it }
        save()
    }

    fun remove(id: String) = synchronized(lock) {
        tasks = tasks.filterNot { it.id == id }
        save()
    }

    fun clearFinished() = synchronized(lock) {
        tasks = tasks.filter { it.state == TaskState.QUEUED || it.state == TaskState.RUNNING }
        save()
    }

    private fun load(): List<TaskRecord> = try {
        if (!file.exists()) emptyList()
        else {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { i -> fromJson(arr.getJSONObject(i)) }
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun save() {
        val arr = JSONArray()
        synchronized(lock) {
            for (t in tasks) arr.put(toJson(t))
        }
        val tmp = File(file.parentFile, "tasks.json.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(arr.toString())
            tmp.delete()
        }
    }

    private fun toJson(t: TaskRecord): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("kind", t.kind.name)
        put("source", t.source)
        put("sourceLabel", t.sourceLabel)
        put("dest", t.dest)
        put("state", t.state.name)
        put("progress", t.progress)
        put("detail", t.detail)
        put("error", t.error)
        put("password", t.password)
        put("options", t.options?.let { o ->
            JSONObject().apply {
                put("format", o.format)
                put("level", o.level)
                put("password", o.password)
                put("encryptHeaders", o.encryptHeaders)
                put("splitBytes", o.splitBytes ?: JSONObject.NULL)
            }
        } ?: JSONObject.NULL)
        put("volumes", JSONArray(t.volumes))
        put("skipExisting", t.skipExisting)
        put("createdAt", t.createdAt)
        put("finishedAt", t.finishedAt ?: JSONObject.NULL)
    }

    private fun fromJson(o: JSONObject): TaskRecord {
        val opts = o.optJSONObject("options")
        return TaskRecord(
            id = o.getString("id"),
            kind = TaskKind.valueOf(o.optString("kind", TaskKind.EXTRACT.name)),
            source = o.optString("source"),
            sourceLabel = o.optString("sourceLabel"),
            dest = o.optString("dest").ifBlank { null },
            state = TaskState.valueOf(o.optString("state", TaskState.QUEUED.name)),
            progress = o.optInt("progress", -1),
            detail = o.optString("detail"),
            error = o.optString("error").ifBlank { null },
            password = o.optString("password").ifBlank { null },
            options = opts?.let {
                CreateOptions(
                    format = it.optString("format", "7z"),
                    level = it.optInt("level", 5),
                    password = it.optString("password").ifBlank { null },
                    encryptHeaders = it.optBoolean("encryptHeaders", true),
                    splitBytes = it.optLong("splitBytes", 0L).takeIf { v -> v > 0L },
                )
            },
            volumes = o.optJSONArray("volumes")?.let { arr ->
                (0 until arr.length()).map { i -> arr.getString(i) }
            } ?: emptyList(),
            skipExisting = o.optBoolean("skipExisting", false),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            finishedAt = o.optLong("finishedAt", 0L).takeIf { it > 0L },
        )
    }
}
