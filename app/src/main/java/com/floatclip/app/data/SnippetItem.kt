package com.floatclip.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "snippet_items")
data class SnippetItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
