package eu.kanade.presentation.more.onboarding

import android.content.ActivityNotFoundException
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.tachiyomi.util.system.isTvBox
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.onboarding.KomiStorageStepContent
import kotlinx.coroutines.flow.collectLatest
import tachiyomi.core.common.storage.AndroidStorageFolderProvider
import tachiyomi.domain.storage.service.StoragePreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal class StorageStep : OnboardingStep {

    private val storagePref = Injekt.get<StoragePreferences>().baseStorageDirectory()
    private val folderProvider = Injekt.get<AndroidStorageFolderProvider>()

    private var _isComplete by mutableStateOf(false)

    override val isComplete: Boolean
        get() = _isComplete

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val handler = LocalUriHandler.current

        val isTvBox = isTvBox(LocalContext.current)

        val pickStorageLocation = SettingsDataScreen.storageLocationPicker(storagePref)

        // KOMI --> 3A: illustrated step + in-app guide sheet (Material 3 Expressive)
        KomiStorageStepContent(
            locationText = SettingsDataScreen.storageLocationText(storagePref),
            isSet = isComplete,
            actionText = stringResource(
                if (isTvBox) {
                    AYMR.strings.onboarding_storage_action_create_folder
                } else {
                    MR.strings.onboarding_storage_action_select
                },
            ),
            onAction = {
                if (isTvBox) {
                    val storage = folderProvider.directory()
                    if (!storage.exists()) {
                        storage.mkdirs()
                    }
                    storagePref.set(storagePref.get())
                } else {
                    try {
                        pickStorageLocation.launch(null)
                    } catch (e: ActivityNotFoundException) {
                        context.toast(MR.strings.file_picker_error)
                    }
                }
            },
        )
        // KOMI <--

        LaunchedEffect(Unit) {
            storagePref.changes()
                .collectLatest { _isComplete = storagePref.isSet() }
        }
    }
}
