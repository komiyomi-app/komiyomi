// Ported from Mihon data/src/main/java/mihon/data/extension/model/NetworkExtensionStore.kt and
// data/src/main/java/mihon/data/extension/service/ExtensionStoreService.kt (extension store v2, "index.pb").
// Komiyomi keeps its manga repo list as is; this only reads repos that publish the new format.
@file:OptIn(ExperimentalSerializationApi::class)

package komiyomi.domain.extensionstore

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okio.buffer
import okio.gzip

@Serializable
data class NetworkMangaExtensionStore(
    @ProtoNumber(1) val name: String,
    @ProtoNumber(2) val badgeLabel: String,
    @ProtoNumber(3) val signingKey: String,
    @ProtoNumber(4) val contact: Contact,
    @ProtoNumber(5) val iconUrl: String? = null,
    @ProtoNumber(101) val extensionList: ExtensionList? = null,
    @ProtoNumber(102) val extensionListUrl: String? = null,
) {
    @Serializable
    data class Contact(
        @ProtoNumber(1) val website: String,
        @ProtoNumber(2) val discord: String? = null,
    )

    @Serializable
    data class ExtensionList(@ProtoNumber(1) val extensions: List<Extension> = emptyList())

    @Serializable
    data class Extension(
        @ProtoNumber(1) val name: String,
        @ProtoNumber(2) val packageName: String,
        @ProtoNumber(3) val resources: Resources,
        @ProtoNumber(4) val extensionLib: String,
        @ProtoNumber(5) val versionCode: Long,
        @ProtoNumber(6) val versionName: String,
        @ProtoNumber(7) val contentWarning: ContentWarning = ContentWarning.UNSPECIFIED,
        @ProtoNumber(8) val sources: List<Source> = emptyList(),
    )

    @Serializable
    data class Resources(
        @ProtoNumber(1) val apkUrl: String,
        @ProtoNumber(2) val iconUrl: String,
    )

    @Serializable
    data class Source(
        @ProtoNumber(1) val id: Long,
        @ProtoNumber(2) val name: String,
        @ProtoNumber(3) val language: String,
        @ProtoNumber(4) val homeUrl: String = "",
        @ProtoNumber(5) val mirrorUrls: List<String> = emptyList(),
        @ProtoNumber(7) val message: String? = null,
    )

    @Serializable
    enum class ContentWarning {
        @ProtoNumber(0)
        UNSPECIFIED,

        @ProtoNumber(1)
        SAFE,

        @ProtoNumber(2)
        MIXED,

        @ProtoNumber(3)
        NSFW,
    }
}

/** One extension from a store, with absolute APK and icon links. */
data class MangaStoreExtension(
    val extension: NetworkMangaExtensionStore.Extension,
    val apkUrl: String,
    val iconUrl: String,
)

/**
 * Reads manga extension stores in Mihon's v2 format.
 *
 * A repo is a v2 store when its saved address is the store file itself (e.g. ".../index.pb"), or when
 * its folder has a `repo.json` whose `index_v2` points to one (old index.min.json is then only a stub).
 */
class MangaExtensionStoreReader(
    private val client: OkHttpClient,
    private val json: Json,
) {
    private val protoBuf = ProtoBuf

    /** The v2 store file for [repoUrl], or null if the repo only has the old format. */
    suspend fun resolveStoreUrl(repoUrl: String): String? {
        if (isStoreFile(repoUrl)) return repoUrl
        return try {
            val body = client.newCall(GET("$repoUrl/repo.json")).awaitSuccess().use { it.body.string() }
            (json.parseToJsonElement(body) as? JsonObject)
                ?.get("index_v2")?.jsonPrimitive?.content
                ?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchStore(storeUrl: String): NetworkMangaExtensionStore {
        val bytes = client.newCall(GET(storeUrl)).awaitSuccess().use { response ->
            val source = response.body.source()
            val isGzip = source.peek().use { peeked ->
                try {
                    peeked.readShort().toInt() == 0x1f8b
                } catch (_: Exception) {
                    false
                }
            }
            (if (isGzip) source.gzip().buffer() else source).readByteArray()
        }
        return if (bytes.isNotEmpty() && bytes[0] == '{'.code.toByte()) {
            json.decodeFromString(NetworkMangaExtensionStore.serializer(), bytes.decodeToString())
        } else {
            protoBuf.decodeFromByteArray<NetworkMangaExtensionStore>(bytes)
        }
    }

    suspend fun fetchExtensions(storeUrl: String): List<MangaStoreExtension> {
        val store = fetchStore(storeUrl)
        val listUrl = store.extensionListUrl?.let { resolve(storeUrl, it) }
        val extensions = store.extensionList?.extensions
            ?: listUrl?.let { fetchStore(it).extensionList?.extensions }
            ?: emptyList()
        val baseUrl = listUrl ?: storeUrl
        return extensions.map {
            MangaStoreExtension(
                extension = it,
                apkUrl = resolve(baseUrl, it.resources.apkUrl),
                iconUrl = resolve(baseUrl, it.resources.iconUrl),
            )
        }
    }

    private fun resolve(base: String, link: String): String =
        base.toHttpUrlOrNull()?.resolve(link)?.toString() ?: link

    companion object {
        /** True when [url] names a file (e.g. ".../index.pb"), not a repo folder. */
        fun isStoreFile(url: String): Boolean {
            val last = url.toHttpUrlOrNull()?.pathSegments?.lastOrNull().orEmpty()
            return last.contains('.')
        }
    }
}
