@file:Suppress("PropertyName")

package eu.kanade.tachiyomi.source.model

import kotlinx.serialization.json.JsonObject
import kotlin.jvm.Transient

class SMangaImpl : SManga {

    override lateinit var url: String

    override var title: String = "" // KOMI: port Mihon 73c521f

    override var artist: String? = null

    override var author: String? = null

    override var description: String? = null

    override var genre: String? = null

    override var status: Int = 0

    override var thumbnail_url: String? = null

    override var update_strategy: UpdateStrategy = UpdateStrategy.ALWAYS_UPDATE

    override var initialized: Boolean = false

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
