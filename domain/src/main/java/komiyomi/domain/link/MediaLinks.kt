package komiyomi.domain.link

/** Interactor for [MediaLink]s; picks the anime or manga database with [isAnime]. */
class MediaLinks(
    private val animeRepository: AnimeMediaLinkRepository,
    private val mangaRepository: MangaMediaLinkRepository,
) {

    private fun repo(isAnime: Boolean): MediaLinkRepository =
        if (isAnime) animeRepository else mangaRepository

    suspend fun get(isAnime: Boolean, trackerId: Long, remoteId: Long): MediaLink? =
        repo(isAnime).getByRemoteId(trackerId, remoteId)

    suspend fun getByEntry(isAnime: Boolean, entryId: Long): List<MediaLink> =
        repo(isAnime).getByEntryId(entryId)

    suspend fun getFavoriteLinks(isAnime: Boolean, trackerId: Long): List<MediaLink> =
        repo(isAnime).getFavoriteLinks(trackerId)

    suspend fun save(isAnime: Boolean, link: MediaLink) = repo(isAnime).upsert(link)

    suspend fun delete(isAnime: Boolean, trackerId: Long, remoteId: Long) =
        repo(isAnime).delete(trackerId, remoteId)
}
