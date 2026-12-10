package komiyomi.tracking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.domain.track.anime.model.toDbTrack
import eu.kanade.domain.track.anime.model.toDomainTrack
import eu.kanade.domain.track.manga.model.toDbTrack
import eu.kanade.domain.track.manga.model.toDomainTrack
import eu.kanade.tachiyomi.data.track.TrackerManager
import komiyomi.ui.KomiBottomSheet
import komiyomi.ui.rememberKomiHaptics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.domain.track.manga.interactor.InsertMangaTrack
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.roundToInt

/**
 * "Finished? Rate it": after the last chapter / episode is sent to a tracker and the title has no
 * score yet, a small sheet asks for one (1–10, turned into the tracker's own score format).
 */
object KomiRatePrompt {

    data class Request(
        val isManga: Boolean,
        val entryId: Long,
        val trackId: Long,
        val trackerId: Long,
        val title: String,
    )

    val request = MutableStateFlow<Request?>(null)

    /** Called by TrackChapter / TrackEpisode after a successful update. */
    fun offer(
        isManga: Boolean,
        entryId: Long,
        trackId: Long,
        trackerId: Long,
        title: String,
        progress: Double,
        total: Long,
        score: Double,
    ) {
        if (total <= 0 || progress < total || score > 0.0) return
        if (request.value?.entryId == entryId) return
        request.value = Request(isManga, entryId, trackId, trackerId, title)
    }

    suspend fun save(req: Request, value: Int) = withIOContext {
        val tracker = Injekt.get<TrackerManager>().get(req.trackerId) ?: return@withIOContext
        try {
            if (req.isManga) {
                val track = Injekt.get<GetMangaTracks>().await(req.entryId).firstOrNull { it.id == req.trackId }
                    ?: return@withIOContext
                val service = tracker.mangaService
                val db = track.toDbTrack()
                service.setRemoteScore(db, scoreString(service.getScoreList(), value))
                db.toDomainTrack()?.let { Injekt.get<InsertMangaTrack>().await(it) }
            } else {
                val track = Injekt.get<GetAnimeTracks>().await(req.entryId).firstOrNull { it.id == req.trackId }
                    ?: return@withIOContext
                val service = tracker.animeService
                val db = track.toDbTrack()
                service.setRemoteScore(db, scoreString(service.getScoreList(), value))
                db.toDomainTrack()?.let { Injekt.get<InsertAnimeTrack>().await(it) }
            }
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Rate prompt: could not save the score" }
        }
    }

    /** 1–10 → the tracker's score list (0–10, 0–100, 5 stars, smileys…). Index 0 is "no score". */
    private fun scoreString(list: List<String>, value: Int): String {
        val index = (value * (list.size - 1) / 10.0).roundToInt().coerceIn(1, list.size - 1)
        return list[index]
    }
}

/** Shows the rate sheet when [KomiRatePrompt] has a request. Lives at the app root. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KomiRatePromptHost() {
    val req by KomiRatePrompt.request.collectAsStateWithLifecycle()
    val current = req ?: return
    val scope = rememberCoroutineScope()
    val haptics = rememberKomiHaptics()
    var score by remember(current) { mutableIntStateOf(0) }
    val dismiss = { KomiRatePrompt.request.value = null }

    KomiBottomSheet(onDismissRequest = dismiss) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            Text(
                text = stringResource(KMR.strings.rate_prompt_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = current.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..10).forEach { value ->
                    FilterChip(
                        selected = score == value,
                        onClick = {
                            haptics.tick()
                            score = value
                        },
                        label = { Text(value.toString()) },
                        shape = CircleShape,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            ) {
                FilledTonalButton(onClick = dismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(KMR.strings.rate_prompt_skip))
                }
                Button(
                    onClick = {
                        haptics.confirm()
                        scope.launch { KomiRatePrompt.save(current, score) }
                        dismiss()
                    },
                    enabled = score > 0,
                    modifier = Modifier.weight(2f),
                ) {
                    Text(stringResource(MR.strings.action_save))
                }
            }
        }
    }
}
