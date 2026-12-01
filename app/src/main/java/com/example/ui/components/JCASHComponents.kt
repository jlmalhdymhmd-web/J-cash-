package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.i18n.LocalAppStrings
import com.example.core.security.SecurityUtils
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun rememberDecodedAvatar(avatarBase64: String?): ImageBitmap? {
    return remember(avatarBase64) {
        if (avatarBase64.isNullOrBlank()) null
        else try {
            val bytes = Base64.decode(avatarBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
}

@Composable
fun UserAvatarCircle(
    fullName: String,
    avatarBase64: String?,
    size: Dp = 44.dp,
    borderColor: Color = NileGold.copy(alpha = 0.7f),
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val bmp = rememberDecodedAvatar(avatarBase64)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .border(1.5.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = fullName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = fullName.trim().take(1).uppercase().ifBlank { "J" },
                style = if (size >= 56.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
fun SudaneseGeometricPattern(
    modifier: Modifier = Modifier,
    lineColor: Color = NileGold.copy(alpha = 0.16f)
) {
    Canvas(modifier = modifier) {
        val step = 42.dp.toPx()
        val cols = (size.width / step).toInt() + 2
        val rows = (size.height / step).toInt() + 2
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val cx = c * step + if (r % 2 == 1) step / 2f else 0f
                val cy = r * step
                val half = step * 0.34f
                val path = Path().apply {
                    moveTo(cx, cy - half)
                    lineTo(cx + half, cy)
                    lineTo(cx, cy + half)
                    lineTo(cx - half, cy)
                    close()
                }
                drawPath(path = path, color = lineColor, style = Stroke(width = 1.2.dp.toPx()))
                drawCircle(color = lineColor, radius = 2.dp.toPx(), center = Offset(cx, cy))
            }
        }
    }
}

@Composable
fun JCASHAnimatedSplashScreen(onFinished: () -> Unit) {
    val scale = remember { Animatable(0.76f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, animationSpec = tween(durationMillis = 550))
        delay(850)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(PureWhite, BrandIceWhite, PureWhite)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value)
                .padding(32.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_jcash_blue_emblem_1796038197334),
                contentDescription = "جي كاش J-CASH",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(164.dp)
                    .clip(RoundedCornerShape(32.dp))
            )
            Text(
                text = "جي كاش",
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = BrandRoyalBlue
            )
            Spacer(Modifier.height(6.dp))
            CircularProgressIndicator(
                color = BrandRoyalBlue,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun ForcedUpdateScreen(currentVersion: String, minRequiredVersion: String) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = strings.forcedUpdateTitle,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(56.dp)
                )
                Text(
                    text = strings.forcedUpdateTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = strings.forcedUpdateBody,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = NileGoldSoft,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "v$currentVersion → v$minRequiredVersion",
                        style = MaterialTheme.typography.labelLarge,
                        color = InkBlack,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun JCASHBrandLogo(lightOnDark: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_jcash_blue_emblem_1796038197334),
            contentDescription = "جي كاش J-CASH",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, BrandRoyalBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
        )
        Column {
            Text(
                text = "جي كاش",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (lightOnDark) Color.White else BrandRoyalBlue
            )
        }
    }
}

@Composable
fun SandboxModeBanner(text: String) {
    Surface(
        color = NileGoldSoft,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, NileGold.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Science,
                contentDescription = null,
                tint = EmeraldPrimaryDark,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = InkBlack
            )
        }
    }
}

