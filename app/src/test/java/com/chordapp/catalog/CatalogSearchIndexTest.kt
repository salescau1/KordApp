package com.chordapp.catalog

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@RunWith(RobolectricTestRunner::class)
class CatalogSearchIndexTest {
    private lateinit var db: CatalogDatabase
    private lateinit var searchIndex: CatalogSearchIndex

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assetStream = File("../app/src/test/resources/catalog_test.db")
        if (!assetStream.exists()) {
            throw IllegalStateException("catalog_test.db not found")
        }
        val dbFile = File(context.cacheDir, "catalog_search_idx_test.db")
        Files.copy(assetStream.toPath(), dbFile.toPath(), StandardCopyOption.REPLACE_EXISTING)

        db = Room.databaseBuilder(
            context,
            CatalogDatabase::class.java,
            dbFile.absolutePath
        )
            .allowMainThreadQueries()
            .build()

        context.deleteDatabase("search_index_unit_test.db")
        searchIndex = CatalogSearchIndex(context, dbName = "search_index_unit_test.db")
        searchIndex.ensureBuilt(db.openHelper.readableDatabase)
    }

    @After
    fun teardown() {
        searchIndex.close()
        db.close()
    }

    @Test
    fun ftsIndexMatchesStandardPrefixAndMultiWordQueries() {
        assertTrue(searchIndex.isReady())

        val perfect = searchIndex.searchSongs("perfect", limit = 20)
        assertTrue("Expected FTS results for 'perfect'", perfect.isNotEmpty())
        assertTrue(perfect.any { it.title.contains("perfect", ignoreCase = true) })

        val multiWordReversed = searchIndex.searchSongs("perfect sheeran", limit = 20)
        assertTrue(
            "Expected reversed multi-word 'perfect sheeran' to match Ed Sheeran - Perfect",
            multiWordReversed.any {
                it.title.contains("perfect", ignoreCase = true) &&
                    it.artistName.contains("sheeran", ignoreCase = true)
            }
        )
    }

    @Test
    fun singleCharacterAndSubstringFallbackReturnResults() {
        val singleCharSongs = searchIndex.searchSongs("p", limit = 10)
        assertTrue(singleCharSongs.isNotEmpty())

        val singleCharArtists = searchIndex.searchArtists("e", limit = 10)
        assertTrue(singleCharArtists.isNotEmpty())

        // Mid-word substring fallback ("rfec" inside "Perfect")
        val substringFallback = searchIndex.searchSongs("rfec", limit = 10)
        assertTrue(
            "Expected substring fallback for 'rfec' to find 'Perfect'",
            substringFallback.any { it.title.contains("perfect", ignoreCase = true) }
        )
    }

    @Test
    fun apostropheAndDiacriticsTokensNormalizeCleanly() {
        val tokens = CatalogSearchIndex.extractQueryTokens("I'm Yours • Beyoncé")
        assertEquals(listOf("im", "yours", "beyonce"), tokens)
    }

    @Test
    fun repositoryUsesSearchIndexWhenReady() = runBlocking {
        val repo = com.chordapp.repositories.CatalogRepository(
            daoProvider = { db.catalogDao() },
            searchIndexProvider = { searchIndex }
        )
        val songs = repo.searchSongs("ed sheeran", limit = 20)
        assertTrue(songs.any { it.artistName.contains("Sheeran", ignoreCase = true) })
        val artists = repo.searchArtists("sheeran", limit = 5)
        assertTrue(artists.any { it.artistName.contains("Sheeran", ignoreCase = true) })
    }
}
