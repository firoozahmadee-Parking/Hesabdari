package com.firoozahmadee.hesabdari.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "ledger_state")
data class LedgerStateEntity(
    @PrimaryKey val id: Int = 1,
    val payload: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface LedgerStateDao {
    @Query("SELECT * FROM ledger_state WHERE id = 1 LIMIT 1")
    suspend fun read(): LedgerStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun write(state: LedgerStateEntity)
}

@Database(entities = [LedgerStateEntity::class], version = 1, exportSchema = true)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun stateDao(): LedgerStateDao

    companion object {
        @Volatile private var instance: LedgerDatabase? = null

        fun get(context: Context): LedgerDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                LedgerDatabase::class.java,
                "hesabdari-local.db"
            ).build().also { instance = it }
        }
    }
}
