package komiyomi.entry

private val longChapterRegex = Regex(
    """^\s*(?:chapter|chap\.?|ch\.?)\s*(\d+(?:\.\d+)?)(.*)$""",
    RegexOption.IGNORE_CASE,
)
private val episodeRegex = Regex("""^\s*(?:episode|ep\.?)\s*(\d+(?:\.\d+)?)(.*)$""", RegexOption.IGNORE_CASE)

/**
 * Title page B: shorter chapter/episode names in lists. "Chapter 53.0" → "Ch. 53",
 * "Chapter 12.5 - The duel" → "Ch. 12.5 - The duel", "Episode 4" → "Ep. 4".
 * Names that don't start with a chapter/episode word stay as they are.
 */
fun komiShortItemName(name: String): String {
    longChapterRegex.matchEntire(name)?.let { return "Ch. " + trimNumber(it.groupValues[1]) + it.groupValues[2] }
    episodeRegex.matchEntire(name)?.let { return "Ep. " + trimNumber(it.groupValues[1]) + it.groupValues[2] }
    return name
}

private fun trimNumber(number: String): String =
    if ('.' in number) number.trimEnd('0').trimEnd('.') else number
