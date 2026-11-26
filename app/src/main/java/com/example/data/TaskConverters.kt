package com.example.data

import androidx.room.TypeConverter
import com.example.model.TaskStatus

class TaskConverters {
    @TypeConverter
    fun fromTaskStatus(status: TaskStatus): String = status.name

    @TypeConverter
    fun toTaskStatus(value: String): TaskStatus =
        runCatching { TaskStatus.valueOf(value) }.getOrDefault(TaskStatus.SCHEDULED)
}
