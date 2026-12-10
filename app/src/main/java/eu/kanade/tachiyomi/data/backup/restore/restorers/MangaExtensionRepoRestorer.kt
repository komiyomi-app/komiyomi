package eu.kanade.tachiyomi.data.backup.restore.restorers

import eu.kanade.tachiyomi.data.backup.models.BackupExtensionRepos
import mihon.domain.extensionrepo.manga.interactor.GetMangaExtensionRepo
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class MangaExtensionRepoRestorer(
    private val mangaHandler: MangaDatabaseHandler = Injekt.get(),
    private val getExtensionRepos: GetMangaExtensionRepo = Injekt.get(),
) {

    suspend operator fun invoke(
        backupRepo: BackupExtensionRepos,
    ) {
        // KOMI --> Mihon/SY backups store the repo as an index URL (".../repo.json");
        // Aniyomi's manga repos keep only the base URL.
        val baseUrl = backupRepo.baseUrl
            .removeSuffix("/repo.json")
            .removeSuffix("/index.min.json")
            .removeSuffix("/index.json")
        // KOMI <--
        val dbRepos = getExtensionRepos.getAll()
        val existingReposBySHA = dbRepos.associateBy { it.signingKeyFingerprint }
        val existingReposByUrl = dbRepos.associateBy { it.baseUrl }
        val urlExists = existingReposByUrl[baseUrl] // KOMI: normalized
        val shaExists = existingReposBySHA[backupRepo.signingKeyFingerprint]
        if (urlExists != null && urlExists.signingKeyFingerprint != backupRepo.signingKeyFingerprint) {
            error("Already Exists with different signing key fingerprint")
        } else if (shaExists != null) {
            error("${shaExists.name} has the same signing key fingerprint")
        } else {
            mangaHandler.await {
                extension_reposQueries.insert(
                    baseUrl, // KOMI: normalized
                    backupRepo.name,
                    backupRepo.shortName,
                    backupRepo.website,
                    backupRepo.signingKeyFingerprint,
                )
            }
        }
    }
}
