package komiyomi

import eu.kanade.tachiyomi.BuildConfig

/**
 * Komiyomi-wide links and identifiers, kept in one place so they are easy to change.
 */
object KomiyomiLinks {
    /** GitHub repo: app updates, issue links and the tracker User-Agent point here. */
    const val GITHUB_REPO = "komiyomi-app/komiyomi"
    const val GITHUB_URL = "https://github.com/$GITHUB_REPO"

    /** Legal pages, served by GitHub Pages from the komiyomi-app.github.io repo. */
    const val WEBSITE_URL = "https://komiyomi-app.github.io"
    const val PRIVACY_POLICY_URL = "$WEBSITE_URL/privacy.html"
    const val TERMS_URL = "$WEBSITE_URL/terms.html"

    /** User-Agent sent to tracker APIs, so trackers see Komiyomi (not Aniyomi). */
    val TRACKER_USER_AGENT: String
        get() = "Komiyomi v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})"

    /** Custom URL scheme, e.g. komiyomi://add-repo?url=… and komiyomi://anilist-auth */
    const val DEEP_LINK_SCHEME = "komiyomi"

    /**
     * AniList OAuth client ID. Register an app at https://anilist.co/settings/developer
     * with redirect URL [ANILIST_REDIRECT_URI] and paste its numeric ID here.
     */
    // TODO(komiyomi): paste the AniList client ID once the app is registered.
    const val ANILIST_CLIENT_ID = "59616"
    const val ANILIST_REDIRECT_URI = "$DEEP_LINK_SCHEME://anilist-auth"

    /*
     * MyAnimeList, Shikimori, Bangumi, Simkl: paste your own OAuth app here (redirect
     * komiyomi://<tracker>-auth). While empty, Aniyomi's registered apps are used instead.
     * Steps: docs/guide/07-accounts-and-publishing.md.
     */
    const val MAL_CLIENT_ID = ""
    const val SHIKIMORI_CLIENT_ID = ""
    const val SHIKIMORI_CLIENT_SECRET = ""
    const val BANGUMI_CLIENT_ID = ""
    const val BANGUMI_CLIENT_SECRET = ""
    const val SIMKL_CLIENT_ID = ""
    const val SIMKL_CLIENT_SECRET = ""

    /**
     * MangaBaka OAuth client ID (public PKCE client, no secret). Register an app on
     * https://mangabaka.org with redirect URL [MANGABAKA_REDIRECT_URI].
     */
    const val MANGABAKA_CLIENT_ID = "CnvidfIboFNLezZqmIvINgDXYxzeThjt"
    const val MANGABAKA_REDIRECT_URI = "$DEEP_LINK_SCHEME://mangabaka-auth"

    /**
     * Hikka OAuth client. Register a client on https://hikka.io with redirect URL
     * [HIKKA_REDIRECT_URI] and scopes "readlist,read:user-details"; paste its reference (UUID) and secret.
     */
    const val HIKKA_CLIENT_REFERENCE = "32690213-989c-419e-bc54-5972ef755e74"

    @Suppress("ktlint:standard:max-line-length")
    const val HIKKA_CLIENT_SECRET =
        "Y4bid20TfmGaUv7V3J7XBvBrJUAveIAhPJsE33_K0J-mjomRO1-XJipB9alJnalgiYPXkSyL6oBimfpIlSMy5DwDQwpZwHbDG9Xou8ytNLM9HRCXkZHJ2kJFTr-1gWaT"
    const val HIKKA_REDIRECT_URI = "$DEEP_LINK_SCHEME://hikka-auth"

    /**
     * C25: Google OAuth client for Drive sync. Create an *Android* client in Google Cloud Console (Drive API
     * enabled, scopes drive.file + drive.appdata, "Custom URI scheme" on) and paste its ID here.
     * Users can also paste their own client ID in Settings → Data and storage → Sync (it wins over this).
     * While both are blank, the Google Drive option shows "Google Drive client ID not set" and is disabled.
     */
    // Release client (app.komiyomi). Android clients have no secret. Debug builds: paste their own ID in the Sync screen.
    const val GOOGLE_DRIVE_CLIENT_ID = "623349981105-vjb1m34435jneqacvo0fhtefs5hehdkp.apps.googleusercontent.com"
    const val GOOGLE_DRIVE_CLIENT_SECRET = ""

    /**
     * Redirect after Google sign-in. Google's Android OAuth clients only accept a custom scheme equal to
     * the package name, so this follows the build's app ID (app.komiyomi, app.komiyomi.debug, …).
     * Matching intent filter: GoogleDriveLoginActivity in AndroidManifest.xml (scheme = ${applicationId}).
     */
    val GOOGLE_DRIVE_REDIRECT_URI: String
        get() = "${BuildConfig.APPLICATION_ID}:/oauth2redirect"
}
