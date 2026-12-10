package komiyomi.data.link

import komiyomi.domain.link.AnimeMediaLinkRepository
import komiyomi.domain.link.MangaMediaLinkRepository
import komiyomi.domain.link.MediaLink
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler

private fun mapLink(trackerId: Long, remoteId: Long, entryId: Long, sourceId: Long) =
    MediaLink(trackerId = trackerId, remoteId = remoteId, entryId = entryId, sourceId = sourceId)

class AnimeMediaLinkRepositoryImpl(
    private val handler: AnimeDatabaseHandler,
) : AnimeMediaLinkRepository {

    override suspend fun getByRemoteId(trackerId: Long, remoteId: Long): MediaLink? {
        return handler.awaitOneOrNull { komi_media_linkQueries.getByRemoteId(trackerId, remoteId, ::mapLink) }
    }

    override suspend fun getByEntryId(entryId: Long): List<MediaLink> {
        return handler.awaitList { komi_media_linkQueries.getByEntryId(entryId, ::mapLink) }
    }

    override suspend fun getFavoriteLinks(trackerId: Long): List<MediaLink> {
        return handler.awaitList { komi_media_linkQueries.getFavoriteLinks(trackerId, ::mapLink) }
    }

    override suspend fun upsert(link: MediaLink) {
        handler.await {
            komi_media_linkQueries.upsert(
                trackerId = link.trackerId,
                remoteId = link.remoteId,
                entryId = link.entryId,
                sourceId = link.sourceId,
                createdAt = System.currentTimeMillis(),
            )
        }
    }

    override suspend fun delete(trackerId: Long, remoteId: Long) {
        handler.await { komi_media_linkQueries.deleteByRemoteId(trackerId, remoteId) }
    }
}

class MangaMediaLinkRepositoryImpl(
    private val handler: MangaDatabaseHandler,
) : MangaMediaLinkRepository {

    override suspend fun getByRemoteId(trackerId: Long, remoteId: Long): MediaLink? {
        return handler.awaitOneOrNull { komi_media_linkQueries.getByRemoteId(trackerId, remoteId, ::mapLink) }
    }

    override suspend fun getByEntryId(entryId: Long): List<MediaLink> {
        return handler.awaitList { komi_media_linkQueries.getByEntryId(entryId, ::mapLink) }
    }

    override suspend fun getFavoriteLinks(trackerId: Long): List<MediaLink> {
        return handler.awaitList { komi_media_linkQueries.getFavoriteLinks(trackerId, ::mapLink) }
    }

    override suspend fun upsert(link: MediaLink) {
        handler.await {
            komi_media_linkQueries.upsert(
                trackerId = link.trackerId,
                remoteId = link.remoteId,
                entryId = link.entryId,
                sourceId = link.sourceId,
                createdAt = System.currentTimeMillis(),
            )
        }
    }

    override suspend fun delete(trackerId: Long, remoteId: Long) {
        handler.await { komi_media_linkQueries.deleteByRemoteId(trackerId, remoteId) }
    }
}
