package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.example.data.model.DigitalProduct
import com.example.data.model.ServiceConfig
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.ui.components.SandboxModeBanner
import com.example.ui.theme.NileGoldSoft
import com.example.ui.theme.StatusSuccess

@Composable
fun GamesAndAppsScreen(
    profile: UserProfile,
    wallet: Wallet,
    products: List<DigitalProduct>,
    serviceConfigs: List<ServiceConfig>,
    biometricTxConfirmEnabled: Boolean = false,
    busy: Boolean,
    onPurchaseProduct: (product: DigitalProduct, targetAccountId: String, pin: String, biometricVerified: Boolean) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val categories = listOf(
        "PUBG" to if (strings.isArabic) "ببجي (PUBG)" else "PUBG Mobile",
        "FREE_FIRE" to if (strings.isArabic) "فري فاير" else "Free Fire",
        "GOOGLE_PLAY" to if (strings.isArabic) "بطاقات Google Play" else "Google Play",
        "STREAMING" to if (strings.isArabic) "اشتراكات وتطبيقات" else "Streaming & Apps"
    )
    var selectedCategory by remember { mutableStateOf("PUBG") }
    val filteredProducts = remember(products, selectedCategory) {
        products.filter { it.category == selectedCategory }
    }
    var selectedProduct by remember(filteredProducts) { mutableStateOf(filteredProducts.firstOrNull()) }
    var targetAccountInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val activeServiceConfig = remember(selectedProduct, serviceConfigs) {
        selectedProduct?.let { prod -> serviceConfigs.firstOrNull { it.serviceCode == prod.serviceCode } }
    }
    val serviceEnabled = activeServiceConfig?.enabled != false
    val totals = remember(selectedProduct, activeServiceConfig) {
        selectedProduct?.let { prod ->
            SecurityUtils.computeServiceTotals(
                grossCents = prod.priceSdgCents,
                feePercentage = activeServiceConfig?.feePercentage ?: 0.0,
                discountPercentage = activeServiceConfig?.discountPercentage ?: 0.0
            )
        } ?: Triple(0L, 0L, 0L)
    }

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
                Text(strings.gamesAppsTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }

        item { SandboxModeBanner(strings.sandboxBanner) }

        // Category Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { (catKey, label) ->
                    FilterChip(
                        selected = selectedCategory == catKey,
                        onClick = { selectedCategory = catKey; localError = null },
                        label = { Text(label, fontWeight = FontWeight.SemiBold) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (catKey) {
                                    "PUBG", "FREE_FIRE" -> Icons.Default.SportsEsports
                                    "GOOGLE_PLAY" -> Icons.Default.Shop
                                    else -> Icons.Default.Subscriptions
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("games_cat_$catKey")
                    )
                }
            }
        }

        if (!serviceEnabled) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (strings.isArabic) "تم إيقاف هذه الخدمة مؤقتاً من لوحة الإدارة." else "This digital service is temporarily paused by Admin.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        items(filteredProducts, key = { it.productId }) { product ->
            val chosen = selectedProduct?.productId == product.productId
            Surface(
                color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (chosen) 2.dp else 1.dp,
                        color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = product.available) { selectedProduct = product }
                    .testTag("digital_product_${product.productId}")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(product.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (product.available) (if (strings.isArabic) "تسليم فوري للكود" else "Instant Digital Code") else (if (strings.isArabic) "غير متوفر" else "Unavailable"),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (product.available) StatusSuccess else MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = SecurityUtils.formatSdg(product.priceSdgCents, strings.isArabic),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (selectedProduct != null) {
            item {
                OutlinedTextField(
                    value = targetAccountInput,
                    onValueChange = { targetAccountInput = it },
                    label = {
                        Text(
                            when (selectedCategory) {
                                "PUBG", "FREE_FIRE" -> if (strings.isArabic) "معرف اللاعب (Player ID)" else "Player ID"
                                else -> if (strings.isArabic) "البريد الإلكتروني / رقم الحساب" else "Account Email / Identifier"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("digital_target_input")
                )
            }

            item {
                Surface(
                    color = NileGoldSoft.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val (feeCents, discountCents, netDebitCents) = totals
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (strings.isArabic) "السعر الأساسي" else "Base Price")
                            Text(SecurityUtils.formatSdg(selectedProduct!!.priceSdgCents, strings.isArabic), fontWeight = FontWeight.SemiBold)
                        }
                        if (feeCents > 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(strings.transferFeeLabel)
                                Text(SecurityUtils.formatSdg(feeCents, strings.isArabic))
                            }
                        }
                        if (discountCents > 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(if (strings.isArabic) "خصم J-CASH" else "J-CASH Discount", color = StatusSuccess)
                                Text("-${SecurityUtils.formatSdg(discountCents, strings.isArabic)}", color = StatusSuccess, fontWeight = FontWeight.Bold)
                            }
                        }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(strings.totalDebitLabel, fontWeight = FontWeight.Bold)
                            Text(SecurityUtils.formatSdg(netDebitCents, strings.isArabic), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pinInput = it },
                    label = { Text(if (biometricTxConfirmEnabled) strings.pinFallbackLabel else strings.pinLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("digital_pin_input")
                )
            }

            if (localError != null) {
                item { Text(localError!!, color = MaterialTheme.colorScheme.error) }
            }

            item {
                Button(
                    onClick = {
                        val prod = selectedProduct!!
                        val netDebit = totals.third
                        when {
                            !serviceEnabled || !prod.available -> localError = if (strings.isArabic) "المنتج غير متاح حالياً" else "Product currently disabled"
                            targetAccountInput.trim().length < 3 -> localError = if (strings.isArabic) "أدخل معرف اللاعب أو الحساب" else "Enter valid Player ID / Account"
                            wallet.availableBalanceCents < netDebit -> localError = if (strings.isArabic) "الرصيد غير كافٍ" else "Insufficient wallet balance"
                            biometricTxConfirmEnabled && pinInput.length != 4 -> {
                                localError = null
                                BiometricHelper.authenticate(
                                    context = context,
                                    title = strings.authorizeBiometricLabel,
                                    subtitle = prod.title,
                                    negativeButtonText = strings.closeLabel,
                                    onSuccess = {
                                        onPurchaseProduct(prod, targetAccountInput.trim(), "", true)
                                    },
                                    onCancelledOrFailed = {
                                        localError = if (strings.isArabic) "أدخل الرقم السري المكون من 4 أرقام كخيار احتياطي" else "Enter 4-digit PIN as fallback"
                                    },
                                    onUnavailable = {
                                        localError = if (strings.isArabic) "البصمة غير متوفرة، أدخل الرقم السري" else "Biometrics unavailable, enter 4-digit PIN"
                                    }
                                )
                            }
                            pinInput.length != 4 -> localError = if (strings.isArabic) "أدخل الرقم السري المكون من 4 أرقام" else "Enter 4-digit PIN"
                            else -> {
                                localError = null
                                onPurchaseProduct(prod, targetAccountInput.trim(), pinInput, false)
                                pinInput = ""
                            }
                        }
                    },
                    enabled = !busy && serviceEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("confirm_digital_purchase_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            if (biometricTxConfirmEnabled && pinInput.isEmpty()) Icons.Default.Fingerprint else Icons.Default.ShoppingCartCheckout,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (biometricTxConfirmEnabled && pinInput.isEmpty()) {
                                "${strings.authorizeBiometricLabel} (${SecurityUtils.formatSdg(totals.third, strings.isArabic)})"
                            } else if (strings.isArabic) {
                                "شراء وإصدار الكود (${SecurityUtils.formatSdg(totals.third, true)})"
                            } else {
                                "Purchase Now (${SecurityUtils.formatSdg(totals.third, false)})"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
