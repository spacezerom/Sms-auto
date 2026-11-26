package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.model.ScheduledMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduledMessageDao {
    @Query(
        """
        SELECT * FROM scheduled_messages
        ORDER BY
            CASE WHEN hasPendingDispatch = 1 OR status = 'DUE' THEN 0
                 WHEN status = 'SCHEDULED' THEN 1
                 WHEN status = 'PAUSED' THEN 2
                 ELSE 3 END,
            scheduledAtMillis ASC
        """
    )
    fun observeAll(): Flow<List<ScheduledMessageEntity>>

    @Query("SELECT * FROM scheduled_messages WHERE id = :id")
    fun observeById(id: Long): Flow<ScheduledMessageEntity?>

    @Query("SELECT * FROM scheduled_messages WHERE id = :id")
    suspend fun getById(id: Long): ScheduledMessageEntity?

    @Query("SELECT * FROM scheduled_messages WHERE status = 'SCHEDULED'")
    suspend fun getAllScheduledOnce(): List<ScheduledMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScheduledMessageEntity): Long

    @Update
    suspend fun update(entity: ScheduledMessageEntity)

    @Query("DELETE FROM scheduled_messages WHERE id = :id")
    suspend fun deleteById(id: Long)
}
