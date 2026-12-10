@file:Suppress("PropertyName")

package eu.kanade.tachiyomi.source.model

import kotlinx.serialization.json.JsonObject
import java.io.Serializable

interface SChapter : Serializable {

    var url: String

    var name: String

    var date_upload: Long

    var chapter_number: Float

    var scanlator: String?

    // KOMI --> lib 1.6: free-form data a source can keep with the entry.
    // Not saved to the database yet, so it only lives as long as this object.
    // Default accessors keep other implementations (e.g. DB models) compiling.

    /**
     * @since extensions-lib 1.6
     */
    var memo: JsonObject
        get() = JsonObject(emptyMap())
        set(@Suppress("UNUSED_PARAMETER") value) {}
    // KOMI <--

    fun copyFrom(other: SChapter) {
        name = other.name
        url = other.url
        date_upload = other.date_upload
        chapter_number = other.chapter_number
        scanlator = other.scanlator
        // KOMI -->
        memo = other.memo
        // KOMI <--
    }

    companion object {
        fun create(): SChapter {
            return SChapterImpl()
        }
    }
}
