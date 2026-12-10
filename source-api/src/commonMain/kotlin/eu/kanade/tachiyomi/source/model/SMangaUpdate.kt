// Ported from Mihon source-api model/SMangaUpdate.kt @ 0ea2a8a (KOMI: extensions-lib 1.6)
package eu.kanade.tachiyomi.source.model

/**
 * Result of [eu.kanade.tachiyomi.source.MangaSource.getMangaUpdate].
 *
 * @since extensions-lib 1.6
 */
@Suppress("UNUSED")
class SMangaUpdate(val manga: SManga, val chapters: List<SChapter>)
