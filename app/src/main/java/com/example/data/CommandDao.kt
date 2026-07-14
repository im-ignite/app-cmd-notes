package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CommandDao {
    @Query("SELECT * FROM commands ORDER BY createdAt DESC")
    fun getAllCommands(): Flow<List<Command>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertCommand(command: Command)

    @Update
    fun updateCommand(command: Command)

    @Query("DELETE FROM commands WHERE id = :id")
    fun deleteCommandById(id: String)
}
