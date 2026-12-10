package mihon.domain.extensionrepo.service

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import komiyomi.domain.extensionstore.MangaExtensionStoreReader
import kotlinx.serialization.json.Json
import logcat.LogPriority
import mihon.domain.extensionrepo.model.ExtensionRepo
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat

class ExtensionRepoService(
    networkHelper: NetworkHelper,
    private val json: Json,
) {
    val client = networkHelper.client

    suspend fun fetchRepoDetails(
        repo: String,
    ): ExtensionRepo? {
        return withIOContext {
            try {
                // KOMI --> Mihon v2 store: the saved address is the store file (".../index.pb")
                if (MangaExtensionStoreReader.isStoreFile(repo)) return@withIOContext fetchStoreDetails(repo)
                // KOMI <--
                with(json) {
                    client.newCall(GET("$repo/repo.json"))
                        .awaitSuccess()
                        .parseAs<ExtensionRepoMetaDto>()
                        .toExtensionRepo(baseUrl = repo)
                }
            } catch (e: Exception) {
                // KOMI --> repo.json may itself be a v2 store (JSON form)
                runCatching { fetchStoreDetails("$repo/repo.json") }.getOrNull()?.let { return@withIOContext it }
                // KOMI <--
                logcat(LogPriority.ERROR, e) { "Failed to fetch repo details" }
                null
            }
        }
    }

    // KOMI --> name, badge and signing key of a v2 store file
    private suspend fun fetchStoreDetails(storeUrl: String): ExtensionRepo {
        val store = MangaExtensionStoreReader(client, json).fetchStore(storeUrl)
        return ExtensionRepo(
            baseUrl = storeUrl,
            name = store.name,
            shortName = store.badgeLabel,
            website = store.contact.website,
            signingKeyFingerprint = store.signingKey,
        )
    }
    // KOMI <--
}
