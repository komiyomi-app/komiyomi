package eu.kanade.tachiyomi.data.track.kavita

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class KavitaInterceptor(private val kavita: Kavita) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        // KOMI --> port Mihon 26358d5: log in per server, fail clearly
        val apiUrl = kavita.api.getApiFromUrl(originalRequest.url.toString())
        if (kavita.authentications?.getToken(apiUrl) == null) {
            kavita.loadOAuth(apiUrl)
        }
        val jwtToken = kavita.authentications?.getToken(apiUrl)
            ?: throw IOException("Could not log in to the Kavita server at $apiUrl")
        // KOMI <--

        // Add the authorization header to the original request.
        val authRequest = originalRequest.newBuilder()
            .addHeader("Authorization", "Bearer $jwtToken")
            .header("User-Agent", komiyomi.KomiyomiLinks.TRACKER_USER_AGENT) // KOMI
            .build()

        return chain.proceed(authRequest)
    }
}
