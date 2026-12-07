package com.chenyun.boltgroupdesigner

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import com.chenyun.boltgroupdesigner.data.repository.ProjectRepository
import com.chenyun.boltgroupdesigner.data.repository.StoredProject
import com.chenyun.boltgroupdesigner.domain.validation.DesignInput
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ProjectRepositoryTest {
    @Test fun readsLegacyHistoryAndPersistsProjectChanges() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val key = "test-projects-" + UUID.randomUUID()
        val wrapped = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                context.getSharedPreferences(key, mode)
        }
        try {
            wrapped.getSharedPreferences("designs", Context.MODE_PRIVATE).edit().putString(
                "history", """[{"name":"旧算例","fields":{"Fx":"1.2"}}]"""
            ).commit()
            val repo = ProjectRepository(wrapped)
            val old = repo.projects(true).single()
            assertEquals("旧算例", old.draft.name)
            assertTrue(old.engine.isBlank())
            val sample = StoredProject.create(DesignInput(name = "保存测试"))
            repo.save(sample)
            repo.save(sample.copy(draft = sample.draft.copy(name = "重命名测试")))
            assertEquals("重命名测试", ProjectRepository(wrapped).projects(false).single().draft.name)
            assertEquals("旧算例", repo.projects(true).single().draft.name)
            repo.delete(sample.id, false)
            assertTrue(repo.projects(false).isEmpty())
        } finally {
            context.deleteSharedPreferences(key)
        }
    }
}
