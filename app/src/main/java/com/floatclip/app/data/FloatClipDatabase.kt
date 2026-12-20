package com.floatclip.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [ClipItem::class, SnippetItem::class],
    version = 1,
    exportSchema = false
)
abstract class FloatClipDatabase : RoomDatabase() {

    abstract fun dao(): FloatClipDao

    companion object {
        @Volatile
        private var instance: FloatClipDatabase? = null

        fun getInstance(context: Context): FloatClipDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FloatClipDatabase::class.java,
                    "floatclip.db"
                ).build().also { instance = it }
            }
        }
    }
}

/**
 * Small repository facade used by both the activity and the overlay service.
 * Keeping the capture/seed rules here prevents the two entry points from
 * drifting apart.
 */
class FloatClipRepository(context: Context) {

    private val dao: FloatClipDao = FloatClipDatabase.getInstance(context).dao()

    fun observeClips() = dao.observeClips()

    fun observeSnippets() = dao.observeSnippets()

    suspend fun captureClipboardText(rawText: String?): Boolean = writeMutex.withLock {
        val text = rawText?.trim().orEmpty()
        if (text.isEmpty()) return@withLock false

        val existing = dao.findClipByText(text)
        if (existing == null) {
            dao.insertClip(ClipItem(text = text)) != -1L
        } else {
            // Re-copying an older item makes it the newest item while
            // preserving whether the user pinned it.
            dao.updateClip(existing.copy(createdAt = System.currentTimeMillis()))
            true
        }
    }

    suspend fun setClipPinned(item: ClipItem, pinned: Boolean) {
        dao.updateClip(item.copy(isPinned = pinned))
    }

    suspend fun deleteClip(item: ClipItem) = dao.deleteClip(item)

    suspend fun clearUnpinnedClips() = dao.clearUnpinnedClips()

    suspend fun saveSnippet(item: SnippetItem) {
        val now = System.currentTimeMillis()
        if (item.id == 0L) {
            dao.insertSnippet(item.copy(createdAt = now, updatedAt = now))
        } else {
            dao.updateSnippet(item.copy(updatedAt = now))
        }
    }

    suspend fun deleteSnippet(item: SnippetItem) = dao.deleteSnippet(item)

    suspend fun ensureSampleSnippets() = writeMutex.withLock {
        if (dao.snippetCount() > 0) return@withLock

        val now = System.currentTimeMillis()
        dao.insertSnippets(
            listOf(
                SnippetItem(
                    title = "Friendly intro",
                    content = "Hi {{name}}, I wanted to talk about {{topic}}. " +
                        "Do you have a few minutes today?",
                    createdAt = now,
                    updatedAt = now
                ),
                SnippetItem(
                    title = "AI prompt starter",
                    content = "Act as an expert in {{topic}}. Explain it clearly, " +
                        "give practical examples, and finish with a short checklist.",
                    createdAt = now - 1_000L,
                    updatedAt = now - 1_000L
                ),
                SnippetItem(
                    title = "Thanks",
                    content = "Thank you so much — I really appreciate your help!",
                    createdAt = now - 2_000L,
                    updatedAt = now - 2_000L
                )
            )
        )
    }

    private companion object {
        // Shared across repository instances (activity, service, capture
        // activity) so capture/seed check-then-insert cannot race.
        val writeMutex = Mutex()
    }
}
