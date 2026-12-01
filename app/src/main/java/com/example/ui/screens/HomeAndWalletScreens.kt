package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalAppStrings
import com.example.core.security.BiometricHelper
import com.example.core.security.SecurityUtils
import com.example.data.adapters.SudanPartnerCatalog
import com.example.data.model.ServiceConfig
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.example.ui.components.*
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun HomeScreen(
    profile: UserProfile,
    wallet: Wallet,
    transactions: List<WalletTransaction>,
    unreadNotificationCount: Int,
    balanceHidden: Boolean,
    onToggleBalance: () -> Unit,
    onNavigateTransfer: () -> Unit,
    onNavigateWallet: () -> Unit,
    onNavigateTelecom: () -> Unit,
    onNavigateServices: () -> Unit,
    onNavigateGames: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateNotifications: () -> Unit,
    onNavigateSupport: () -> Unit,
    onSelectTransaction: (WalletTransaction) -> Unit,
    onCopiedWallet: () -> Unit
) {
    val strings = LocalAppStrings.current
    var showReceiveDialog by remember { mutableStateOf(false) }

    val quickActions = remember(strings) {
        listOf(
            QuickActionItem("send", strings.actionSend, Icons.AutoMirrored.Filled.Send, onNavigateTransfer),
            QuickActionItem("receive", strings.actionReceive, Icons.Default.QrCode2) { showReceiveDialog = true },
            QuickActionItem("deposit", strings.actionDeposit, Icons.Default.AddCard, onNavigateWallet),
            QuickActionItem("withdraw", strings.actionWithdraw, Icons.Default.Payments, onNavigateWallet),
            QuickActionItem("recharge", strings.actionRecharge, Icons.Default.PhoneAndroid, onNavigateTelecom),
            QuickActionItem("games", if (strings.isArabic) "الألعاب" else "Games", Icons.Default.SportsEsports, onNavigateGames),
            QuickActionItem("bills", strings.actionBills, Icons.Default.ElectricBolt, onNavigateServices),
            QuickActionItem("history", strings.navHistory, Icons.AutoMirrored.Filled.ReceiptLong, onNavigateHistory)
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header with Logo, User Name, Notifications, Support
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UserAvatarCircle(
                        fullName = profile.fullName,
                        avatarBase64 = profile.avatarBase64,
                        size = 44.dp
                    )
                    Column {
                        Text(
                            text = if (strings.isArabic) "أهلاً، ${profile.fullName}" else "Hello, ${profile.fullName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${strings.appNameEn} • ${profile.phone}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row {
                    IconButton(
                        onClick = onNavigateSupport,
                        modifier = Modifier.testTag("home_support_button")
                    ) {
                        Icon(Icons.Default.SupportAgent, contentDescription = strings.supportTitle)
                    }
                    IconButton(
                        onClick = onNavigateNotifications,
                        modifier = Modifier.testTag("home_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationCount > 0) {
                                    Badge { Text("$unreadNotificationCount") }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = strings.notificationsTitle)
                        }
                    }
                }
            }
        }

        item {
            SandboxModeBanner(strings.sandboxBanner)
        }

        item {
            WalletBalanceCard(
                wallet = wallet,
                balanceHidden = balanceHidden,
                onToggleVisibility = onToggleBalance,
                onCopied = onCopiedWallet,
                avatarBase64 = profile.avatarBase64,
                onShowQr = { showReceiveDialog = true }
            )
        }

        item {
            QuickActionGrid(actions = quickActions)
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.recentTransactions,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onNavigateHistory) {
                    Text(if (strings.isArabic) "عرض الكل" else "View All")
                }
            }
        }

        if (transactions.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(strings.noTransactionsYet, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else {
            items(transactions.take(6), key = { it.id }) { tx ->
                TransactionRow(
                    tx = tx,
                    currentUid = profile.userId,
                    isArabic = strings.isArabic,
                    onClick = { onSelectTransaction(tx) }
                )
            }
        }
    }

    if (showReceiveDialog) {
        ReceiveMoneyDialog(
            wallet = wallet,
            profile = profile,
            onDismiss = { showReceiveDialog = false },
            onCopied = onCopiedWallet
        )
    }
}

