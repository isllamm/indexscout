package io.github.isllamm.indexscout.sample

import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor

@Entity(tableName = "song")
data class Song(@PrimaryKey val id: Long, val title: String)

/** The primary key starts with the playlist, so finding the playlists of a song needs an index on [songId]. */
@Entity(tableName = "playlist_song", primaryKeys = ["playlistId", "songId"], indices = [Index("songId")])
data class PlaylistSong(val playlistId: Long, val songId: Long)

@Dao
interface MusicDao {
    @Insert
    suspend fun addToPlaylists(entries: List<PlaylistSong>)

    @Query("SELECT playlistId FROM playlist_song WHERE songId = :songId")
    suspend fun playlistsWith(songId: Long): List<Long>
}

@Database(entities = [Song::class, PlaylistSong::class], version = 1, exportSchema = false)
@ConstructedBy(MusicDatabaseConstructor::class)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun music(): MusicDao
}

// Room generates the actual object for each platform.
@Suppress("KotlinNoActualForExpect")
expect object MusicDatabaseConstructor : RoomDatabaseConstructor<MusicDatabase> {
    override fun initialize(): MusicDatabase
}
