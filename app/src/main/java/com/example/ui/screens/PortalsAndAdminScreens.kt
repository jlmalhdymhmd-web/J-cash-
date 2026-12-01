package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalAppStrings
import com.example.core.security.SecurityUtils
import com.example.data.adapters.SudanPartnerCatalog
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess

@Composable
fun HistoryAndLedgerScreen(
    currentUid: String,
    transactions: List<WalletTransaction>,
    ledgerEntries: List<LedgerEntry>,
    auditLogs: List<AuditLog>,
    initialTab: Int = 0,
    onSelectTransaction: (WalletTransaction) -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(strings.navHistory) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(if (strings.isArabic) "دفتر القيود" else "Ledger") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text(if (strings.isArabic) "سجل التدقيق" else "Audit") }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    if (transactions.isEmpty()) {
                        item { Text(strings.noTransactionsYet, style = MaterialTheme.typography.bodyMedium) }
                    } else {
                        items(transactions, key = { it.id }) { tx ->
                            TransactionRow(
                                tx = tx,
                                currentUid = currentUid,
                                isArabic = strings.isArabic,
                                onClick = { onSelectTransaction(tx) }
                            )
                        }
                    }
                }
                1 -> {
                    item {
                        Text(
                            text = strings.ledgerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(ledgerEntries, key = { it.id }) { entry ->
                        val isDebit = entry.entryType == "DEBIT"
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "${entry.entryType} • ${entry.accountCategory}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isDebit) StatusError else StatusSuccess,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(entry.description, style = MaterialTheme.typography.bodyMedium)
                                    Text(entry.referenceNumber, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    text = SecurityUtils.formatSdg(entry.amountCents, strings.isArabic),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                else -> {
                    items(auditLogs, key = { it.id }) { log ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(log.action, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(log.details, style = MaterialTheme.typography.bodyMedium)
                                if (!log.deviceModel.isNullOrBlank()) {
                                    Text(log.deviceModel, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AgentPortalScreen(
    agent: AgentAccount?,
    busy: Boolean,
    onApplyAgent: (businessName: String, city: String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    var businessName by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("الخرطوم") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeLabel) }
                Text(strings.agentPortalTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }

        item { SandboxModeBanner(strings.sandboxBanner) }

        if (agent == null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (strings.isArabic) "التقديم لحساب وكيل J-CASH" else "Apply for J-CASH Agent Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (strings.isArabic) "لا يسمح للوكيل بتنفيذ عمليات الإيداع أو السحب للعملاء إلا بعد التحقق من هويته واعتماده من الإدارة." else "Agents can execute cash-in/cash-out only after KYC verification and Admin approval.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = businessName,
                            onValueChange = { businessName = it },
                            label = { Text(if (strings.isArabic) "اسم المركز / النشاط" else "Agent Business Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            label = { Text(if (strings.isArabic) "المدينة (الخرطوم، بحري، أم درمان...)" else "City") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { if (businessName.isNotBlank()) onApplyAgent(businessName, city) },
                            enabled = !busy && businessName.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("apply_agent_button")
                        ) {
                            Text(if (strings.isArabic) "إرسال طلب الاعتماد" else "Submit Agent Application")
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(agent.businessName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            StatusPill(agent.status)
                        }
                        Text("${if (strings.isArabic) "رقم الوكيل" else "Agent Code"}: ${agent.agentCode}", fontWeight = FontWeight.SemiBold)
                        Text("${if (strings.isArabic) "المستوى" else "Tier"}: ${agent.tier} (${agent.commissionRateBps / 100.0}% commission)")
                        Text("${if (strings.isArabic) "العمولات المكتسبة" else "Earned Commissions"}: ${SecurityUtils.formatSdg(agent.totalCommissionCents, strings.isArabic)}")
                        Text("${if (strings.isArabic) "رصيد تشغيل الوكيل" else "Agent Float"}: ${SecurityUtils.formatSdg(agent.floatBalanceCents, strings.isArabic)}")
                        if (!agent.rejectionReason.isNullOrBlank()) {
                            Text(agent.rejectionReason, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MerchantPortalScreen(
    merchant: MerchantAccount?,
    payments: List<MerchantPayment>,
    busy: Boolean,
    onCreateMerchant: (businessName: String, category: String) -> Unit,
    onCreatePaymentRequest: (MerchantAccount, Long) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    var businessName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("تجارة عامة") }
    var invoiceAmount by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeLabel) }
                Text(strings.merchantPortalTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }

        item { SandboxModeBanner(strings.sandboxBanner) }

        if (merchant == null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (strings.isArabic) "إنشاء حساب تاجر واستقبال مدفوعات QR" else "Activate Merchant Account & QR POS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = businessName,
                            onValueChange = { businessName = it },
                            label = { Text(if (strings.isArabic) "اسم النشاط التجاري" else "Business Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = category,
                            onValueChange = { category = it },
                            label = { Text(if (strings.isArabic) "التصنيف التجاري" else "Category") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { if (businessName.isNotBlank()) onCreateMerchant(businessName, category) },
                            enabled = !busy && businessName.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("create_merchant_button")
                        ) {
                            Text(if (strings.isArabic) "تفعيل حساب التاجر" else "Create Merchant Account")
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(merchant.businessName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            StatusPill(merchant.status)
                        }
                        Text("${if (strings.isArabic) "رقم التاجر" else "Merchant Code"}: ${merchant.merchantCode}")
                        DeterministicQrView(payload = merchant.qrPayload)
                        Text(
                            text = if (strings.isArabic) "يتم التحقق من كل عملية دفع في الخادم ودفتر القيود — لا تُقبل صور الإيصالات كدليل دفع." else "Every payment is verified server-side in the ledger; receipt screenshots are never accepted as proof.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (strings.isArabic) "إنشاء طلب دفع (فاتورة QR)" else "Create Payment Request",
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = invoiceAmount,
                            onValueChange = { invoiceAmount = it },
                            label = { Text(strings.amountSdgLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                SecurityUtils.parseSdgToCents(invoiceAmount)?.let { cents ->
                                    onCreatePaymentRequest(merchant, cents)
                                    invoiceAmount = ""
                                }
                            },
                            enabled = !busy && SecurityUtils.parseSdgToCents(invoiceAmount) != null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (strings.isArabic) "إصدار طلب الدفع" else "Generate Invoice")
                        }
                    }
                }
            }

            items(payments, key = { it.id }) { pay ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(pay.referenceCode, fontWeight = FontWeight.Bold)
                            Text(SecurityUtils.formatSdg(pay.amountCents, strings.isArabic))
                        }
                        StatusPill(pay.status)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminDashboardScreen(
    isAdmin: Boolean,
    users: List<UserProfile>,
    transactions: List<WalletTransaction>,
    agents: List<AgentAccount>,
    merchants: List<MerchantAccount>,
    tickets: List<SupportTicket>,
    serviceConfigs: List<ServiceConfig>,
    digitalProducts: List<DigitalProduct>,
    onApproveAgent: (agentId: String, approve: Boolean, tier: String) -> Unit,
    onToggleUserStatus: (targetUid: String, suspend: Boolean) -> Unit,
    onReplyTicket: (ticketId: String, reply: String, status: String) -> Unit,
    onSeedCatalog: () -> Unit,
    onUpdateServiceConfig: (ServiceConfig) -> Unit,
    onApplyFxRate: (Double) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    var adminTab by remember { mutableIntStateOf(0) }
    var userSearch by remember { mutableStateOf("") }
    var fxPctInput by remember { mutableStateOf("0") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeLabel) }
                Text(strings.adminDashboardTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }

        if (!isAdmin) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (strings.isArabic) "صلاحيات الإدارة محمية بنظام RBAC" else "RBAC-Protected Admin Access",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (strings.isArabic) "للحفاظ على الأمان المالي، لا يمكن تعديل الأرصدة مباشرة أو استعراض بيانات المستخدمين إلا عبر حسابات الإدارة المعتمدة في قاعدة البيانات مع سجل تدقيق إلزامي." else "To protect financial integrity, direct user/agent administration and system reports are restricted to verified Admin accounts with mandatory audit trails.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else {
            // Admin KPIs
            item {
                val successCount = transactions.count { it.status == "SUCCESS" }
                val rejectedCount = transactions.count { it.status == "REJECTED" }
                val totalFees = transactions.sumOf { it.feeCents }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AdminKpiCard(if (strings.isArabic) "المستخدمين" else "Users", "${users.size}", Modifier.weight(1f))
                        AdminKpiCard(if (strings.isArabic) "الوكلاء" else "Agents", "${agents.size}", Modifier.weight(1f))
                        AdminKpiCard(if (strings.isArabic) "التجار" else "Merchants", "${merchants.size}", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AdminKpiCard(if (strings.isArabic) "العمليات الناجحة" else "Succeeded", "$successCount", Modifier.weight(1f))
                        AdminKpiCard(if (strings.isArabic) "المرفوضة" else "Rejected", "$rejectedCount", Modifier.weight(1f))
                        AdminKpiCard(if (strings.isArabic) "الرسوم" else "Fees", SecurityUtils.formatSdg(totalFees, false), Modifier.weight(1f))
                    }
                }
            }

            item {
                TabRow(selectedTabIndex = adminTab) {
                    Tab(selected = adminTab == 0, onClick = { adminTab = 0 }, text = { Text(if (strings.isArabic) "المستخدمون" else "Users") })
                    Tab(selected = adminTab == 1, onClick = { adminTab = 1 }, text = { Text(if (strings.isArabic) "الوكلاء" else "Agents") })
                    Tab(selected = adminTab == 2, onClick = { adminTab = 2 }, text = { Text(if (strings.isArabic) "المزودون" else "Providers") })
                    Tab(selected = adminTab == 3, onClick = { adminTab = 3 }, text = { Text(if (strings.isArabic) "التذاكر" else "Tickets") })
                }
            }

            when (adminTab) {
                0 -> {
                    item {
                        OutlinedTextField(
                            value = userSearch,
                            onValueChange = { userSearch = it },
                            label = { Text(if (strings.isArabic) "بحث بالاسم أو الهاتف" else "Search name or phone") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val filtered = users.filter {
                        userSearch.isBlank() || it.fullName.contains(userSearch, true) || it.phone.contains(userSearch)
                    }
                    items(filtered, key = { it.id }) { u ->
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(u.fullName, fontWeight = FontWeight.Bold)
                                    Text("${u.phone} • ${u.walletNumber}", style = MaterialTheme.typography.bodyMedium)
                                    StatusPill(u.accountStatus)
                                }
                                TextButton(onClick = { onToggleUserStatus(u.userId, u.accountStatus == "ACTIVE") }) {
                                    Text(if (u.accountStatus == "ACTIVE") (if (strings.isArabic) "تعليق" else "Suspend") else (if (strings.isArabic) "تفعيل" else "Activate"))
                                }
                            }
                        }
                    }
                }
                1 -> {
                    items(agents, key = { it.id }) { ag ->
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${ag.businessName} (${ag.city})", fontWeight = FontWeight.Bold)
                                    StatusPill(ag.status)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onApproveAgent(ag.id, true, "CERTIFIED") }) {
                                        Text(if (strings.isArabic) "اعتماد وكيل" else "Approve")
                                    }
                                    OutlinedButton(onClick = { onApproveAgent(ag.id, false, "STANDARD") }) {
                                        Text(if (strings.isArabic) "رفض" else "Reject")
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSeedCatalog,
                                modifier = Modifier.fillMaxWidth().testTag("admin_seed_catalog_button")
                            ) {
                                Text(if (strings.isArabic) "تهيئة الخدمات والباقات في Firestore" else "Seed Default Services & Products")
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = fxPctInput,
                                    onValueChange = { fxPctInput = it },
                                    label = { Text(if (strings.isArabic) "تعديل أسعار الصرف (%)" else "FX Price Change (%)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        fxPctInput.toDoubleOrNull()?.let { pct ->
                                            if (pct != 0.0) onApplyFxRate(pct)
                                        }
                                    }
                                ) {
                                    Text(if (strings.isArabic) "تطبيق" else "Apply")
                                }
                            }
                        }
                    }
                    items(serviceConfigs, key = { it.serviceCode }) { cfg ->
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${cfg.serviceName} (${cfg.serviceCode})", fontWeight = FontWeight.Bold)
                                    Text(
                                        "${cfg.category} • Fee: ${cfg.feePercentage}% • Disc: ${cfg.discountPercentage}% • MinVer: ${cfg.minVersionRequired}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Switch(
                                    checked = cfg.enabled,
                                    onCheckedChange = { checked ->
                                        onUpdateServiceConfig(cfg.copy(enabled = checked))
                                    }
                                )
                            }
                        }
                    }
                    items(digitalProducts, key = { it.productId }) { prod ->
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(prod.title, fontWeight = FontWeight.SemiBold)
                                Text(SecurityUtils.formatSdg(prod.priceSdgCents, strings.isArabic), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                else -> {
                    items(tickets, key = { it.id }) { tkt ->
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${tkt.ticketNumber} • ${tkt.subject}", fontWeight = FontWeight.Bold)
                                    StatusPill(tkt.status)
                                }
                                Text(tkt.message, style = MaterialTheme.typography.bodyMedium)
                                if (tkt.status != "RESOLVED") {
                                    Button(onClick = { onReplyTicket(tkt.id, "تمت مراجعة الطلب ومعالجته عبر الدعم الفني", "RESOLVED") }) {
                                        Text(if (strings.isArabic) "إغلاق مع رد" else "Resolve")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminKpiCard(label: String, value: String, modifier: Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
