package com.example.garden.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.garden.database.entities.SkipMarksEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SkipMarksDao {
    @Query("SELECT * FROM skip_marks WHERE source = :source LIMIT 1")
    fun observe(source: String): Flow<SkipMarksEntity?>

    @Query("SELECT * FROM skip_marks WHERE source = :source LIMIT 1")
    suspend fun get(source: String): SkipMarksEntity?

    @Upsert
    suspend fun upsert(marks: SkipMarksEntity)
}
