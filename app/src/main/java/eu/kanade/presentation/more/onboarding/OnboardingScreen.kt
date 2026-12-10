package eu.kanade.presentation.more.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import komiyomi.onboarding.KomiChooseTrackerStep
import komiyomi.onboarding.KomiOnboardingScaffold
import komiyomi.onboarding.KomiWelcomeStep
import komiyomi.onboarding.KomiWhyTrackersStep
import soup.compose.material.motion.animation.materialSharedAxisX
import soup.compose.material.motion.animation.rememberSlideDistance
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    onRestoreBackup: () -> Unit,
) {
    val slideDistance = rememberSlideDistance()

    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    val steps = remember {
        listOf(
            // KOMI --> tracker-first steps before the upstream ones
            KomiWelcomeStep(),
            KomiWhyTrackersStep(),
            KomiChooseTrackerStep(onContinueAsGuest = { currentStep++ }),
            // KOMI <--
            ThemeStep(),
            StorageStep(),
            PermissionStep(),
            GuidesStep(onRestoreBackup = onRestoreBackup),
        )
    }
    val isLastStep = currentStep == steps.lastIndex

    BackHandler(enabled = currentStep != 0, onBack = { currentStep-- })

    // KOMI --> Material 3 Expressive frame instead of the plain InfoScreen
    KomiOnboardingScaffold(
        icon = Icons.Outlined.RocketLaunch,
        heading = stringResource(MR.strings.onboarding_heading),
        subtitle = stringResource(MR.strings.onboarding_description),
        stepCount = steps.size,
        currentStep = currentStep,
        nextText = stringResource(
            if (isLastStep) {
                MR.strings.onboarding_action_finish
            } else {
                MR.strings.onboarding_action_next
            },
        ),
        canGoNext = steps[currentStep].isComplete,
        onNext = {
            if (isLastStep) {
                onComplete()
            } else {
                currentStep++
            }
        },
        backText = stringResource(KMR.strings.onboarding_back),
        onBack = if (currentStep != 0) ({ currentStep-- }) else null,
    ) {
        AnimatedContent(
            targetState = currentStep,
            transitionSpec = {
                materialSharedAxisX(
                    forward = targetState > initialState,
                    slideDistance = slideDistance,
                )
            },
            label = "stepContent",
        ) {
            steps[it].Content()
        }
    }
    // KOMI <--
}
