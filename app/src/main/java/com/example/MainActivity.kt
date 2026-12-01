package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.i18n.ArabicStrings
import com.example.core.i18n.EnglishStrings
import com.example.core.i18n.LocalAppStrings
import com.example.core.security.BiometricHelper
import com.example.core.security.SecurityUtils
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repository.JCASHRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.PendingPhoneRegistration
import com.example.ui.auth.WalletOnboardingScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.BiometricLockScreen
import com.example.ui.components.ElectronicReceiptDialog
import com.example.ui.components.ForcedUpdateScreen
import com.example.ui.components.JCASHAnimatedSplashScreen
import com.example.ui.screens.*
import com.example.ui.theme.JCASHTheme
import com.example.ui.viewmodel.JCASHViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val WALLET = "wallet"
    const val SERVICES = "services"
    const val GAMES_APPS = "games_apps"
    const val HISTORY = "history"
    const val LEDGER = "ledger"
    const val ACCOUNT = "account"
    const val TRANSFER = "transfer"
    const val AGENT_PORTAL = "agent_portal"
    const val MERCHANT_PORTAL = "merchant_portal"
    const val ADMIN_DASHBOARD = "admin_dashboard"
    const val NOTIFICATIONS = "notifications"
    const val SUPPORT = "support"
    const val ABOUT = "about"
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppRoot()
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val prefsRepo = remember(context) { AppPreferencesRepository(context.applicationContext) }
    val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val scope = rememberCoroutineScope()

    val isArabic = prefs.language == "ar"
    val strings = if (isArabic) ArabicStrings else EnglishStrings
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var pendingRegistration by remember { mutableStateOf<PendingPhoneRegistration?>(null) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalAppStrings provides strings
    ) {
        JCASHTheme(darkTheme = prefs.darkMode) {
            if (showSplash) {
                JCASHAnimatedSplashScreen(onFinished = { showSplash = false })
                return@JCASHTheme
            }
            val user = currentUser
            if (user == null) {
                AuthScreen(
                    isArabic = isArabic,
                    onToggleLanguage = {
                        scope.launch {
                            prefsRepo.setLanguage(if (isArabic) "en" else "ar")
                        }
                    },
                    onPrepareRegistration = { pendingReg ->
                        pendingRegistration = pendingReg
                    },
                    onAuthSuccess = { pendingReg ->
                        pendingRegistration = pendingReg
                        currentUser = Firebase.auth.currentUser
                    }
                )
            } else {
                val uid = user.uid
                key(uid) {
                    val viewModel: JCASHViewModel = viewModel(
                        key = uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                val databaseId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(databaseId)
                                val repo = JCASHRepository(db)
                                val prefsRepository = AppPreferencesRepository(app)
                                JCASHViewModel(repo, prefsRepository, uid)
                            }
                        }
                    )
                    AuthenticatedShell(
                        viewModel = viewModel,
                        verifiedPhone = user.phoneNumber,
                        pendingRegistration = pendingRegistration,
                        onClearPendingRegistration = { pendingRegistration = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedShell(
    viewModel: JCASHViewModel,
    verifiedPhone: String?,
    pendingRegistration: PendingPhoneRegistration?,
    onClearPendingRegistration: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val walletState by viewModel.walletState.collectAsStateWithLifecycle()
    val minVersionRequired by viewModel.minVersionRequired.collectAsStateWithLifecycle()
    val sessionLocked by viewModel.sessionLocked.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val onSignOut: () -> Unit = {
        signOutUser(scope = scope) {
            onClearPendingRegistration()
        }
    }

    if (SecurityUtils.compareVersions(BuildConfig.VERSION_NAME, minVersionRequired) < 0) {
        ForcedUpdateScreen(
            currentVersion = BuildConfig.VERSION_NAME,
            minRequiredVersion = minVersionRequired
        )
        return
    }

    when {
        profileState is UiState.Loading || walletState is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text(strings.appNameAr, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        profileState is UiState.Error -> {
            ErrorFallbackScreen(
                message = (profileState as UiState.Error).message,
                onSignOut = onSignOut
            )
        }
        walletState is UiState.Error -> {
            ErrorFallbackScreen(
                message = (walletState as UiState.Error).message,
                onSignOut = onSignOut
            )
        }
        else -> {
            val profile = (profileState as UiState.Success<UserProfile?>).data
            val wallet = (walletState as UiState.Success<Wallet?>).data
            if (profile == null || wallet == null) {
                var autoCreateAttempted by remember(pendingRegistration) { mutableStateOf(false) }
                if (pendingRegistration != null && (!autoCreateAttempted || busy)) {
                    LaunchedEffect(pendingRegistration) {
                        autoCreateAttempted = true
                        viewModel.createWalletAccount(
                            fullName = pendingRegistration.fullName,
                            phone = pendingRegistration.phone,
                            pin = pendingRegistration.pin,
                            onComplete = onClearPendingRegistration
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(strings.verifyAndActivate, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                } else {
                    WalletOnboardingScreen(
                        verifiedPhone = verifiedPhone,
                        busy = busy,
                        feedbackMessage = feedback,
                        onCreateWallet = { fullName, phone, pin ->
                            viewModel.createWalletAccount(fullName, phone, pin) {
                                onClearPendingRegistration()
                            }
                        },
                        onSignOut = onSignOut
                    )
                }
            } else if (sessionLocked) {
                BiometricLockScreen(
                    profile = profile,
                    onRequestBiometric = {
                        BiometricHelper.authenticate(
                            context = context,
                            title = strings.appLockedTitle,
                            subtitle = strings.unlockBiometricLabel,
                            negativeButtonText = strings.closeLabel,
                            onSuccess = { viewModel.unlockSession() }
                        )
                    },
                    onSubmitPin = { pin -> viewModel.unlockSessionWithPin(profile, pin) },
                    onSignOut = onSignOut
                )
            } else {
                JCASHMainNavigation(
                    viewModel = viewModel,
                    profile = profile,
                    wallet = wallet,
                    onSignOut = onSignOut
                )
            }
        }
    }
}

@Composable
private fun ErrorFallbackScreen(message: String, onSignOut: () -> Unit) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
            Text(message, style = MaterialTheme.typography.bodyLarge)
            Button(onClick = onSignOut) { Text(strings.signOutLabel) }
        }
    }
}

@Composable
private fun JCASHMainNavigation(
    viewModel: JCASHViewModel,
    profile: UserProfile,
    wallet: Wallet,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val txState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val ledgerState by viewModel.ledgerState.collectAsStateWithLifecycle()
    val notifState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val telecomState by viewModel.telecomOrdersState.collectAsStateWithLifecycle()
    val agentState by viewModel.agentState.collectAsStateWithLifecycle()
    val merchantState by viewModel.merchantState.collectAsStateWithLifecycle()
    val merchantPaymentsState by viewModel.merchantPaymentsState.collectAsStateWithLifecycle()
    val ticketsState by viewModel.supportTicketsState.collectAsStateWithLifecycle()
    val kycState by viewModel.kycState.collectAsStateWithLifecycle()
    val auditState by viewModel.auditLogsState.collectAsStateWithLifecycle()

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminUsers by viewModel.adminUsers.collectAsStateWithLifecycle()
    val adminTxs by viewModel.adminTransactions.collectAsStateWithLifecycle()
    val adminAgents by viewModel.adminAgents.collectAsStateWithLifecycle()
    val adminMerchants by viewModel.adminMerchants.collectAsStateWithLifecycle()
    val adminTickets by viewModel.adminTickets.collectAsStateWithLifecycle()
    val serviceConfigs by viewModel.serviceConfigs.collectAsStateWithLifecycle()
    val digitalProducts by viewModel.digitalProducts.collectAsStateWithLifecycle()

    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val verifiedRecipient by viewModel.verifiedRecipient.collectAsStateWithLifecycle()
    val latestReceipt by viewModel.latestReceipt.collectAsStateWithLifecycle()
    val idempotencyKey by viewModel.currentIdempotencyKey.collectAsStateWithLifecycle()

    var inspectedTx by remember { mutableStateOf<WalletTransaction?>(null) }

    LaunchedEffect(feedback) {
        feedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedback()
        }
    }

    val transactions = (txState as? UiState.Success)?.data ?: emptyList()
    val ledgerEntries = (ledgerState as? UiState.Success)?.data ?: emptyList()
    val notifications = (notifState as? UiState.Success)?.data ?: emptyList()
    val telecomOrders = (telecomState as? UiState.Success)?.data ?: emptyList()
    val agent = (agentState as? UiState.Success)?.data
    val merchant = (merchantState as? UiState.Success)?.data
    val merchantPayments = (merchantPaymentsState as? UiState.Success)?.data ?: emptyList()
    val tickets = (ticketsState as? UiState.Success)?.data ?: emptyList()
    val kyc = (kycState as? UiState.Success)?.data
    val auditLogs = (auditState as? UiState.Success)?.data ?: emptyList()
    val unreadNotifCount = notifications.count { !it.read }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val bottomItems = listOf(
        Triple(Routes.HOME, strings.navHome, Icons.Default.Home),
        Triple(Routes.WALLET, strings.navWallet, Icons.Default.AccountBalanceWallet),
        Triple(Routes.SERVICES, strings.navServices, Icons.Default.GridView),
        Triple(Routes.HISTORY, strings.navHistory, Icons.AutoMirrored.Filled.ReceiptLong),
        Triple(Routes.ACCOUNT, strings.navAccount, Icons.Default.Person)
    )
    val showPrimaryChrome = currentRoute in bottomItems.map { it.first }

    val navigatePrimary: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail && showPrimaryChrome) {
                NavigationRail(
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    bottomItems.forEach { (route, label, icon) ->
                        NavigationRailItem(
                            selected = currentRoute == route,
                            onClick = { navigatePrimary(route) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useRail && showPrimaryChrome) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            bottomItems.forEach { (route, label, icon) ->
                                NavigationBarItem(
                                    selected = currentRoute == route,
                                    onClick = { navigatePrimary(route) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_$route")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            profile = profile,
                            wallet = wallet,
                            transactions = transactions,
                            unreadNotificationCount = unreadNotifCount,
                            balanceHidden = prefs.balanceHidden,
                            onToggleBalance = viewModel::toggleBalanceVisibility,
                            onNavigateTransfer = { navController.navigate(Routes.TRANSFER) },
                            onNavigateWallet = { navigatePrimary(Routes.WALLET) },
                            onNavigateTelecom = { navigatePrimary(Routes.SERVICES) },
                            onNavigateServices = { navigatePrimary(Routes.SERVICES) },
                            onNavigateGames = { navController.navigate(Routes.GAMES_APPS) },
                            onNavigateHistory = { navigatePrimary(Routes.HISTORY) },
                            onNavigateNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                            onNavigateSupport = { navController.navigate(Routes.SUPPORT) },
                            onSelectTransaction = { inspectedTx = it },
                            onCopiedWallet = {
                                scope.launch { snackbarHostState.showSnackbar(strings.copiedToast) }
                            }
                        )
                    }
                    composable(Routes.WALLET) {
                        WalletScreen(
                            profile = profile,
                            wallet = wallet,
                            serviceConfigs = serviceConfigs,
                            balanceHidden = prefs.balanceHidden,
                            biometricTxConfirmEnabled = prefs.biometricTxConfirmEnabled,
                            busy = busy,
                            onToggleBalance = viewModel::toggleBalanceVisibility,
                            onExecuteExternalOp = { code, name, target, cents, kind, pin, bioVerified ->
                                viewModel.executeExternalOperation(profile, wallet, code, name, target, cents, kind, pin, bioVerified)
                            },
                            onOpenLedger = { navController.navigate(Routes.LEDGER) },
                            onOpenTransfer = { navController.navigate(Routes.TRANSFER) },
                            onCopiedWallet = {
                                scope.launch { snackbarHostState.showSnackbar(strings.copiedToast) }
                            }
                        )
                    }
                    composable(Routes.SERVICES) {
                        ServicesAndTelecomScreen(
                            profile = profile,
                            wallet = wallet,
                            serviceConfigs = serviceConfigs,
                            biometricTxConfirmEnabled = prefs.biometricTxConfirmEnabled,
                            telecomOrders = telecomOrders,
                            busy = busy,
                            onVerifyPin = { pin -> viewModel.verifyWalletPin(profile, pin) },
                            onExecuteRecharge = { bundle, phone ->
                                viewModel.executeTelecomRecharge(profile, wallet, bundle, phone)
                            },
                            onOpenAgentPortal = { navController.navigate(Routes.AGENT_PORTAL) },
                            onOpenMerchantPortal = { navController.navigate(Routes.MERCHANT_PORTAL) },
                            onOpenAdminDashboard = { navController.navigate(Routes.ADMIN_DASHBOARD) },
                            onOpenTransfer = { navController.navigate(Routes.TRANSFER) },
                            onOpenGames = { navController.navigate(Routes.GAMES_APPS) }
                        )
                    }
                    composable(Routes.GAMES_APPS) {
                        GamesAndAppsScreen(
                            profile = profile,
                            wallet = wallet,
                            products = digitalProducts,
                            serviceConfigs = serviceConfigs,
                            biometricTxConfirmEnabled = prefs.biometricTxConfirmEnabled,
                            busy = busy,
                            onPurchaseProduct = { product, targetAccountId, pin, bioVerified ->
                                viewModel.purchaseDigitalProduct(profile, wallet, product, targetAccountId, pin, bioVerified)
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(Routes.HISTORY) {
                        HistoryAndLedgerScreen(
                            currentUid = profile.userId,
                            transactions = transactions,
                            ledgerEntries = ledgerEntries,
                            auditLogs = auditLogs,
                            initialTab = 0,
                            onSelectTransaction = { inspectedTx = it }
                        )
                    }
                    composable(Routes.LEDGER) {
                        HistoryAndLedgerScreen(
                            currentUid = profile.userId,
                            transactions = transactions,
                            ledgerEntries = ledgerEntries,
                            auditLogs = auditLogs,
                            initialTab = 1,
                            onSelectTransaction = { inspectedTx = it }
                        )
                    }
                    composable(Routes.ACCOUNT) {
                        val accountContext = LocalContext.current
                        AccountScreen(
                            profile = profile,
                            kyc = kyc,
                            darkMode = prefs.darkMode,
                            biometricEnabled = prefs.biometricEnabled,
                            biometricTxConfirmEnabled = prefs.biometricTxConfirmEnabled,
                            isAdmin = isAdmin,
                            onToggleDarkMode = viewModel::toggleDarkMode,
                            onToggleBiometric = { enable ->
                                if (enable) {
                                    BiometricHelper.authenticate(
                                        context = accountContext,
                                        title = strings.biometricLabel,
                                        subtitle = strings.appNameAr,
                                        negativeButtonText = strings.closeLabel,
                                        onSuccess = { viewModel.setBiometricEnabled(true) },
                                        onUnavailable = { viewModel.setBiometricEnabled(true) }
                                    )
                                } else {
                                    viewModel.setBiometricEnabled(false)
                                }
                            },
                            onToggleBiometricTxConfirm = { enable ->
                                if (enable) {
                                    BiometricHelper.authenticate(
                                        context = accountContext,
                                        title = strings.biometricTxLabel,
                                        subtitle = strings.biometricTxSubtitle,
                                        negativeButtonText = strings.closeLabel,
                                        onSuccess = { viewModel.setBiometricTxConfirmEnabled(true) },
                                        onUnavailable = { viewModel.setBiometricTxConfirmEnabled(true) }
                                    )
                                } else {
                                    viewModel.setBiometricTxConfirmEnabled(false)
                                }
                            },
                            onToggleLanguage = viewModel::toggleLanguage,
                            onUpdateAvatar = viewModel::updateUserAvatar,
                            onChangePin = { oldPin, newPin -> viewModel.changeWalletPin(profile, oldPin, newPin) },
                            onSubmitKyc = viewModel::submitKyc,
                            onOpenSupport = { navController.navigate(Routes.SUPPORT) },
                            onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                            onOpenAdmin = { navController.navigate(Routes.ADMIN_DASHBOARD) },
                            onOpenAbout = { navController.navigate(Routes.ABOUT) },
                            onSignOut = onSignOut
                        )
                    }
                    composable(Routes.TRANSFER) {
                        TransferScreen(
                            profile = profile,
                            wallet = wallet,
                            serviceConfigs = serviceConfigs,
                            biometricTxConfirmEnabled = prefs.biometricTxConfirmEnabled,
                            verifiedRecipient = verifiedRecipient,
                            busy = busy,
                            idempotencyKey = idempotencyKey,
                            onLookupRecipient = viewModel::lookupRecipient,
                            onClearRecipient = viewModel::clearRecipient,
                            onExecuteP2P = { rec, cents, pin, type, note, bioVerified ->
                                viewModel.executeP2PTransfer(profile, wallet, rec, cents, pin, type, note, bioVerified)
                            },
                            onExecuteExternal = { code, name, target, cents, kind, pin, bioVerified ->
                                viewModel.executeExternalOperation(profile, wallet, code, name, target, cents, kind, pin, bioVerified)
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(Routes.AGENT_PORTAL) {
                        AgentPortalScreen(
                            agent = agent,
                            busy = busy,
                            onApplyAgent = viewModel::applyForAgent,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(Routes.MERCHANT_PORTAL) {
                        MerchantPortalScreen(
                            merchant = merchant,
                            payments = merchantPayments,
                            busy = busy,
                            onCreateMerchant = viewModel::createMerchantAccount,
                            onCreatePaymentRequest = viewModel::createMerchantPayment,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(Routes.ADMIN_DASHBOARD) {
                        AdminDashboardScreen(
                            isAdmin = isAdmin,
                            users = adminUsers,
                            transactions = adminTxs,
                            agents = adminAgents,
                            merchants = adminMerchants,
                            tickets = adminTickets,
                            serviceConfigs = serviceConfigs,
                            digitalProducts = digitalProducts,
                            onApproveAgent = viewModel::adminApproveAgent,
                            onToggleUserStatus = viewModel::adminToggleUserStatus,
                            onReplyTicket = viewModel::adminReplyTicket,
                            onSeedCatalog = viewModel::adminSeedCatalog,
                            onUpdateServiceConfig = viewModel::adminUpdateServiceConfig,
                            onApplyFxRate = viewModel::adminApplyFxRate,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(Routes.NOTIFICATIONS) {
                        NotificationsScreen(
                            notifications = notifications,
                            onMarkRead = viewModel::markNotificationRead,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(Routes.SUPPORT) {
                        SupportScreen(
                            tickets = tickets,
                            busy = busy,
                            onSubmitTicket = viewModel::submitSupportTicket,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(Routes.ABOUT) {
                        AboutScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }

    val receiptToShow = latestReceipt ?: inspectedTx
    if (receiptToShow != null) {
        ElectronicReceiptDialog(
            tx = receiptToShow,
            onDismiss = {
                if (latestReceipt != null) viewModel.clearReceipt()
                inspectedTx = null
            }
        )
    }
}
