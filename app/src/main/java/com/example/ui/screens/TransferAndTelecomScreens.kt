package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalAppStrings
import com.example.core.security.BiometricHelper
import com.example.core.security.SecurityUtils
import com.example.data.adapters.SudanPartnerCatalog
import com.example.data.adapters.TelecomBundleOption
import com.example.data.model.ServiceConfig
import com.example.data.model.TelecomOrder
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletDirectoryEntry
import com.example.ui.components.SandboxModeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.MtnBrand
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.SudaniBrand
import com.example.ui.theme.ZainBrand

@Composable
fun TransferScreen(
    profile: UserProfile,
    wallet: Wallet,
    serviceConfigs: List<ServiceConfig> = emptyList(),
    biometricTxConfirmEnabled: Boolean = false,
    verifiedRecipient: WalletDirectoryEntry?,
    busy: Boolean,
    idempotencyKey: String,
    onLookupRecipient: (String) -> Unit,
    onClearRecipient: () -> Unit,
    onExecuteP2P: (recipient: WalletDirectoryEntry, amountCents: Long, pin: String, txType: String, note: String?, biometricVerified: Boolean) -> Unit,
    onExecuteExternal: (providerCode: String, providerName: String, target: String, amountCents: Long, kind: String, pin: String, biometricVerified: Boolean) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var modeTab by remember { mutableIntStateOf(0) } // 0 = P2P Wallet/Phone, 1 = Bank/Provider
    var recipientInput by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var selectedProvider by remember { mutableStateOf(SudanPartnerCatalog.bankAndBillerProviders.first()) }
    var externalAccountInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val selectedProviderConfig = remember(serviceConfigs, selectedProvider) {
        serviceConfigs.firstOrNull { it.serviceCode == selectedProvider.code }
    }
    val selectedProviderEnabled = selectedProviderConfig?.enabled != false

    val parsedAmountCents = remember(amountInput) { SecurityUtils.parseSdgToCents(amountInput) ?: 0L }
    val feeCents = remember(parsedAmountCents, modeTab, selectedProviderConfig) {
        if (modeTab == 0) {
            SecurityUtils.calculateFeeCents(parsedAmountCents, 100L, 500L)
        } else if (selectedProviderConfig != null) {
            SecurityUtils.computeServiceTotals(parsedAmountCents, selectedProviderConfig.feePercentage, 0.0).first
        } else {
            SecurityUtils.calculateFeeCents(parsedAmountCents, 75L, 500L)
        }
    }
    val totalDebitCents = parsedAmountCents + feeCents

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeLabel)
                }
                Text(strings.transferTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }

        item { SandboxModeBanner(strings.sandboxBanner) }

        item {
            TabRow(selectedTabIndex = modeTab) {
                Tab(
                    selected = modeTab == 0,
                    onClick = { modeTab = 0; localError = null },
                    text = { Text(if (strings.isArabic) "هاتف / محفظة J-CASH" else "Phone / J-CASH Wallet") }
                )
                Tab(
                    selected = modeTab == 1,
                    onClick = { modeTab = 1; localError = null },
                    text = { Text(if (strings.isArabic) "بنك / مزود دفع" else "Bank / Provider") }
                )
            }
        }

        if (modeTab == 0) {
            item {
                OutlinedTextField(
                    value = recipientInput,
                    onValueChange = {
                        recipientInput = it
                        if (verifiedRecipient != null) onClearRecipient()
                    },
                    label = { Text(strings.recipientInputLabel) },
                    placeholder = { Text("+249912345678 / JC-123456") },
                    singleLine = true,
                    trailingIcon = {
                        TextButton(
                            onClick = { onLookupRecipient(recipientInput) },
                            enabled = !busy && recipientInput.isNotBlank(),
                            modifier = Modifier.testTag("verify_recipient_button")
                        ) {
                            Text(strings.verifyRecipient)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_recipient_input")
                )
            }

            item {
                AnimatedVisibility(visible = verifiedRecipient != null) {
                    verifiedRecipient?.let { rec ->
                        Surface(
                            color = StatusSuccess.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, StatusSuccess, RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, tint = StatusSuccess)
                                Column {
                                    Text(strings.recipientVerified, style = MaterialTheme.typography.labelMedium, color = StatusSuccess)
                                    Text(rec.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("${rec.walletNumber} • ${rec.phone}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SudanPartnerCatalog.bankAndBillerProviders.forEach { provider ->
                        val cfg = serviceConfigs.firstOrNull { it.serviceCode == provider.code }
                        val enabled = cfg?.enabled != false
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selectedProvider.code == provider.code) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedProvider = provider }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (strings.isArabic) provider.nameAr else provider.nameEn, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (!enabled) strings.serviceDisabledLabel
                                        else if (strings.isArabic) provider.integrationStatusAr else provider.integrationStatusEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                RadioButton(
                                    selected = selectedProvider.code == provider.code,
                                    onClick = { selectedProvider = provider }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = externalAccountInput,
                        onValueChange = { externalAccountInput = it },
                        label = { Text(if (strings.isArabic) "رقم الحساب المصرفي / رقم الفاتورة" else "Bank Account / Biller Ref") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = amountInput,
                onValueChange = { amountInput = it },
                label = { Text(strings.amountSdgLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transfer_amount_input")
            )
        }

        // Fee & Idempotency Breakdown Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BreakdownRow(strings.availableBalance, SecurityUtils.formatSdg(wallet.availableBalanceCents, strings.isArabic))
                    BreakdownRow(strings.transferFeeLabel, SecurityUtils.formatSdg(feeCents, strings.isArabic))
                    BreakdownRow(strings.totalDebitLabel, SecurityUtils.formatSdg(totalDebitCents, strings.isArabic), highlight = true)
                    Text(
                        text = "Idempotency Key: ${idempotencyKey.take(18)}...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                label = { Text(strings.noteOptionalLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OutlinedTextField(
                value = pinInput,
                onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinInput = it },
                label = { Text(if (biometricTxConfirmEnabled) strings.pinFallbackLabel else strings.pinLabel) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transfer_pin_input")
            )
        }

        if (localError != null) {
            item {
                Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
        }

        item {
            val dispatchTransfer: (String, Boolean) -> Unit = { usedPin, bioVerified ->
                if (modeTab == 0) {
                    val txType = if (recipientInput.trim().startsWith("JC", ignoreCase = true)) "P2P_WALLET" else "P2P_PHONE"
                    onExecuteP2P(verifiedRecipient!!, parsedAmountCents, usedPin, txType, noteInput.takeIf { it.isNotBlank() }, bioVerified)
                } else {
                    val kind = if (selectedProvider.type == "BILLER") "BILL_PAYMENT" else "BANK_TRANSFER"
                    onExecuteExternal(
                        selectedProvider.code,
                        if (strings.isArabic) selectedProvider.nameAr else selectedProvider.nameEn,
                        externalAccountInput.trim(),
                        parsedAmountCents,
                        kind,
                        usedPin,
                        bioVerified
                    )
                }
            }

            Button(
                onClick = {
                    when {
                        parsedAmountCents <= 0L -> localError = if (strings.isArabic) "أدخل مبلغاً صحيحاً" else "Enter a valid amount"
                        totalDebitCents > wallet.availableBalanceCents -> localError = if (strings.isArabic) "الرصيد غير كافٍ" else "Insufficient balance"
                        modeTab == 0 && verifiedRecipient == null -> localError = if (strings.isArabic) "يرجى التحقق من المستلم أولاً" else "Please verify recipient first"
                        modeTab == 1 && !selectedProviderEnabled -> localError = strings.serviceDisabledLabel
                        modeTab == 1 && externalAccountInput.isBlank() -> localError = if (strings.isArabic) "أدخل رقم الحساب المستهدف" else "Enter target account"
                        biometricTxConfirmEnabled && pinInput.length != 4 -> {
                            localError = null
                            BiometricHelper.authenticate(
                                context = context,
                                title = strings.authorizeBiometricLabel,
                                subtitle = SecurityUtils.formatSdg(totalDebitCents, strings.isArabic),
                                negativeButtonText = strings.closeLabel,
                                onSuccess = { dispatchTransfer("", true) },
                                onCancelledOrFailed = {
                                    localError = if (strings.isArabic) "أدخل الرقم السري المكون من 4 أرقام كخيار احتياطي" else "Enter 4-digit PIN as fallback"
                                },
                                onUnavailable = {
                                    localError = if (strings.isArabic) "البصمة غير متوفرة، أدخل الرقم السري" else "Biometrics unavailable, enter 4-digit PIN"
                                }
                            )
                        }
                        pinInput.length != 4 -> localError = if (strings.isArabic) "أدخل الرقم السري المكون من 4 أرقام" else "Enter your 4-digit PIN"
                        else -> {
                            localError = null
                            dispatchTransfer(pinInput, false)
                        }
                    }
                },
                enabled = !busy && (modeTab == 0 || selectedProviderEnabled),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("confirm_transfer_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Icon(
                        if (biometricTxConfirmEnabled && pinInput.isEmpty()) Icons.Default.Fingerprint else Icons.AutoMirrored.Filled.Send,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (biometricTxConfirmEnabled && pinInput.isEmpty()) strings.authorizeBiometricLabel else strings.confirmTransfer,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownRow(label: String, value: String, highlight: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.SemiBold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun ServicesAndTelecomScreen(
    profile: UserProfile,
    wallet: Wallet,
    serviceConfigs: List<ServiceConfig> = emptyList(),
    biometricTxConfirmEnabled: Boolean = false,
    telecomOrders: List<TelecomOrder>,
    busy: Boolean,
    onVerifyPin: (String) -> Boolean = { true },
    onExecuteRecharge: (bundle: TelecomBundleOption, targetPhone: String) -> Unit,
    onOpenAgentPortal: () -> Unit,
    onOpenMerchantPortal: () -> Unit,
    onOpenAdminDashboard: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenGames: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var selectedProvider by remember { mutableStateOf("ZAIN") }
    var serviceTab by remember { mutableIntStateOf(0) } // 0 = AIRTIME, 1 = DATA_BUNDLE
    var phoneInput by remember { mutableStateOf(profile.phone) }
    var selectedBundle by remember {
        mutableStateOf(SudanPartnerCatalog.telecomBundles.first { it.providerCode == "ZAIN" && it.serviceType == "AIRTIME" })
    }
    var localError by remember { mutableStateOf<String?>(null) }
    var showPinFallbackDialog by remember { mutableStateOf(false) }

    val selectedProviderEnabled = remember(serviceConfigs, selectedProvider) {
        serviceConfigs.firstOrNull { it.serviceCode == selectedProvider }?.enabled != false
    }

    val filteredBundles = remember(selectedProvider, serviceTab) {
        val type = if (serviceTab == 0) "AIRTIME" else "DATA_BUNDLE"
        SudanPartnerCatalog.telecomBundles.filter { it.providerCode == selectedProvider && it.serviceType == type }
    }

    LaunchedEffect(filteredBundles) {
        filteredBundles.firstOrNull()?.let { selectedBundle = it }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(strings.navServices, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }

        item { SandboxModeBanner(strings.sandboxBanner) }

        // Ecosystem Portals Row (Agent, Merchant, Bank/Bills, Admin)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PortalTile(
                    title = if (strings.isArabic) "بوابة الوكيل" else "Agents",
                    icon = Icons.Default.SupportAgent,
                    modifier = Modifier.weight(1f),
                    testTag = "portal_agents_button",
                    onClick = onOpenAgentPortal
                )
                PortalTile(
                    title = if (strings.isArabic) "بوابة التاجر" else "Merchants",
                    icon = Icons.Default.Storefront,
                    modifier = Modifier.weight(1f),
                    testTag = "portal_merchants_button",
                    onClick = onOpenMerchantPortal
                )
                PortalTile(
                    title = if (strings.isArabic) "فواتير وبنوك" else "Banks/Bills",
                    icon = Icons.Default.AccountBalance,
                    modifier = Modifier.weight(1f),
                    testTag = "portal_bills_button",
                    onClick = onOpenTransfer
                )
                PortalTile(
                    title = if (strings.isArabic) "الإدارة" else "Admin",
                    icon = Icons.Default.AdminPanelSettings,
                    modifier = Modifier.weight(1f),
                    testTag = "portal_admin_button",
                    onClick = onOpenAdminDashboard
                )
            }
        }

        // Games & Apps Digital Store Card
        item {
            Card(
                onClick = onOpenGames,
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("services_games_apps_card")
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SportsEsports,
                            contentDescription = strings.gamesAppsTitle,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                        Column {
                            Text(
                                text = strings.gamesAppsTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (strings.isArabic) "ببجي (PUBG) • فري فاير • Google Play • اشتراكات" else "PUBG UC • Free Fire • Google Play • Streaming",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Telecom Center Header
        item {
            Text(strings.telecomTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        // Telecom Provider Selector (Zain, Sudani, MTN)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple("ZAIN", "Zain Sudan", ZainBrand),
                    Triple("SUDANI", "Sudani", SudaniBrand),
                    Triple("MTN", "MTN Sudan", MtnBrand)
                ).forEach { (code, label, brandColor) ->
                    val selected = selectedProvider == code
                    Surface(
                        color = if (selected) brandColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) brandColor else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedProvider = code }
                            .testTag("telecom_provider_$code")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        item {
            TabRow(selectedTabIndex = serviceTab) {
                Tab(selected = serviceTab == 0, onClick = { serviceTab = 0 }, text = { Text(strings.airtimeTab) })
                Tab(selected = serviceTab == 1, onClick = { serviceTab = 1 }, text = { Text(strings.dataBundlesTab) })
            }
        }

        item {
            OutlinedTextField(
                value = phoneInput,
                onValueChange = { phoneInput = it },
                label = { Text(strings.sudanPhoneLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("telecom_phone_input")
            )
        }

        items(filteredBundles, key = { it.id }) { bundle ->
            val isChosen = selectedBundle.id == bundle.id
            Surface(
                color = if (isChosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (isChosen) 2.dp else 1.dp,
                        color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { selectedBundle = bundle }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (strings.isArabic) bundle.nameAr else bundle.nameEn, fontWeight = FontWeight.SemiBold)
                    Text(
                        SecurityUtils.formatSdg(bundle.amountCents, strings.isArabic),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (localError != null) {
            item { Text(localError!!, color = MaterialTheme.colorScheme.error) }
        }

        item {
            if (!selectedProviderEnabled) {
                Text(strings.serviceDisabledLabel, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = {
                    if (!selectedProviderEnabled) {
                        localError = strings.serviceDisabledLabel
                    } else if (!SecurityUtils.isValidSudanesePhone(phoneInput)) {
                        localError = if (strings.isArabic) "أدخل رقم هاتف سوداني صحيح" else "Enter valid Sudanese phone"
                    } else if (wallet.availableBalanceCents < selectedBundle.amountCents) {
                        localError = if (strings.isArabic) "الرصيد غير كافٍ" else "Insufficient wallet balance"
                    } else if (biometricTxConfirmEnabled) {
                        localError = null
                        BiometricHelper.authenticate(
                            context = context,
                            title = strings.authorizeBiometricLabel,
                            subtitle = if (strings.isArabic) selectedBundle.nameAr else selectedBundle.nameEn,
                            negativeButtonText = strings.pinLabel,
                            onSuccess = { onExecuteRecharge(selectedBundle, phoneInput) },
                            onCancelledOrFailed = { showPinFallbackDialog = true },
                            onUnavailable = { showPinFallbackDialog = true }
                        )
                    } else {
                        localError = null
                        onExecuteRecharge(selectedBundle, phoneInput)
                    }
                },
                enabled = !busy && selectedProviderEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_recharge_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (biometricTxConfirmEnabled) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = if (biometricTxConfirmEnabled) {
                        "${strings.authorizeBiometricLabel} (${SecurityUtils.formatSdg(selectedBundle.amountCents, strings.isArabic)})"
                    } else {
                        "${strings.confirmRecharge} (${SecurityUtils.formatSdg(selectedBundle.amountCents, strings.isArabic)})"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (telecomOrders.isNotEmpty()) {
            item {
                Text(
                    text = if (strings.isArabic) "سجل عمليات الشحن" else "Recharge History",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(telecomOrders.take(5), key = { it.id }) { order ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${order.provider} • ${order.bundleName}", fontWeight = FontWeight.SemiBold)
                            Text("${order.phoneNumber} • ${order.referenceNumber}", style = MaterialTheme.typography.bodyMedium)
                        }
                        StatusPill(order.status)
                    }
                }
            }
        }
    }

    if (showPinFallbackDialog) {
        var pinInput by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinFallbackDialog = false },
            title = { Text(strings.pinFallbackLabel, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinInput = it },
                        label = { Text(strings.pinLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError != null) {
                        Text(pinError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinInput.length != 4) {
                            pinError = if (strings.isArabic) "أدخل 4 أرقام" else "Enter 4 digits"
                        } else if (!onVerifyPin(pinInput)) {
                            pinError = if (strings.isArabic) "الرقم السري غير صحيح" else "Incorrect PIN"
                        } else {
                            showPinFallbackDialog = false
                            onExecuteRecharge(selectedBundle, phoneInput)
                        }
                    }
                ) {
                    Text(strings.confirmRecharge)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinFallbackDialog = false }) { Text(strings.closeLabel) }
            }
        )
    }
}

@Composable
private fun PortalTile(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
