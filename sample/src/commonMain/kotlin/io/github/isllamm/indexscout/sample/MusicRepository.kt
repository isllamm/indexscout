package io.github.isllamm.indexscout.sample

class MusicRepository(private val dao: MusicDao) {
    suspend fun playlistsWith(song: Song): List<Long> = dao.playlistsWith(song.id)
}
