@file:Suppress("PropertyName")

package eu.kanade.tachiyomi.source.model

import kotlinx.serialization.json.JsonObject
import kotlin.jvm.Transient

class SChapterImpl : SChapter {

    override lateinit var url: String

    override lateinit var name: String

    override var date_upload: Long = 0

    override var chapter_number: Float = -1f

    override var scanlator: String? = null

    // KOMI --> lib 1.6 memo (transient: JsonObject is not java.io.Serializable)
    @Transient
    private var memoValue: JsonObject? = null
    override var memo: JsonObject
        get() = memoValue ?: JsonObject(emptyMap())
        set(value) {
            memoValue = value
        }
    // KOMI <--
}
