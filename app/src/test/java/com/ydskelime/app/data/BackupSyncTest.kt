package com.ydskelime.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupSyncTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = Repository(ctx, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun exportAndImportRoundTripPreservesProgressAndUserWords() = runBlocking {
        repo.ensureInitialized()
        val firstWord = repo.pool().first()
        repo.setFavorite(firstWord.id, true)
        repo.setStuck(firstWord.id, true)
        val saved = repo.saveUserWord(null, "serendipity", "şans eseri güzel buluş", "Finding it was pure serendipity.", null)
        assertTrue(saved is SaveResult.Saved)
        val userId = (saved as SaveResult.Saved).id
        repo.createUserStudy("Web Destem", listOf(firstWord.id, userId))

        val exportedJson = repo.exportBackupJson()
        assertTrue(exportedJson.contains("serendipity"))
        assertTrue(exportedJson.contains("Web Destem"))

        // Yeni temiz veritabanına (Web/Supabase'ten dönen JSON senaryosu) aktar
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db2 = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            val repo2 = Repository(ctx, db2)
            val summary = repo2.importBackupJson(exportedJson)
            assertEquals(1, summary.userWordsAdded)
            assertTrue(summary.progressMerged >= 1)
            assertEquals(1, summary.studiesAdded)

            val lists = repo2.reviewListsFlow().first()
            assertTrue(lists.favorite.any { it.id == firstWord.id })
            assertTrue(lists.stuck.any { it.id == firstWord.id })
            val userWords = repo2.userWordsFlow().first()
            assertTrue(userWords.any { it.word == "serendipity" })
            val studies = repo2.userStudiesFlow().first()
            assertTrue(studies.any { it.name == "Web Destem" })
        } finally {
            db2.close()
        }
    }
}
