package komiyomi.catalog

import komiyomi.match.MatchBinder

/**
 * "Hide titles in my library" for Discover and Search filters. Results come from AniList or
 * MyAnimeList (media.trackerId); one counts as in the library when it's linked to a library entry (the title page's "In library").
 */
suspend fun List<CatalogMedia>.komiWithoutLibrary(isManga: Boolean): List<CatalogMedia> {
    val binder = MatchBinder()
    return filter { media ->
        !binder.isInLibrary(isAnime = !isManga, remoteId = media.id, trackerId = media.trackerId)
    }
}
