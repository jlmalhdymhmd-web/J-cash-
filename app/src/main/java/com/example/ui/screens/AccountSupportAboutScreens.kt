package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.scale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalAppStrings
import com.example.data.model.*
import com.example.ui.components.JCASHBrandLogo
import com.example.ui.components.SandboxModeBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarCircle
import java.io.ByteArrayOutputStream

private fun encodeResizedAvatarBase64(context: Context, uri: Uri): String? {
    return try {
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null
        val targetSize = 160
        val ratio = minOf(
            targetSize.toFloat() / rawBitmap.width.coerceAtLeast(1),
            targetSize.toFloat() / rawBitmap.height.coerceAtLeast(1)
        )
        val w = (rawBitmap.width * ratio).toInt().coerceAtLeast(48)
        val h = (rawBitmap.height * ratio).toInt().coerceAtLeast(48)
        val scaled = rawBitmap.scale(w, h)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }
}

@Composable
fun AccountScreen(
    profile: UserProfile,
    kyc: KycRecord?,
    darkMode: Boolean,
    biometricEnabled: Boolean,
    biometricTxConfirmEnabled: Boolean,
    isAdmin: Boolean,
    onToggleDarkMode: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleBiometricTxConfirm: (Boolean) -> Unit,
    onToggleLanguage: () -> Unit,
    onUpdateAvatar: (String) -> Unit,
    onChangePin: (currentPin: String, newPin: String) -> Unit,
    onSubmitKyc: (nationalId: String, fullName: String, phone: String, city: String) -> Unit,
    onOpenSupport: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenAbout: () -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var showKycDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = encodeResizedAvatarBase64(context, uri)
            if (encoded != null) onUpdateAvatar(encoded)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(strings.navAccount, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatarCircle(
                            fullName = profile.fullName,
                            avatarBase64 = profile.avatarBase64,
                            size = 64.dp
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(profile.fullName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                StatusPill(kyc?.status ?: profile.kycStatus)
                            }
                            Text(profile.phone, style = MaterialTheme.typography.bodyMedium)
                            if (!profile.email.isNullOrBlank()) {
                                Text(profile.email, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text("${strings.walletNumberLabel}: ${profile.walletNumber}", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("change_avatar_button")
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.changeAvatarLabel)
                    }
                }
            }
        }

        item {
            AccountSettingRow(
                icon = Icons.Default.VerifiedUser,
                title = strings.kycTitle,
                subtitle = kyc?.status ?: profile.kycStatus,
                testTag = "account_kyc_button",
                onClick = { showKycDialog = true }
            )
        }

        item {
            AccountSettingRow(
                icon = Icons.Default.Pin,
                title = strings.changePinLabel,
                subtitle = "••••",
                testTag = "account_change_pin_button",
                onClick = { showChangePinDialog = true }
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(strings.biometricLabel, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (strings.isArabic) "حماية فتح المحفظة بالبصمة (EncryptedSharedPreferences)" else "Protect app login with encrypted biometrics",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = biometricEnabled,
                        onCheckedChange = { onToggleBiometric(it) },
                        modifier = Modifier.testTag("account_biometric_switch")
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(strings.biometricTxLabel, fontWeight = FontWeight.Medium)
                            Text(
                                text = strings.biometricTxSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = biometricTxConfirmEnabled,
                        onCheckedChange = { onToggleBiometricTxConfirm(it) },
                        modifier = Modifier.testTag("account_biometric_tx_switch")
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.darkModeLabel, fontWeight = FontWeight.Medium)
                    }
                    Switch(
                        checked = darkMode,
                        onCheckedChange = { onToggleDarkMode() },
                        modifier = Modifier.testTag("account_darkmode_switch")
                    )
                }
            }
        }

        item {
            AccountSettingRow(
                icon = Icons.Default.Language,
                title = strings.languageLabel,
                subtitle = if (strings.isArabic) "العربية (RTL)" else "English (LTR)",
                testTag = "account_language_button",
                onClick = onToggleLanguage
            )
        }

        item {
            AccountSettingRow(
                icon = Icons.Default.Notifications,
                title = strings.notificationsTitle,
                subtitle = "",
                testTag = "account_notifications_button",
                onClick = onOpenNotifications
            )
        }

        item {
            AccountSettingRow(
                icon = Icons.Default.SupportAgent,
                title = strings.supportTitle,
                subtitle = "",
                testTag = "account_support_button",
                onClick = onOpenSupport
            )
        }

        item {
            AccountSettingRow(
                icon = Icons.Default.AdminPanelSettings,
                title = strings.adminDashboardTitle,
                subtitle = if (isAdmin) "Admin Active" else "RBAC Restricted",
                testTag = "account_admin_button",
                onClick = onOpenAdmin
            )
        }

        item {
            AccountSettingRow(
                icon = Icons.Default.Info,
                title = strings.aboutAppTitle,
                subtitle = strings.copyrightLabel,
                testTag = "account_about_button",
                onClick = onOpenAbout
            )
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.signOutLabel, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showKycDialog) {
        var nationalId by remember { mutableStateOf("") }
        var city by remember { mutableStateOf("الخرطوم") }
        AlertDialog(
            onDismissRequest = { showKycDialog = false },
            title = { Text(strings.kycTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nationalId,
                        onValueChange = { nationalId = it },
                        label = { Text(if (strings.isArabic) "الرقم الوطني / الجواز" else "National ID / Passport") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text(if (strings.isArabic) "المدينة" else "City") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = nationalId.trim().length >= 6,
                    onClick = {
                        onSubmitKyc(nationalId, profile.fullName, profile.phone, city)
                        showKycDialog = false
                    }
                ) {
                    Text(if (strings.isArabic) "إرسال للتوثيق" else "Submit KYC")
                }
            },
            dismissButton = {
                TextButton(onClick = { showKycDialog = false }) { Text(strings.closeLabel) }
            }
        )
    }

    if (showChangePinDialog) {
        var oldPin by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text(strings.changePinLabel, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) oldPin = it },
                        label = { Text(if (strings.isArabic) "الرقم السري الحالي" else "Current PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) newPin = it },
                        label = { Text(if (strings.isArabic) "الرقم السري الجديد (4 أرقام)" else "New PIN (4 digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) confirmPin = it },
                        label = { Text(strings.confirmPinLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError != null) {
                        Text(pinError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            oldPin.length != 4 || newPin.length != 4 -> pinError = if (strings.isArabic) "الرقم السري يجب أن يكون 4 أرقام" else "PIN must be 4 digits"
                            newPin != confirmPin -> pinError = if (strings.isArabic) "الرقم السري الجديد غير متطابق" else "New PINs do not match"
                            else -> {
                                onChangePin(oldPin, newPin)
                                showChangePinDialog = false
                            }
                        }
                    }
                ) {
                    Text(if (strings.isArabic) "حفظ التغيير" else "Save PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text(strings.closeLabel) }
            }
        )
    }
}

@Composable
private fun AccountSettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(title, fontWeight = FontWeight.Medium)
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
fun NotificationsScreen(
    notifications: List<NotificationItem>,
    onMarkRead: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeLabel) }
                Text(strings.notificationsTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }
        if (notifications.isEmpty()) {
            item { Text(if (strings.isArabic) "لا توجد إشعارات" else "No notifications") }
        } else {
            items(notifications, key = { it.id }) { notif ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (notif.read) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        .clickable { if (!notif.read) onMarkRead(notif.id) }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(notif.title, fontWeight = FontWeight.Bold)
                            Text(notif.category, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(notif.body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun SupportScreen(
    tickets: List<SupportTicket>,
    busy: Boolean,
    onSubmitTicket: (category: String, subject: String, message: String, txRef: String?) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    var category by remember { mutableStateOf("GENERAL") }
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var txRef by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeLabel) }
                Text(strings.supportTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (strings.isArabic) "إرسال شكوى أو الإبلاغ عن تحويل" else "Submit Ticket / Report Transfer Issue", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("GENERAL", "DISPUTE", "TELECOM").forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text(if (strings.isArabic) "عنوان المشكلة" else "Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = txRef,
                        onValueChange = { txRef = it },
                        label = { Text(if (strings.isArabic) "الرقم المرجعي للمعاملة (اختياري)" else "Transaction Ref (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text(if (strings.isArabic) "تفاصيل البلاغ" else "Details") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (subject.isNotBlank() && message.trim().length >= 4) {
                                onSubmitTicket(category, subject, message, txRef.takeIf { it.isNotBlank() })
                                subject = ""
                                message = ""
                                txRef = ""
                            }
                        },
                        enabled = !busy && subject.isNotBlank() && message.trim().length >= 4,
                        modifier = Modifier.fillMaxWidth().testTag("submit_ticket_button")
                    ) {
                        Text(if (strings.isArabic) "إرسال للدعم الفني" else "Submit Support Ticket")
                    }
                }
            }
        }

        if (tickets.isNotEmpty()) {
            item { Text(if (strings.isArabic) "متابعة الشكاوى" else "Your Tickets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(tickets, key = { it.id }) { t ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${t.ticketNumber} • ${t.subject}", fontWeight = FontWeight.Bold)
                            StatusPill(t.status)
                        }
                        Text(t.message, style = MaterialTheme.typography.bodyMedium)
                        if (!t.adminReply.isNullOrBlank()) {
                            Text("${if (strings.isArabic) "رد الدعم" else "Support Reply"}: ${t.adminReply}", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (strings.isArabic) "الأسئلة الشائعة والخصوصية" else "FAQ & Privacy Policy", fontWeight = FontWeight.Bold)
                    Text(
                        if (strings.isArabic) "• جميع الأرصدة محمية بدفتر أستاذ مزدوج القيد ولا يمكن تعديلها محلياً.\n• الوضع الحالي هو Sandbox تجريبي بأموال افتراضية.\n• لا يتم تخزين كلمات المرور أو أرقام PIN كنص عادي أبداً."
                        else "• All balances are protected by a double-entry ledger and cannot be edited locally.\n• Current mode uses virtual Sandbox funds only.\n• Passwords and PINs are never stored in plaintext.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeLabel) }
                Text(strings.aboutAppTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    JCASHBrandLogo(lightOnDark = false)
                    Text(strings.slogan, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    AboutRow(if (strings.isArabic) "اسم التطبيق" else "App Name", "J-CASH / جي كاش")
                    AboutRow(if (strings.isArabic) "المطور" else "Developer", "${strings.developerArabic}\n${strings.developerEnglish}")
                    AboutRow(if (strings.isArabic) "الدولة" else "Country", "${strings.countryLabel} 🇸🇩")
                    AboutRow(if (strings.isArabic) "حقوق النشر" else "Copyright", strings.copyrightLabel)
                }
            }
        }

        item { SandboxModeBanner(strings.sandboxBanner) }

        item {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (strings.isArabic) "حالة الربط المالي والتراخيص" else "Licensing & Partner Integration Status",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (strings.isArabic) "تم تصميم البنية التقنية لربط البنوك السودانية (بنكك، فوري، أوكاش، SIB) وشركات الاتصالات (Zain، Sudani، MTN) ومتجر الألعاب والتطبيقات عبر محولات Provider Adapters مستقلة. يعمل التطبيق حالياً في الوضع التجريبي (Sandbox)."
                        else "Built with modular Provider Adapters for Sudanese banks (Bankak, Fawry, Ocash, SIB), telecom operators (Zain, Sudani, MTN), and digital gaming stores. Currently running in Sandbox mode.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}
