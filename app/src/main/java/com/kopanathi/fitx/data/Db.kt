package com.kopanathi.fitx.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/** One saved thing. `owner` is the account it belongs to, or LOCAL before someone signs in. */
@Entity(tableName = "docs", primaryKeys = ["owner", "kind", "id"])
data class Doc(
    val owner: String,
    val kind: String,
    val id: String,
    val json: String,
    val updatedAt: Long,
    val dirty: Boolean,
    val deleted: Boolean = false
)

@Dao
interface Docs {
    @Query("SELECT * FROM docs WHERE owner = :owner AND deleted = 0")
    suspend fun all(owner: String): List<Doc>

    @Query("SELECT * FROM docs WHERE owner = :owner AND kind = :kind AND id = :id")
    suspend fun one(owner: String, kind: String, id: String): Doc?

    @Query("SELECT * FROM docs WHERE owner = :owner AND dirty = 1")
    suspend fun dirty(owner: String): List<Doc>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(doc: Doc)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAll(docs: List<Doc>)

    @Query("UPDATE docs SET dirty = 0 WHERE owner = :owner AND kind = :kind AND id = :id AND updatedAt = :at")
    suspend fun clean(owner: String, kind: String, id: String, at: Long)

    @Query("DELETE FROM docs WHERE owner = :owner")
    suspend fun wipe(owner: String)
}

@Database(entities = [Doc::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun docs(): Docs

    companion object {
        fun open(c: Context): Db = Room.databaseBuilder(c, Db::class.java, "fitx.db").build()
    }
}
