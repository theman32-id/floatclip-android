package com.floatclip.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FloatClipDao {

    @Query(
        """
        SELECT * FROM clip_items
        ORDER BY isPinned DESC, createdAt DESC
        """
    )
    fun observeClips(): Flow<List<ClipItem>>

    @Query("SELECT * FROM clip_items WHERE text = :text LIMIT 1")
    suspend fun findClipByText(text: String): ClipItem?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertClip(item: ClipItem): Long

    @Update
    suspend fun updateClip(item: ClipItem)

    @Delete
    suspend fun deleteClip(item: ClipItem)

    @Query("DELETE FROM clip_items WHERE isPinned = 0")
    suspend fun clearUnpinnedClips()

    @Query(
        """
        SELECT * FROM snippet_items
        ORDER BY updatedAt DESC, title COLLATE NOCASE ASC
        """
    )
    fun observeSnippets(): Flow<List<SnippetItem>>

    @Query("SELECT COUNT(*) FROM snippet_items")
    suspend fun snippetCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnippet(item: SnippetItem): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnippets(items: List<SnippetItem>)

    @Update
    suspend fun updateSnippet(item: SnippetItem)

    @Delete
    suspend fun deleteSnippet(item: SnippetItem)
}
