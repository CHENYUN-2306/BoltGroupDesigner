package com.chenyun.boltgroupdesigner.data.repository

import android.content.Context
import com.chenyun.boltgroupdesigner.data.local.DraftCodec
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class ProjectRepository(context: Context) {
    private val preferences = context.getSharedPreferences("designs", Context.MODE_PRIVATE)

    fun loadDraft() = runCatching {
        DraftCodec.decode(JSONObject(preferences.getString("draft", "{}") ?: "{}"))
    }.getOrDefault(DesignInput())

    fun saveDraft(draft: DesignInput) {
        preferences.edit().putString("draft", DraftCodec.encode(draft).toString()).apply()
    }

    fun projects(history: Boolean): List<StoredProject> {
        val key = if (history) "history" else "projects"
        val array = runCatching { JSONArray(preferences.getString(key, "[]") ?: "[]") }.getOrElse { JSONArray() }
        return (0 until array.length()).mapNotNull { i ->
            runCatching {
                val json = array.getJSONObject(i)
                StoredProject(json.optString("id", "legacy-$i"),
                    DraftCodec.decode(json.optJSONObject("draft") ?: json),
                    json.optString("engine", ""), json.optString("applicability", ""))
            }.getOrNull()
        }
    }

    fun save(project: StoredProject, history: Boolean = false) {
        val existing = projects(history).filterNot { it.id == project.id || history && it.draft == project.draft }
        val items = listOf(project) + existing
        write(if (history) items.take(30) else items, history)
    }

    fun delete(id: String, history: Boolean) = write(projects(history).filterNot { it.id == id }, history)

    private fun write(items: List<StoredProject>, history: Boolean) {
        val key = if (history) "history" else "projects"
        val records = items.map { JSONObject().put("id", it.id).put("draft", DraftCodec.encode(it.draft))
            .put("engine", it.engine).put("applicability", it.applicability) }
        preferences.edit().putString(key, JSONArray(records).toString()).apply()
    }
}

data class StoredProject(val id: String, val draft: DesignInput, val engine: String = "",
    val applicability: String = "") {
    companion object {
        const val ENGINE = "1.1.0-spatial"
        fun create(draft: DesignInput, applicability: String = "") = StoredProject(
            UUID.randomUUID().toString(), draft, if (applicability.isBlank()) "" else ENGINE, applicability)
    }
}
