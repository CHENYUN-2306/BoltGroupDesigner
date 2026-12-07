package com.chenyun.boltgroupdesigner.data.catalog

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.chenyun.boltgroupdesigner.data.standards.*

class LibraryStore(context: Context): SQLiteOpenHelper(context.applicationContext,"engineering_library.db",1,null) {
    override fun onConfigure(db:SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    override fun onCreate(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE source(url TEXT PRIMARY KEY NOT NULL)")
        db.execSQL("""CREATE TABLE entry(id TEXT PRIMARY KEY NOT NULL, kind TEXT NOT NULL, name TEXT NOT NULL,
          grade TEXT NOT NULL, standard TEXT NOT NULL, detail TEXT NOT NULL, source TEXT NOT NULL REFERENCES source(url),
          status TEXT NOT NULL, year INTEGER, verified_on TEXT, revision_status TEXT NOT NULL, builtin INTEGER NOT NULL CHECK(builtin IN (0,1)))""")
        db.execSQL("CREATE INDEX catalog_filter ON entry(kind,standard,grade,name)")
        db.execSQL("CREATE TABLE favorite(id TEXT PRIMARY KEY NOT NULL REFERENCES entry(id) ON DELETE CASCADE)")
        db.execSQL("CREATE TABLE optimization_project(id TEXT PRIMARY KEY NOT NULL,payload TEXT NOT NULL)")
        db.execSQL("CREATE TABLE optimization_result(project TEXT NOT NULL REFERENCES optimization_project(id) ON DELETE CASCADE, ordinal INTEGER NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(project,ordinal))")
        seed(db)
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
        check(oldVersion==newVersion) { "No migration path from $oldVersion to $newVersion" }
    }
    private fun put(db:SQLiteDatabase,e:CatalogEntry,builtin:Boolean) {
        db.insertWithOnConflict("source",null,ContentValues().apply{put("url",e.source)},SQLiteDatabase.CONFLICT_IGNORE)
        val values=ContentValues().apply {
            put("id",e.id);put("kind",e.kind.name);put("name",e.name);put("grade",e.grade)
            put("standard",e.standard);put("detail",e.detail);put("source",e.source);put("status",e.status)
            put("year",e.year);put("verified_on",e.verifiedOn);put("revision_status",e.revisionStatus)
            put("builtin",if(builtin)1 else 0)
        }
        if(db.update("entry",values,"id=?",arrayOf(e.id))==0) db.insertOrThrow("entry",null,values)
    }
    private fun seed(db: SQLiteDatabase) { EngineeringLibrary.records.forEach { put(db,it,true) } }
    fun restoreBuiltins() {
        val db=writableDatabase
        db.beginTransaction()
        try { seed(db);db.setTransactionSuccessful() } finally { db.endTransaction() }
    }
    fun custom(entries:List<CatalogEntry>) {
        require(entries.size<=300 && entries.all{it.kind==CatalogKind.Custom && it.id.startsWith("user:") && it.name.isNotBlank()})
        val db=writableDatabase
        db.beginTransaction()
        try { entries.forEach{put(db,it.copy(status="用户数据 · 未验证"),false)};db.setTransactionSuccessful() }
        finally{db.endTransaction()}
    }
    fun setFavorite(id:String,selected:Boolean) {
        if(selected) writableDatabase.insertWithOnConflict("favorite",null,ContentValues().apply{put("id",id)},SQLiteDatabase.CONFLICT_IGNORE)
        else writableDatabase.delete("favorite","id=?",arrayOf(id))
    }
    fun items(): List<Pair<CatalogEntry,Boolean>> = readableDatabase.rawQuery("""SELECT e.id,e.kind,e.name,e.grade,e.standard,
        e.detail,e.source,e.status,e.year,e.verified_on,e.revision_status,f.id FROM entry e LEFT JOIN favorite f ON e.id=f.id
        ORDER BY e.kind,e.name""",null).use { c -> buildList {
        while(c.moveToNext()) add(CatalogEntry(c.getString(0),CatalogKind.valueOf(c.getString(1)),c.getString(2),c.getString(3),
            c.getString(4),c.getString(5),c.getString(6),c.getString(7),if(c.isNull(8))null else c.getInt(8),c.getString(9),c.getString(10)) to !c.isNull(11))
    } }
    fun project(id:String):String? = readableDatabase.rawQuery("SELECT payload FROM optimization_project WHERE id=?",arrayOf(id))
        .use { if(it.moveToFirst())it.getString(0) else null }
    fun saveProject(id:String,payload:String,results:List<String>?=null) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            val cv=ContentValues().apply{put("id",id);put("payload",payload)}
            if(db.update("optimization_project",cv,"id=?",arrayOf(id))==0)db.insertOrThrow("optimization_project",null,cv)
            if(results!=null) {
                db.delete("optimization_result","project=?",arrayOf(id))
                results.forEachIndexed{i,r->db.insertOrThrow("optimization_result",null,ContentValues().apply{
                    put("project",id);put("ordinal",i);put("payload",r)
                })}
            }
            db.setTransactionSuccessful()
        }finally{db.endTransaction()}
    }
}
