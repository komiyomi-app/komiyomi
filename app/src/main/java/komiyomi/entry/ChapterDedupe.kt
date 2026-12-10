package komiyomi.entry

import eu.kanade.tachiyomi.ui.entries.manga.ChapterList

/**
 * Shows one copy per chapter number when a source lists the same chapter from several
 * scanlators. Preference order for the copy that stays visible:
 * 1. the scanlator of the chapter you touched most recently (read or started), then
 * 2. the newest upload.
 * Chapters without a recognised number are never merged. The original order is kept.
 */
fun List<ChapterList.Item>.komiDedupeChapters(): List<ChapterList.Item> {
    if (size < 2) return this
    val lastScanlator = asSequence()
        .map { it.chapter }
        .filter { it.read || it.lastPageRead > 0 }
        .maxByOrNull { it.lastModifiedAt }
        ?.scanlator

    val keep = HashSet<Long>()
    asSequence()
        .filter { it.chapter.isRecognizedNumber }
        .groupBy { it.chapter.chapterNumber }
        .values
        .forEach { copies ->
            val chosen = copies.firstOrNull { lastScanlator != null && it.chapter.scanlator == lastScanlator }
                ?: copies.maxBy { it.chapter.dateUpload }
            keep += chosen.chapter.id
        }
    return filter { !it.chapter.isRecognizedNumber || it.chapter.id in keep }
}
