package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

data class PopupNotification(
    val id: Long,
    val message: String,
    val isError: Boolean,
    val durationMillis: Long = DEFAULT_DURATION_MS,
) {
    companion object {
        /** Clamped strictly to 3–5 seconds as requested. */
        const val MIN_DURATION_MS = 3000L
        const val DEFAULT_DURATION_MS = 4000L
        const val MAX_DURATION_MS = 5000L
    }
}

/**
 * Strips personal details (emails, phone numbers, UIDs, document paths, URLs, and raw stack traces)
 * so upper-panel pop-up error summaries remain clean, short, and privacy-safe.
 */
object ErrorSummarySanitizer {
    private val emailRegex = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    private val kenyanPhoneRegex = Regex("(\\+?254|0)(7|1)\\d{8}")
    private val urlRegex = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    private val pathRegex = Regex("/[a-z_]+/[A-Za-z0-9_\\-]{4,}")
    private val longIdRegex = Regex("\\b[A-Za-z0-9_\\-]{22,}\\b")
    private val exceptionPrefixRegex = Regex("^(java|kotlin|com\\.google)\\.[\\w.]+Exception:\\s*")

    fun summarize(rawMessage: String?, isError: Boolean): String {
        val raw = rawMessage?.trim().orEmpty()
        if (raw.isEmpty()) {
            return if (isError) "Something went wrong. Please try again." else "Done."
        }
        if (isError) {
            val lower = raw.lowercase()
            when {
                lower.contains("permission_denied") || lower.contains("missing or insufficient permissions") ->
                    return "Action not permitted for this account."
                lower.contains("operation_not_allowed") ->
                    return "This sign-in method is not enabled in Firebase Console yet."
                lower.contains("email_already_in_use") || lower.contains("already exists") ->
                    return "An account with this email already exists. Try signing in."
                lower.contains("invalid_credential") || lower.contains("wrong_password") ||
                    lower.contains("user_not_found") || lower.contains("incorrect") ||
                    lower.contains("didn't match") ->
                    return "Email or password didn't match. Create an account, reset password, or use Google Sign-In."
                lower.contains("too_many_requests") ->
                    return "Too many attempts. Please wait a moment and try again."
                lower.contains("unavailable") || lower.contains("unable to resolve host") ||
                    lower.contains("network") || lower.contains("failed to connect") ->
                    return "Connection issue. Check your internet and try again."
                lower.contains("deadline_exceeded") || lower.contains("timed out") ->
                    return "Request timed out. Please try again."
                lower.contains("not_found") || lower.contains("no longer exists") ->
                    return "Requested item could not be found."
            }
        }
        val cleaned = raw
            .replace(exceptionPrefixRegex, "")
            .replace(urlRegex, "")
            .replace(emailRegex, if (isError) "this email" else raw.let { emailRegex.find(it)?.value.orEmpty() })
            .replace(kenyanPhoneRegex, if (isError) "this number" else raw.let { kenyanPhoneRegex.find(it)?.value.orEmpty() })
            .replace(pathRegex, "")
            .replace(longIdRegex, "")
            .replace(Regex("\\s+"), " ")
            .trim()
        val firstSentence = cleaned.lineSequence().firstOrNull()?.trim().orEmpty()
        return if (firstSentence.isBlank()) {
            if (isError) "Unable to complete request. Please try again." else "Action completed."
        } else if (firstSentence.length > 140) {
            firstSentence.take(137).trimEnd() + "…"
        } else {
            firstSentence
        }
    }
}

object PopupNotificationCenter {
    private val idGenerator = AtomicLong(1L)
    private val _current = MutableStateFlow<PopupNotification?>(null)
    val current: StateFlow<PopupNotification?> = _current.asStateFlow()

    fun show(
        message: String,
        isError: Boolean = false,
        durationMillis: Long = PopupNotification.DEFAULT_DURATION_MS,
    ) {
        val safeDuration = durationMillis.coerceIn(
            PopupNotification.MIN_DURATION_MS,
            PopupNotification.MAX_DURATION_MS,
        )
        val displayMessage = ErrorSummarySanitizer.summarize(message, isError = isError)
        _current.value = PopupNotification(
            id = idGenerator.getAndIncrement(),
            message = displayMessage,
            isError = isError,
            durationMillis = safeDuration,
        )
    }

    fun showError(message: String?) {
        show(
            message = message ?: "Something went wrong. Please try again.",
            isError = true,
            durationMillis = 4500L,
        )
    }

    fun showSuccess(message: String) {
        show(
            message = message,
            isError = false,
            durationMillis = 3500L,
        )
    }

    fun dismiss(id: Long? = null) {
        val active = _current.value ?: return
        if (id == null || active.id == id) {
            _current.value = null
        }
    }
}

/**
 * Floating upper-panel notification overlay rendered above app content.
 * Auto-dismisses strictly within 3–5 seconds and never exposes personal details on errors.
 */
@Composable
fun TopPopupNotificationHost(
    modifier: Modifier = Modifier,
) {
    val notification by PopupNotificationCenter.current.collectAsStateWithLifecycle()

    LaunchedEffect(notification?.id) {
        val active = notification ?: return@LaunchedEffect
        delay(active.durationMillis)
        PopupNotificationCenter.dismiss(active.id)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = notification != null,
            enter = slideInVertically(
                initialOffsetY = { -it - 24 },
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { -it - 24 },
            ) + fadeOut(),
        ) {
            val item = notification ?: return@AnimatedVisibility
            val containerColor = if (item.isError) BelowCostBg else FreshGreenContainer
            val accentColor = if (item.isError) BelowCostRed else FreshGreen
            val contentColor = if (item.isError) BelowCostRed else OnFreshGreenContainer

            Surface(
                color = containerColor,
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 10.dp,
                tonalElevation = 4.dp,
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .testTag("top_popup_notification"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 0.dp, top = 0.dp, bottom = 0.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(52.dp)
                            .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                            .background(accentColor),
                    )
                    Icon(
                        imageVector = if (item.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                        contentDescription = if (item.isError) "Error notification" else "Status notification",
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = item.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 10.dp),
                    )
                    IconButton(
                        onClick = { PopupNotificationCenter.dismiss(item.id) },
                        modifier = Modifier.testTag("top_popup_dismiss_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss notification",
                            tint = contentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
