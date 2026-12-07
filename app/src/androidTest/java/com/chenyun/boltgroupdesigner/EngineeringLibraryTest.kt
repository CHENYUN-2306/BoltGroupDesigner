package com.chenyun.boltgroupdesigner

import android.content.ContentValues
import android.database.sqlite.SQLiteConstraintException
import androidx.test.platform.app.InstrumentationRegistry
import com.chenyun.boltgroupdesigner.data.catalog.LibraryStore
import com.chenyun.boltgroupdesigner.data.standards.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class EngineeringLibraryTest {
    @Test fun restorePreservesCustomDataAndOptimizationParameters() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val id="user:"+UUID.randomUUID()
        LibraryStore(context).use { db ->
            val row=CatalogEntry(id,CatalogKind.Custom,"test",detail="test",source="test")
            db.custom(listOf(row))
            db.setFavorite(id,true)
            db.saveProject(id,"test parameters",listOf("evaluation"))
            db.restoreBuiltins()
            val selected=db.items().single{it.first.id==id}
            assertTrue(selected.second)
            assertEquals("用户数据 · 未验证",selected.first.status)
            assertEquals("test parameters",db.project(id))
            assertTrue(db.items().size>=EngineeringLibrary.records.size+1)
            db.writableDatabase.delete("entry","id=?",arrayOf(id))
            db.writableDatabase.delete("optimization_project","id=?",arrayOf(id))
        }
    }

    @Test fun foreignKeyRejectsOrphanFavorites() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        LibraryStore(context).use { db ->
            try {
                db.writableDatabase.insertOrThrow("favorite",null,ContentValues().apply{put("id","missing:fixture")})
                fail("Missing foreign key")
            } catch(_:SQLiteConstraintException) {
                assertTrue(db.items().none{it.first.id=="missing:fixture"})
            }
        }
    }
}
