package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "commands")
data class Command(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val command: String,
    val description: String?,
    val tags: List<String>,
    val titleIsAuto: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
    val aiInsight: String? = null
)
