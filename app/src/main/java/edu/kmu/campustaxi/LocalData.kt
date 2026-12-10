package edu.kmu.campustaxi

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.map

@Entity(primaryKeys = ["owner", "id"])
data class HistoryRow(
    val owner: String,
    val id: String,
    val requestJson: String,
    val tripJson: String,
    val paid: Boolean = false,
    val savedAt: Long = 0
)

@Entity
data class Pending(
    @PrimaryKey val owner: String,
    val id: String,
    val requestJson: String
)

@Dao
interface TaxiDao {
    @Query("SELECT * FROM HistoryRow WHERE owner=:uid ORDER BY savedAt DESC")
    fun history(uid: String): kotlinx.coroutines.flow.Flow<List<HistoryRow>>

    @Query("SELECT * FROM HistoryRow WHERE owner=:uid AND id=:id")
    suspend fun find(uid: String, id: String): HistoryRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(row: HistoryRow)

    @Query("UPDATE HistoryRow SET paid=1 WHERE owner=:uid AND id=:id")
    suspend fun pay(uid: String, id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePending(p: Pending)

    @Query("SELECT * FROM Pending WHERE owner=:uid")
    suspend fun pending(uid: String): Pending?

    @Query("DELETE FROM Pending WHERE owner=:uid")
    suspend fun clearPending(uid: String)
}

@Database(entities = [HistoryRow::class, Pending::class], version = 1, exportSchema = false)
abstract class TaxiDatabase : RoomDatabase() {
    abstract fun dao(): TaxiDao
}

val Context.settings by preferencesDataStore("settings")
private val LARGE_TEXT = booleanPreferencesKey("large_text")

fun Context.largeText() = settings.data.map { it[LARGE_TEXT] ?: false }

suspend fun Context.saveLargeText(enabled: Boolean) {
    settings.edit { it[LARGE_TEXT] = enabled }
}