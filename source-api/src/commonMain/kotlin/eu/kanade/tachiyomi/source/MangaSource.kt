package eu.kanade.tachiyomi.source

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.util.awaitSingle
import rx.Observable

/**
 * A basic interface for creating a source. It could be an online source, a local source, etc.
 */
interface MangaSource {

    /**
     * ID for the source. Must be unique.
     */
    val id: Long

    /**
     * Name of the source.
     */
    val name: String

    val lang: String
        get() = ""

    /**
     * Get the updated details for a manga.
     *
     * @since extensions-lib 1.5
     * @param manga the manga to update.
     * @return the updated manga.
     */
    // KOMI --> lib 1.6 sources may only implement getMangaUpdate, so route through it.
    suspend fun getMangaDetails(manga: SManga): SManga {
        return getMangaUpdate(manga, emptyList(), fetchDetails = true, fetchChapters = false).manga
    }
    // KOMI <--

    /**
     * Get all the available chapters for a manga.
     *
     * @since extensions-lib 1.5
     * @param manga the manga to update.
     * @return the chapters for the manga.
     */
    // KOMI --> lib 1.6 sources may only implement getMangaUpdate, so route through it.
    suspend fun getChapterList(manga: SManga): List<SChapter> {
        return getMangaUpdate(manga, emptyList(), fetchDetails = false, fetchChapters = true).chapters
    }

    /**
     * Get the updated details and/or chapters for a manga in one call.
     * Ported from Mihon source-api Source.kt / CatalogueSource.kt @ 0ea2a8a.
     *
     * The default uses the RxJava API, so it never calls [getMangaDetails] or
     * [getChapterList] (no recursion). Lib 1.4/1.5 sources that override those
     * are still called directly by the app.
     *
     * @since extensions-lib 1.6
     */
    @Suppress("DEPRECATION")
    suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val newManga = if (fetchDetails) fetchMangaDetails(manga).awaitSingle() else manga
        val newChapters = if (fetchChapters) fetchChapterList(manga).awaitSingle() else chapters
        return SMangaUpdate(newManga, newChapters)
    }
    // KOMI <--

    /**
     * Get the list of pages a chapter has. Pages should be returned
     * in the expected order; the index is ignored.
     *
     * @since extensions-lib 1.5
     * @param chapter the chapter.
     * @return the pages for the chapter.
     */
    @Suppress("DEPRECATION")
    suspend fun getPageList(chapter: SChapter): List<Page> {
        return fetchPageList(chapter).awaitSingle()
    }

    @Deprecated(
        "Use the non-RxJava API instead",
        ReplaceWith("getMangaDetails"),
    )
    fun fetchMangaDetails(manga: SManga): Observable<SManga> =
        throw IllegalStateException("Not used")

    @Deprecated(
        "Use the non-RxJava API instead",
        ReplaceWith("getChapterList"),
    )
    fun fetchChapterList(manga: SManga): Observable<List<SChapter>> =
        throw IllegalStateException("Not used")

    @Deprecated(
        "Use the non-RxJava API instead",
        ReplaceWith("getPageList"),
    )
    fun fetchPageList(chapter: SChapter): Observable<List<Page>> =
        throw IllegalStateException("Not used")
}
