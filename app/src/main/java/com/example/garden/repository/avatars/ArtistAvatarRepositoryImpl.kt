package com.example.garden.repository.avatars

import com.example.garden.database.dao.ArtistAvatarDao
import com.example.garden.database.entities.ArtistAvatarEntity
import com.example.garden.database.entities.ImageData
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.stream.StreamRepository
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val LIFETIME = 30.days

class ArtistAvatarRepositoryImpl(
    private val dao: ArtistAvatarDao,
    private val musicWebRepository: MusicWebRepository,
    private val streamRepository: StreamRepository,
    private val now: () -> Long = System::currentTimeMillis
) : ArtistAvatarRepository {

    private val locks = ConcurrentHashMap<String, Mutex>()

    private val oldest: Long get() = now() - LIFETIME.inWholeMilliseconds

    override suspend fun getKnown(mbid: String): ImageData? = dao.get(mbid, oldest)?.toImage()

    override suspend fun find(mbid: String): ImageData? = locks.getOrPut(mbid) { Mutex() }.withLock {
        dao.get(mbid, oldest)?.let { return@withLock it.toImage() }
        val channel = musicWebRepository.getYouTubeChannel(mbid).getOrElse { return@withLock null }
        val url = channel?.let { streamRepository.getChannelAvatar(it).getOrElse { return@withLock null } }
        ArtistAvatarEntity(mbid = mbid, url = url, savedAt = now()).also { dao.upsert(it) }.toImage()
    }

    override suspend fun deleteOld() = dao.deleteOld(before = oldest)

    private fun ArtistAvatarEntity.toImage(): ImageData? = url?.let { ImageData.Url(it) }
}
