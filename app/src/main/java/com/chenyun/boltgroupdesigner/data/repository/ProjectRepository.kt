package com.chenyun.boltgroupdesigner.data.repository

import android.content.Context
import com.chenyun.boltgroupdesigner.data.local.DraftCodec
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput
import org.json.JSONArray
import org.json.JSONObject

class ProjectRepository(context: Context) {
    private val preferences = context.getSharedPreferences("designs", Context.MODE_PRIVATE)

    fun loadDraft() = runCatching {
        DraftCodec.decode(JSONObject(preferences.getString("draft", "{}") ?: "{}"))
    }.getOrDefault(DesignInput())

    fun saveDraft(draft: DesignInput) {
        preferences.edit().putString("draft", DraftCodec.encode(draft).toString()).apply()
    }

    fun history(): List<DesignInput> = runCatching {
        val array = JSONArray(preferences.getString("history", "[]") ?: "[]")
        List(array.length()) { DraftCodec.decode(array.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun remember(draft: DesignInput) {
        val projects = listOf(draft) + history().filterNot { it == draft }
        preferences.edit().putString("history", JSONArray(projects.take(30).map(DraftCodec::encode)).toString()).apply()
    }
}
