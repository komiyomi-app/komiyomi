package komiyomi.domain.link

/**
 * Komiyomi: remembers which local library entry the user picked for a tracker title.
 *
 * @param trackerId tracker that owns [remoteId] (e.g. AniList).
 * @param remoteId the title's id on that tracker.
 * @param entryId local anime id or manga id (depends on which database it lives in).
 * @param sourceId the extension source the user picked ("preferred source").
 */
data class MediaLink(
    val trackerId: Long,
    val remoteId: Long,
    val entryId: Long,
    val sourceId: Long,
)

/** Same API for both databases; the two sub-interfaces only exist so Injekt can tell them apart. */
interface MediaLinkRepository {
    suspend fun getByRemoteId(trackerId: Long, remoteId: Long): MediaLink?
    suspend fun getByEntryId(entryId: Long): List<MediaLink>

    /** Links of library (favorite) entries for [trackerId], newest first. */
    suspend fun getFavoriteLinks(trackerId: Long): List<MediaLink>
    suspend fun upsert(link: MediaLink)
    suspend fun delete(trackerId: Long, remoteId: Long)
}

interface AnimeMediaLinkRepository : MediaLinkRepository

interface MangaMediaLinkRepository : MediaLinkRepository
