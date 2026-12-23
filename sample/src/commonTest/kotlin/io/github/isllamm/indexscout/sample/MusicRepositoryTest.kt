package io.github.isllamm.indexscout.sample

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.isllamm.indexscout.IndexScout
import io.github.isllamm.indexscout.assertHealthy
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MusicRepositoryTest {
    private val scout = IndexScout(BundledSQLiteDriver())
    private val db = Room.inMemoryDatabaseBuilder<MusicDatabase>().setDriver(scout).build()
    private val repository = MusicRepository(db.music())

    @AfterTest
    fun close() = db.close()

    /** Remove `Index("songId")` from [PlaylistSong] to see what a missing index looks like. */
    @Test
    fun findingThePlaylistsOfASongNeedsNoNewIndex() = runTest {
        val entries = listOf(PlaylistSong(playlistId = 1, songId = 7), PlaylistSong(playlistId = 2, songId = 7))
        db.music().addToPlaylists(entries)

        val playlists = scout.assertHealthy { repository.playlistsWith(Song(id = 7, title = "Song")) }

        assertEquals(listOf(1L, 2L), playlists)
    }
}
