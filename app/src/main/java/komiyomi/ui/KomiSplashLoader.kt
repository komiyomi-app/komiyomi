package komiyomi.ui

import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.drawable.Animatable
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedVectorDrawable
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnticipateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx

/**
 * Splash design A: after the system splash (a still picture on Android 11 and older), the same
 * screen with the badge morphing and turning until the app is ready. Plain views and an animated
 * vector, so it keeps moving while the main thread is busy starting the app.
 * Ends with the splash exit: the badge dips, grows and turns while the screen fades.
 */
class KomiSplashLoader private constructor(
    private val root: FrameLayout,
    private val badge: ImageView,
    private val logo: ImageView,
) {

    fun dismiss() {
        val icons = listOf(badge, logo)
        ValueAnimator.ofFloat(0F, 1F).apply {
            interpolator = AnticipateInterpolator(1.6F)
            duration = EXIT_DURATION + 150L
            addUpdateListener { va ->
                val t = va.animatedValue as Float
                icons.forEach {
                    it.scaleX = 1F + t * 0.6F
                    it.scaleY = 1F + t * 0.6F
                }
                logo.rotation = t * 30F
            }
            start()
        }
        ValueAnimator.ofFloat(1F, 0F).apply {
            interpolator = FastOutSlowInInterpolator()
            duration = EXIT_DURATION
            startDelay = 150L
            addUpdateListener { root.alpha = it.animatedValue as Float }
            doOnEnd {
                (badge.drawable as? AnimatedVectorDrawable)?.clearAnimationCallbacks()
                (badge.drawable as? Animatable)?.stop()
                (root.parent as? ViewGroup)?.removeView(root)
            }
            start()
        }
    }

    companion object {
        private const val EXIT_DURATION = 400L

        fun show(activity: Activity): KomiSplashLoader {
            val root = FrameLayout(activity).apply {
                setBackgroundColor(ContextCompat.getColor(activity, R.color.splash))
                isClickable = true // nothing behind it reacts to taps while loading
            }
            val badge = ImageView(activity).apply {
                setImageResource(R.drawable.komi_splash_loading)
            }
            val logo = ImageView(activity).apply {
                setImageResource(R.drawable.ic_ani)
            }
            root.addView(badge, FrameLayout.LayoutParams(156.dpToPx, 156.dpToPx, Gravity.CENTER))
            root.addView(logo, FrameLayout.LayoutParams(84.dpToPx, 84.dpToPx, Gravity.CENTER))
            (activity.window.decorView as ViewGroup).addView(
                root,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
            root.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            // Loop: start again each time one round ends (until dismissed)
            (badge.drawable as? AnimatedVectorDrawable)?.apply {
                registerAnimationCallback(
                    object : Animatable2.AnimationCallback() {
                        override fun onAnimationEnd(drawable: Drawable?) {
                            if (root.isAttachedToWindow) badge.post { start() }
                        }
                    },
                )
                start()
            }
            return KomiSplashLoader(root, badge, logo)
        }
    }
}
