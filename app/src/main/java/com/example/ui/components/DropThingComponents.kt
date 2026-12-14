package com.example.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TimerOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AnchoredFolder
import com.example.data.network.ApiError
import com.example.data.transfer.FileTransferHelper
import com.example.data.transfer.SelectedFile
import com.example.ui.theme.DropThingTheme
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.delay

@Composable
fun ServerWakeUpBanner(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val extended = DropThingTheme.extended
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = extended.amberContainer,
            border = BorderStroke(1.dp, extended.amber.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("server_wakeup_banner")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = extended.amber
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Waking up server…",
                        style = MaterialTheme.typography.labelLarge,
                        color = extended.onAmberContainer
                    )
                    Text(
                        text = stringResource(R.string.waking_up_server),
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.onAmberContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
fun LiveCountdownBadge(
    anchoredFolder: AnchoredFolder,
    modifier: Modifier = Modifier
) {
    val extended = DropThingTheme.extended
    var nowMs by remember(anchoredFolder) { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(anchoredFolder) {
        if (anchoredFolder.isTemporary) {
            while (true) {
                delay(1000L)
                nowMs = SystemClock.elapsedRealtime()
            }
        }
    }

    val remainingSec = anchoredFolder.remainingSeconds(nowMs)
    val isTemp = anchoredFolder.isTemporary
    val isExpired = isTemp && remainingSec != null && remainingSec <= 0L

    val containerColor = when {
        isExpired -> extended.roseContainer
        isTemp -> extended.amberContainer
        else -> extended.emeraldContainer
    }
    val contentColor = when {
        isExpired -> extended.onRoseContainer
        isTemp -> extended.onAmberContainer
        else -> extended.onEmeraldContainer
    }
    val icon = when {
        isExpired -> Icons.Outlined.TimerOff
        isTemp -> Icons.Outlined.Timer
        else -> Icons.Outlined.Shield
    }
    val label = when {
        isExpired -> "Expired"
        isTemp && remainingSec != null -> FileTransferHelper.formatCountdown(remainingSec)
        isTemp -> "24h Space"
        else -> "Permanent"
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                fontFamily = if (isTemp) JetBrainsMono else MaterialTheme.typography.labelSmall.fontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

@Composable
fun PinCodePill(
    code: String,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(if (large) 16.dp else 10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, primary.copy(alpha = 0.35f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(if (large) 16.dp else 10.dp))
            .clickable(onClick = onCopy)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(
                horizontal = if (large) 20.dp else 12.dp,
                vertical = if (large) 12.dp else 8.dp
            )
        ) {
            Text(
                text = code.uppercase(),
                fontFamily = JetBrainsMono,
                fontSize = if (large) 30.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = if (large) 5.sp else 2.sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.width(if (large) 12.dp else 8.dp))
            Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = "Copy PIN $code",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (large) 20.dp else 16.dp)
            )
        }
    }
}

@Composable
fun ErrorStateCard(
    error: ApiError,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val extended = DropThingTheme.extended
    val (title, icon, tint, bg) = when (error) {
        is ApiError.InvalidPin -> Quadruple(
            "Space Not Found",
            Icons.Outlined.ErrorOutline,
            extended.rose,
            extended.roseContainer
        )
        is ApiError.Expired -> Quadruple(
            "24h Space Expired",
            Icons.Outlined.HourglassBottom,
            extended.amber,
            extended.amberContainer
        )
        is ApiError.RateLimited -> Quadruple(
            "Too Many Attempts",
            Icons.Outlined.LockClock,
            extended.rose,
            extended.roseContainer
        )
        is ApiError.TimeoutOrColdStart -> Quadruple(
            "Server Waking Up",
            Icons.Outlined.CloudSync,
            extended.amber,
            extended.amberContainer
        )
        is ApiError.CodeTaken -> Quadruple(
            "PIN Already Taken",
            Icons.Outlined.ErrorOutline,
            extended.amber,
            extended.amberContainer
        )
        else -> Quadruple(
            "Something Went Wrong",
            Icons.Outlined.ErrorOutline,
            extended.rose,
            extended.roseContainer
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("error_state_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.18f))
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = error.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                }
            }
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = tint),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("error_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Try Again")
                }
            }
        }
    }
}

@Composable
fun SelectedFileRow(
    file: SelectedFile,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = DropThingTheme.extended
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = extended.cardSurface,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Icon(
                imageVector = fileCategoryIcon(file.mimeType, null),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (file.sizeBytes >= 0) FileTransferHelper.formatByteSize(file.sizeBytes) else "Unknown size",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Remove ${file.displayName}",
                    tint = extended.rose
                )
            }
        }
    }
}

@Composable
fun HeroAmbientGlowBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier.background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    primary.copy(alpha = if (DropThingTheme.extended.isDark) 0.14f else 0.08f),
                    bg
                ),
                startY = 0f,
                endY = 520f
            )
        )
    ) {
        content()
    }
}

fun fileCategoryIcon(mimeType: String?, category: String?): ImageVector {
    val cat = category?.lowercase()
    val mime = mimeType?.lowercase().orEmpty()
    return when {
        cat == "image" || mime.startsWith("image/") -> Icons.Outlined.Image
        cat == "video" || mime.startsWith("video/") -> Icons.Outlined.Movie
        cat == "document" || mime.contains("pdf") || mime.contains("document") || mime.contains("text") ->
            Icons.Outlined.Description
        else -> Icons.Outlined.InsertDriveFile
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