@Composable
fun WalletBalanceCard(
    wallet: Wallet,
    balanceHidden: Boolean,
    onToggleVisibility: () -> Unit,
    onCopied: () -> Unit,
    avatarBase64: String? = null,
    onShowQr: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val clipboard = LocalClipboardManager.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF003D20), EmeraldPrimaryDark, EmeraldPrimary)
                )
            )
            .border(1.dp, NileGold.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .animateContentSize()
    ) {
        SudaneseGeometricPattern(
            modifier = Modifier.matchParentSize(),
            lineColor = NileGold.copy(alpha = 0.14f)
        )
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top owner mini avatar + Eye visibility toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    UserAvatarCircle(
                        fullName = wallet.ownerName,
                        avatarBase64 = avatarBase64,
                        size = 38.dp,
                        borderColor = NileGold,
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White
                    )
                    Column {
                        Text(
                            text = wallet.ownerName,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = strings.availableBalance,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleVisibility,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .testTag("toggle_balance_button")
                ) {
                    Icon(
                        imageVector = if (balanceHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = if (balanceHidden) strings.showBalance else strings.hideBalance,
                        tint = Color.White
                    )
                }
            }

            // Real SDG Balance
            Text(
                text = if (balanceHidden) "•••••• SDG" else SecurityUtils.formatSdg(wallet.availableBalanceCents, strings.isArabic),
                style = MaterialTheme.typography.displayLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.18f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = strings.walletNumberLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clickable {
                                    clipboard.setText(AnnotatedString(wallet.walletNumber))
                                    onCopied()
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = wallet.walletNumber,
                                style = MaterialTheme.typography.titleMedium,
                                color = NileGold,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = strings.copyLabel,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (onShowQr != null) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onShowQr)
                                    .testTag("wallet_card_qr_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCode2,
                                    contentDescription = strings.actionReceive,
                                    tint = NileGold,
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(18.dp)
                                )
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = strings.pendingBalance,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = if (balanceHidden) "••••" else SecurityUtils.formatSdg(wallet.pendingBalanceCents, strings.isArabic),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

data class QuickActionItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
fun QuickActionGrid(actions: List<QuickActionItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        actions.chunked(4).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { item ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 76.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                            .clickable(onClick = item.onClick)
                            .testTag("quick_action_${item.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TransactionRow(
    tx: WalletTransaction,
    currentUid: String,
    isArabic: Boolean,
    onClick: () -> Unit
) {
    val isIncoming = tx.receiverUid == currentUid && tx.senderUid != currentUid
    val amountText = (if (isIncoming) "+" else "-") + SecurityUtils.formatSdg(
        if (isIncoming) tx.amountCents else tx.totalDebitCents,
        isArabic
    )
    val amountColor = if (isIncoming) StatusSuccess else MaterialTheme.colorScheme.onSurface
    val peerName = if (isIncoming) tx.senderName else tx.receiverName
    val formattedTime = tx.createdAt?.toDate()?.let {
        SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(it)
    } ?: ""

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("tx_row_${tx.referenceNumber}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (isIncoming) StatusSuccess.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isIncoming) Icons.AutoMirrored.Filled.CallReceived else Icons.AutoMirrored.Filled.CallMade,
                    contentDescription = null,
                    tint = if (isIncoming) StatusSuccess else MaterialTheme.colorScheme.primary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${tx.txType} • ${tx.referenceNumber}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (formattedTime.isNotBlank()) {
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleMedium,
                    color = amountColor,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(status = tx.status)
            }
        }
    }
}

@Composable
fun StatusPill(status: String) {
    val color = when (status) {
        "SUCCESS", "APPROVED", "VERIFIED", "PAID", "RESOLVED" -> StatusSuccess
        "PENDING", "OPEN", "IN_PROGRESS" -> StatusWarning
        else -> StatusError
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50.dp)
    ) {
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun ElectronicReceiptDialog(
    tx: WalletTransaction,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        .format(tx.createdAt?.toDate() ?: Date())

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = StatusSuccess,
                modifier = Modifier.size(44.dp)
            )
        },
        title = {
            Text(
                text = strings.electronicReceipt,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReceiptRow("Ref", tx.referenceNumber)
                ReceiptRow(if (strings.isArabic) "المرسل" else "Sender", tx.senderName)
                ReceiptRow(if (strings.isArabic) "المستلم" else "Receiver", tx.receiverName)
                ReceiptRow(if (strings.isArabic) "النوع" else "Type", tx.txType)
                ReceiptRow(if (strings.isArabic) "المبلغ" else "Amount", SecurityUtils.formatSdg(tx.amountCents, strings.isArabic))
                ReceiptRow(strings.transferFeeLabel, SecurityUtils.formatSdg(tx.feeCents, strings.isArabic))
                if (tx.discountCents > 0L) {
                    ReceiptRow(if (strings.isArabic) "الخصم" else "Discount", "-${SecurityUtils.formatSdg(tx.discountCents, strings.isArabic)}")
                }
                ReceiptRow(strings.totalDebitLabel, SecurityUtils.formatSdg(tx.totalDebitCents, strings.isArabic))
                ReceiptRow(if (strings.isArabic) "الحالة" else "Status", tx.status)
                ReceiptRow(if (strings.isArabic) "التاريخ" else "Timestamp", dateStr)
                if (!tx.note.isNullOrBlank()) {
                    ReceiptRow(if (strings.isArabic) "التفاصيل" else "Note", tx.note)
                }
                HorizontalDivider()
                Text(
                    text = strings.sandboxBanner,
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusWarning
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_receipt_button")
            ) {
                Text(strings.closeLabel)
            }
        }
    )
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun DeterministicQrView(payload: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .border(2.dp, EmeraldPrimary, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Canvas(modifier = Modifier.size(160.dp)) {
            val grid = 21
            val cell = size.width / grid
            val hash = payload.hashCode()
            for (r in 0 until grid) {
                for (c in 0 until grid) {
                    val isFinder = (r < 7 && c < 7) || (r < 7 && c >= grid - 7) || (r >= grid - 7 && c < 7)
                    val finderOn = isFinder && (
                        r == 0 || r == 6 || c == 0 || c == 6 ||
                            r == grid - 1 || r == grid - 7 || c == grid - 1 || c == grid - 7 ||
                            (r in 2..4 && c in 2..4) ||
                            (r in 2..4 && c in (grid - 5)..(grid - 3)) ||
                            (r in (grid - 5)..(grid - 3) && c in 2..4)
                    )
                    val bit = ((hash xor (r * 31 + c * 17)) and 1) == 1
                    if (finderOn || (!isFinder && bit)) {
                        drawRect(
                            color = Color(0xFF0B1410),
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell, cell)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BiometricLockScreen(
    profile: UserProfile,
    onRequestBiometric: () -> Unit,
    onSubmitPin: (String) -> Boolean,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        onRequestBiometric()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF003B1F), EmeraldPrimaryDark, EmeraldPrimary)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        SudaneseGeometricPattern(
            modifier = Modifier.fillMaxSize(),
            lineColor = NileGold.copy(alpha = 0.12f)
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                UserAvatarCircle(
                    fullName = profile.fullName,
                    avatarBase64 = profile.avatarBase64,
                    size = 64.dp
                )
                Text(
                    text = strings.appLockedTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${profile.fullName} • ${profile.walletNumber}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onRequestBiometric,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("unlock_biometric_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = strings.unlockBiometricLabel)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.unlockBiometricLabel, fontWeight = FontWeight.Bold)
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                            pinInput = it
                            pinError = null
                        }
                    },
                    label = { Text(strings.unlockWithPinLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_pin_input")
                )

                if (pinError != null) {
                    Text(pinError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                OutlinedButton(
                    onClick = {
                        if (pinInput.length != 4) {
                            pinError = if (strings.isArabic) "أدخل 4 أرقام" else "Enter 4 digits"
                        } else if (!onSubmitPin(pinInput)) {
                            pinError = if (strings.isArabic) "الرقم السري غير صحيح" else "Incorrect PIN"
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("unlock_pin_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (strings.isArabic) "فتح بالرقم السري" else "Unlock with PIN")
                }

                TextButton(onClick = onSignOut) {
                    Text(strings.signOutLabel, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