@Composable
fun ReceiveMoneyDialog(
    wallet: Wallet,
    profile: UserProfile,
    onDismiss: () -> Unit,
    onCopied: () -> Unit
) {
    val strings = LocalAppStrings.current
    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.actionReceive, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DeterministicQrView(payload = "JCASH://WALLET/${wallet.walletNumber}/${profile.phone}")
                Text(profile.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(wallet.walletNumber, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                Text(profile.phone, style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(wallet.walletNumber))
                        onCopied()
                    }
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.copyLabel)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(strings.closeLabel) }
        }
    )
}

@Composable
fun WalletScreen(
    profile: UserProfile,
    wallet: Wallet,
    serviceConfigs: List<ServiceConfig> = emptyList(),
    balanceHidden: Boolean,
    biometricTxConfirmEnabled: Boolean = false,
    busy: Boolean,
    onToggleBalance: () -> Unit,
    onExecuteExternalOp: (providerCode: String, providerName: String, target: String, amountCents: Long, kind: String, pin: String, biometricVerified: Boolean) -> Unit,
    onOpenLedger: () -> Unit,
    onOpenTransfer: () -> Unit,
    onCopiedWallet: () -> Unit
) {
    val strings = LocalAppStrings.current
    var activeModal by remember { mutableStateOf<String?>(null) } // "DEPOSIT", "WITHDRAWAL", "RECEIVE"
    val createdDate = wallet.createdAt?.toDate()?.let {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(it)
    } ?: "2026-11-30"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = strings.navWallet,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        item { SandboxModeBanner(strings.sandboxBanner) }

        item {
            WalletBalanceCard(
                wallet = wallet,
                balanceHidden = balanceHidden,
                onToggleVisibility = onToggleBalance,
                onCopied = onCopiedWallet,
                avatarBase64 = profile.avatarBase64,
                onShowQr = { activeModal = "RECEIVE" }
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { activeModal = "DEPOSIT" },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("wallet_deposit_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.AddCard, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.actionDeposit)
                }
                OutlinedButton(
                    onClick = { activeModal = "WITHDRAWAL" },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("wallet_withdraw_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Payments, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.actionWithdraw)
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onOpenTransfer,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("wallet_send_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.actionSend)
                }
                OutlinedButton(
                    onClick = { activeModal = "RECEIVE" },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("wallet_receive_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.actionReceive)
                }
            }
        }

        // Independent Wallet Metadata Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (strings.isArabic) "بيانات المحفظة المستقلة" else "Wallet Account Details",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    WalletDetailRow(strings.walletNumberLabel, wallet.walletNumber)
                    WalletDetailRow(if (strings.isArabic) "اسم صاحب المحفظة" else "Wallet Holder", wallet.ownerName)
                    WalletDetailRow(if (strings.isArabic) "العملة" else "Currency", "الجنيه السوداني (SDG)")
                    WalletDetailRow(if (strings.isArabic) "تاريخ الإنشاء" else "Created Date", createdDate)
                    WalletDetailRow(if (strings.isArabic) "حالة المحفظة" else "Status", wallet.status)
                }
            }
        }

        // Double-Entry Ledger Statement Button
        item {
            Card(
                onClick = onOpenLedger,
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_ledger_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Column {
                            Text(
                                text = strings.ledgerTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (strings.isArabic) "عرض كشف الحساب والقيود المزدوجة (DEBIT / CREDIT)" else "Inspect Double-Entry Debit/Credit Statement",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }
    }

    if (activeModal == "RECEIVE") {
        ReceiveMoneyDialog(wallet, profile, onDismiss = { activeModal = null }, onCopied = onCopiedWallet)
    } else if (activeModal == "DEPOSIT" || activeModal == "WITHDRAWAL") {
        ExternalRailModal(
            kind = activeModal!!,
            serviceConfigs = serviceConfigs,
            biometricTxConfirmEnabled = biometricTxConfirmEnabled,
            busy = busy,
            onDismiss = { activeModal = null },
            onSubmit = { providerCode, providerName, target, amountCents, pin, bioVerified ->
                onExecuteExternalOp(providerCode, providerName, target, amountCents, activeModal!!, pin, bioVerified)
                activeModal = null
            }
        )
    }
}

@Composable
private fun WalletDetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ExternalRailModal(
    kind: String,
    serviceConfigs: List<ServiceConfig>,
    biometricTxConfirmEnabled: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (providerCode: String, providerName: String, target: String, amountCents: Long, pin: String, biometricVerified: Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val providers = remember { SudanPartnerCatalog.bankAndBillerProviders.filter { it.type == "BANK" || it.type == "PAYMENT_GATEWAY" } }
    var selectedProvider by remember { mutableStateOf(providers.first()) }
    var targetAccount by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val selectedConfig = serviceConfigs.firstOrNull { it.serviceCode == selectedProvider.code }
    val isSelectedEnabled = selectedConfig?.enabled != false

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (kind == "DEPOSIT") strings.actionDeposit else strings.actionWithdraw,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (strings.isArabic) selectedProvider.integrationStatusAr else selectedProvider.integrationStatusEn,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                providers.forEach { p ->
                    val cfg = serviceConfigs.firstOrNull { it.serviceCode == p.code }
                    val enabled = cfg?.enabled != false
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = selectedProvider.code == p.code,
                            onClick = { selectedProvider = p }
                        )
                        Column {
                            Text(
                                text = if (strings.isArabic) p.nameAr else p.nameEn,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (!enabled) {
                                Text(
                                    text = strings.serviceDisabledLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = targetAccount,
                    onValueChange = { targetAccount = it },
                    label = { Text(if (strings.isArabic) "رقم الحساب / كود الوكيل" else "Bank Account / Agent Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(strings.amountSdgLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (kind != "DEPOSIT") {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pin = it },
                        label = { Text(if (biometricTxConfirmEnabled) strings.pinFallbackLabel else strings.pinLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && isSelectedEnabled,
                onClick = {
                    val cents = SecurityUtils.parseSdgToCents(amountText)
                    val providerLabel = if (strings.isArabic) selectedProvider.nameAr else selectedProvider.nameEn
                    if (targetAccount.isBlank() || cents == null) {
                        error = if (strings.isArabic) "تحقق من البيانات والمبلغ" else "Check target account and amount"
                    } else if (kind != "DEPOSIT" && pin.length != 4 && biometricTxConfirmEnabled) {
                        BiometricHelper.authenticate(
                            context = context,
                            title = strings.authorizeBiometricLabel,
                            subtitle = providerLabel,
                            negativeButtonText = strings.closeLabel,
                            onSuccess = {
                                onSubmit(selectedProvider.code, providerLabel, targetAccount.trim(), cents, "", true)
                            },
                            onCancelledOrFailed = {
                                error = if (strings.isArabic) "يمكنك إدخال الرقم السري كخيار احتياطي" else "Enter 4-digit PIN as fallback"
                            },
                            onUnavailable = {
                                error = if (strings.isArabic) "البصمة غير مفعلة على الجهاز، استخدم الرقم السري" else "Biometrics unavailable, use 4-digit PIN"
                            }
                        )
                    } else if (kind != "DEPOSIT" && pin.length != 4) {
                        error = if (strings.isArabic) "أدخل الرقم السري المكون من 4 أرقام" else "Enter 4-digit PIN"
                    } else {
                        onSubmit(selectedProvider.code, providerLabel, targetAccount.trim(), cents, pin, false)
                    }
                }
            ) {
                Text(
                    if (kind == "DEPOSIT") strings.actionDeposit
                    else if (biometricTxConfirmEnabled && pin.isEmpty()) strings.authorizeBiometricLabel
                    else strings.actionWithdraw
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.closeLabel) }
        }
    )
}
