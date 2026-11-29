package com.cleanscore.app.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import com.cleanscore.app.audio.Sfx
import com.cleanscore.app.audio.SoundManager

// ------------------------------------------------------------------ tactile press

/**
 * Springy "physical key" press: scales to 0.94 while pressed and settles back with a light bounce.
 * Pass the same [interactionSource] used by the clickable so the press state is shared.
 */
fun Modifier.tactilePress(interactionSource: MutableInteractionSource, pressedScale: Float = 0.94f): Modifier =
    composed {
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed) pressedScale else 1.0f,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = 800f),
            label = "tactilePress",
        )
        graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    }

/** Convenience: tactile scale + ripple + click in one modifier. */
fun Modifier.tactileClickable(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    this
        .tactilePress(source)
        .clickable(
            interactionSource = source,
            indication = ripple(),
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
}

// ------------------------------------------------------------------ feedback (haptics + sound)

/** Combined haptic + sound feedback honoring the user's Settings toggles. */
class Feedback(
    private val haptic: HapticFeedback,
    private val view: View,
    private val sounds: SoundManager?,
    private val hapticsEnabled: Boolean,
) {
    /** Light crisp tick for keypad digits. */
    fun tick() {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        sounds?.play(Sfx.KEY_TAP)
    }

    /** Firm confirm for committing a score, revealing bids, flipboard points. */
    fun confirm(sound: Sfx = Sfx.CLACK) {
        if (hapticsEnabled) {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            view.performHapticFeedback(constant)
        }
        sounds?.play(sound)
    }

    fun victory() {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        sounds?.play(Sfx.CHIME)
    }

    fun buzz() {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

val LocalSoundManager = staticCompositionLocalOf<SoundManager?> { null }
val LocalHapticsEnabled = staticCompositionLocalOf { true }

@Composable
fun rememberFeedback(): Feedback {
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val sounds = LocalSoundManager.current
    val enabled = LocalHapticsEnabled.current
    return remember(haptic, view, sounds, enabled) { Feedback(haptic, view, sounds, enabled) }
}

// ------------------------------------------------------------------ rolling score

/**
 * Vertical digit-roller: positive deltas slide the new value up from the bottom,
 * negative deltas slide it down from the top (180 ms ease-out).
 */
@Composable
fun RollingNumber(
    value: Int,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    prefix: String = "",
) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = { rollTransition(initialState, targetState) },
        label = "rollingNumber",
    ) { v ->
        Text(
            text = prefix + v.toString(),
            style = style,
            color = if (color == Color.Unspecified) LocalContentColor.current else color,
            maxLines = 1,
        )
    }
}

private fun rollTransition(from: Int, to: Int): ContentTransform {
    val spec = tween<androidx.compose.ui.unit.IntOffset>(180, easing = FastOutSlowInEasing)
    val fade = tween<Float>(180, easing = FastOutSlowInEasing)
    return if (to >= from) {
        (slideInVertically(spec) { h -> h } + fadeIn(fade)) togetherWith (slideOutVertically(spec) { h -> -h } + fadeOut(fade))
    } else {
        (slideInVertically(spec) { h -> -h } + fadeIn(fade)) togetherWith (slideOutVertically(spec) { h -> h } + fadeOut(fade))
    }.using(SizeTransform(clip = true))
}

// ------------------------------------------------------------------ crown pop

/** Scale that springs to 1.15 and back whenever [key] changes (e.g. a new leader). */
@Composable
fun rememberPopScale(key: Any?): Float {
    var popped by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        if (first) { first = false; return@LaunchedEffect }
        popped = true
        kotlinx.coroutines.delay(140)
        popped = false
    }
    val scale by animateFloatAsState(
        targetValue = if (popped) 1.15f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "crownPop",
    )
    return scale
}

/** Shared spring for leaderboard row reordering. */
fun <T> rowReorderSpring() = spring<T>(dampingRatio = 0.8f, stiffness = 400f)
