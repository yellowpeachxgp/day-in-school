package cn.edu.haut.campus.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject

/** 通过提交的 Room 导出重建旧库，包括索引、FTS 同步触发器和 Room 身份记录。 */
internal class ExportedRoomSchema(
    val version: Int,
    resourcePath: String = "/cn.edu.haut.campus.core.database.HautDatabase/$version.json"
) {
    private val schema = JSONObject(
        checkNotNull(javaClass.getResourceAsStream(resourcePath)) {
            "缺少 Room v$version 导出 $resourcePath"
        }.bufferedReader().use { it.readText() }
    ).getJSONObject("database")

    val entities = schema.getJSONArray("entities").jsonObjects()
    val identityHash: String = schema.getString("identityHash")

    init {
        check(schema.getInt("version") == version) { "Room v$version 导出版本不符" }
        check(entities.isNotEmpty()) { "Room v$version 导出缺少实体" }
    }

    fun <T> createDatabase(context: Context, name: String, seed: (SQLiteDatabase) -> T): T {
        context.deleteDatabase(name)
        return context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            for (entity in entities) {
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                for (index in entity.getJSONArray("indices").jsonObjects()) {
                    db.execSQL(index.getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            for (view in schema.optJSONArray("views")?.jsonObjects().orEmpty()) {
                db.execSQL(view.getString("createSql").replace("\${VIEW_NAME}", view.getString("viewName")))
            }
            for (entity in entities) {
                val triggers = entity.optJSONArray("contentSyncTriggers") ?: continue
                for (index in 0 until triggers.length()) db.execSQL(triggers.getString(index))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (index in 0 until setup.length()) db.execSQL(setup.getString(index))
            db.version = version
            seed(db)
        }
    }
}

internal fun JSONArray.jsonObjects(): List<JSONObject> = List(length(), ::getJSONObject)
