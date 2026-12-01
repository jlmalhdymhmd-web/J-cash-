package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.security.SecurityUtils
import com.example.data.adapters.SudanPartnerCatalog
import com.example.data.adapters.TelecomBundleOption
import com.example.data.model.*
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repository.JCASHRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class JCASHViewModel(
    private val repository: JCASHRepository,
    private val prefsRepository: AppPreferencesRepository,
    private val currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.toUiState(defaultMessage: String): StateFlow<UiState<T>> {
        return this
            .map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, defaultMessage, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: defaultMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )
    }

    val preferences: StateFlow<AppPreferences> = prefsRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AppPreferences()
        )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiState("Failed to load user profile")

    val walletState: StateFlow<UiState<Wallet?>> =
        repository.observeWallet(currentUserId).toUiState("Failed to load wallet")

    val transactionsState: StateFlow<UiState<List<WalletTransaction>>> =
        repository.observeTransactions(currentUserId).toUiState("Failed to load transactions")

    val ledgerState: StateFlow<UiState<List<LedgerEntry>>> =
        repository.observeLedgerEntries(currentUserId).toUiState("Failed to load ledger")

    val notificationsState: StateFlow<UiState<List<NotificationItem>>> =
        repository.observeNotifications(currentUserId).toUiState("Failed to load notifications")

    val telecomOrdersState: StateFlow<UiState<List<TelecomOrder>>> =
        repository.observeTelecomOrders(currentUserId).toUiState("Failed to load telecom orders")

    val agentState: StateFlow<UiState<AgentAccount?>> =
        repository.observeAgentAccount(currentUserId).toUiState("Failed to load agent profile")

    val merchantState: StateFlow<UiState<MerchantAccount?>> =
        repository.observeMerchantAccount(currentUserId).toUiState("Failed to load merchant profile")

    val merchantPaymentsState: StateFlow<UiState<List<MerchantPayment>>> =
        repository.observeMerchantPayments(currentUserId).toUiState("Failed to load merchant payments")

    val supportTicketsState: StateFlow<UiState<List<SupportTicket>>> =
        repository.observeSupportTickets(currentUserId).toUiState("Failed to load support tickets")

    val kycState: StateFlow<UiState<KycRecord?>> =
        repository.observeKycRecord(currentUserId).toUiState("Failed to load KYC status")

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
        repository.observeAuditLogs(currentUserId).toUiState("Failed to load audit logs")

    val serviceConfigs: StateFlow<List<ServiceConfig>> =
        repository.observeServiceConfigs(currentUserId)
            .catch { emit(SudanPartnerCatalog.defaultServiceConfigs) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SudanPartnerCatalog.defaultServiceConfigs)

    val digitalProducts: StateFlow<List<DigitalProduct>> =
        repository.observeDigitalProducts(currentUserId)
            .catch { emit(SudanPartnerCatalog.defaultDigitalProducts) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SudanPartnerCatalog.defaultDigitalProducts)

    val minVersionRequired: StateFlow<String> = serviceConfigs
        .map { configs -> configs.firstOrNull { it.serviceCode == "APP_GLOBAL" }?.minVersionRequired ?: "1.0.0" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), "1.0.0")

    val isAdmin: StateFlow<Boolean> =
        repository.observeIsAdmin(currentUserId)
            .catch { emit(false) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = false
            )

    val adminUsers: StateFlow<List<UserProfile>> = isAdmin
        .flatMapLatest { admin -> if (admin) repository.observeAdminUsers(currentUserId) else flowOf(emptyList()) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminTransactions: StateFlow<List<WalletTransaction>> = isAdmin
        .flatMapLatest { admin -> if (admin) repository.observeAdminTransactions(currentUserId) else flowOf(emptyList()) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminAgents: StateFlow<List<AgentAccount>> = isAdmin
        .flatMapLatest { admin -> if (admin) repository.observeAdminAgents(currentUserId) else flowOf(emptyList()) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminMerchants: StateFlow<List<MerchantAccount>> = isAdmin
        .flatMapLatest { admin -> if (admin) repository.observeAdminMerchants(currentUserId) else flowOf(emptyList()) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminTickets: StateFlow<List<SupportTicket>> = isAdmin
        .flatMapLatest { admin -> if (admin) repository.observeAdminTickets(currentUserId) else flowOf(emptyList()) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // Transient UI states
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _verifiedRecipient = MutableStateFlow<WalletDirectoryEntry?>(null)
    val verifiedRecipient: StateFlow<WalletDirectoryEntry?> = _verifiedRecipient.asStateFlow()

    private val _latestReceipt = MutableStateFlow<WalletTransaction?>(null)
    val latestReceipt: StateFlow<WalletTransaction?> = _latestReceipt.asStateFlow()

    private val _currentIdempotencyKey = MutableStateFlow(SecurityUtils.generateIdempotencyKey())
    val currentIdempotencyKey: StateFlow<String> = _currentIdempotencyKey.asStateFlow()

    private val _sessionLocked = MutableStateFlow(prefsRepository.isBiometricLoginEnabledSync())
    val sessionLocked: StateFlow<Boolean> = _sessionLocked.asStateFlow()

    fun unlockSession() {
        _sessionLocked.value = false
    }

    fun unlockSessionWithPin(profile: UserProfile, pin: String): Boolean {
        val valid = verifyWalletPin(profile, pin)
        if (valid) {
            _sessionLocked.value = false
        }
        return valid
    }

    fun verifyWalletPin(profile: UserProfile, pin: String): Boolean {
        return profile.pinHash.isNullOrBlank() || SecurityUtils.verifyPin(pin, currentUserId, profile.pinHash)
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }

    fun clearReceipt() {
        _latestReceipt.value = null
        _currentIdempotencyKey.value = SecurityUtils.generateIdempotencyKey()
    }

    fun clearRecipient() {
        _verifiedRecipient.value = null
    }

    fun toggleLanguage() {
        val next = if (preferences.value.language == "ar") "en" else "ar"
        viewModelScope.launch {
            prefsRepository.setLanguage(next)
            repository.updateLanguageInProfile(next)
        }
    }

    fun toggleDarkMode() {
        val next = !preferences.value.darkMode
        viewModelScope.launch {
            prefsRepository.setDarkMode(next)
        }
    }

    fun toggleBalanceVisibility() {
        val next = !preferences.value.balanceHidden
        viewModelScope.launch {
            prefsRepository.setBalanceHidden(next)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setBiometricEnabled(enabled)
            _feedbackMessage.value = if (preferences.value.language == "ar") {
                if (enabled) "تم تفعيل الدخول السريع بالبصمة (مشفر محلياً)" else "تم إيقاف الدخول بالبصمة"
            } else {
                if (enabled) "Biometric login enabled (EncryptedPrefs)" else "Biometric login disabled"
            }
        }
    }

    fun setBiometricTxConfirmEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setBiometricTxConfirmEnabled(enabled)
            _feedbackMessage.value = if (preferences.value.language == "ar") {
                if (enabled) "تم تفعيل تأكيد التحويلات والشحن بالبصمة" else "تم إيقاف تأكيد التحويلات بالبصمة"
            } else {
                if (enabled) "Biometric transfer & top-up approval enabled" else "Biometric transaction approval disabled"
            }
        }
    }

    fun updateUserAvatar(avatarBase64: String) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.updateUserAvatar(avatarBase64)
            _busy.value = false
            res.onSuccess {
                _feedbackMessage.value = if (preferences.value.language == "ar") "تم تحديث الصورة الشخصية" else "Profile photo updated"
            }.onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun changeWalletPin(profile: UserProfile, currentPin: String, newPin: String) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.changeWalletPin(profile, currentPin, newPin)
            _busy.value = false
            res.onSuccess {
                _feedbackMessage.value = if (preferences.value.language == "ar") "تم تغيير الرقم السري للمحفظة بنجاح" else "Wallet PIN updated successfully"
            }.onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun purchaseDigitalProduct(
        profile: UserProfile,
        wallet: Wallet,
        product: DigitalProduct,
        targetAccountId: String,
        pin: String,
        biometricVerified: Boolean = false
    ) {
        viewModelScope.launch {
            _busy.value = true
            val key = _currentIdempotencyKey.value
            val svc = serviceConfigs.value.firstOrNull { it.serviceCode == product.serviceCode }
            val res = repository.purchaseDigitalProduct(
                profile = profile,
                wallet = wallet,
                product = product,
                serviceConfig = svc,
                targetAccountId = targetAccountId,
                pin = pin,
                idempotencyKey = key,
                biometricVerified = biometricVerified
            )
            _busy.value = false
            res.onSuccess { tx ->
                _latestReceipt.value = tx
                _currentIdempotencyKey.value = SecurityUtils.generateIdempotencyKey()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Purchase failed"
            }
        }
    }

    fun createWalletAccount(
        fullName: String,
        phone: String,
        pin: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.createUserAndWallet(
                fullName = fullName,
                rawPhone = phone,
                pin = pin,
                language = preferences.value.language
            )
            _busy.value = false
            res.onSuccess {
                _feedbackMessage.value = if (preferences.value.language == "ar") {
                    "تم تفعيل محفظتك بنجاح (${it.walletNumber})"
                } else {
                    "Wallet activated successfully (${it.walletNumber})"
                }
                onComplete()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to create wallet"
            }
        }
    }

    fun lookupRecipient(query: String) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.lookupRecipient(query)
            _busy.value = false
            res.onSuccess { entry ->
                _verifiedRecipient.value = entry
                if (entry == null) {
                    _feedbackMessage.value = if (preferences.value.language == "ar") {
                        "لم يتم العثور على محفظة مطابقة لهذا الرقم"
                    } else {
                        "No active J-CASH wallet matched this identifier"
                    }
                }
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Lookup failed"
            }
        }
    }

    fun executeP2PTransfer(
        profile: UserProfile,
        wallet: Wallet,
        recipient: WalletDirectoryEntry,
        amountCents: Long,
        pin: String,
        txType: String,
        note: String?,
        biometricVerified: Boolean = false
    ) {
        viewModelScope.launch {
            _busy.value = true
            val key = _currentIdempotencyKey.value
            val res = repository.executeAtomicP2PTransfer(
                senderProfile = profile,
                senderWallet = wallet,
                recipient = recipient,
                amountCents = amountCents,
                pin = pin,
                idempotencyKey = key,
                txType = txType,
                note = note,
                biometricVerified = biometricVerified
            )
            _busy.value = false
            res.onSuccess { tx ->
                _latestReceipt.value = tx
                _verifiedRecipient.value = null
                _currentIdempotencyKey.value = SecurityUtils.generateIdempotencyKey()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Transfer failed"
            }
        }
    }

    fun executeExternalOperation(
        profile: UserProfile,
        wallet: Wallet,
        providerCode: String,
        providerName: String,
        externalTarget: String,
        amountCents: Long,
        operationKind: String,
        pin: String,
        biometricVerified: Boolean = false
    ) {
        viewModelScope.launch {
            _busy.value = true
            val key = _currentIdempotencyKey.value
            val svc = serviceConfigs.value.firstOrNull { it.serviceCode == providerCode }
            val res = repository.executeExternalProviderOperation(
                profile = profile,
                wallet = wallet,
                providerCode = providerCode,
                providerName = providerName,
                externalTarget = externalTarget,
                amountCents = amountCents,
                operationKind = operationKind,
                pin = pin,
                idempotencyKey = key,
                serviceConfig = svc,
                biometricVerified = biometricVerified
            )
            _busy.value = false
            res.onSuccess { tx ->
                _latestReceipt.value = tx
                _currentIdempotencyKey.value = SecurityUtils.generateIdempotencyKey()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Operation failed"
            }
        }
    }

    fun executeTelecomRecharge(
        profile: UserProfile,
        wallet: Wallet,
        bundle: TelecomBundleOption,
        targetPhone: String
    ) {
        viewModelScope.launch {
            _busy.value = true
            val key = _currentIdempotencyKey.value
            val svc = serviceConfigs.value.firstOrNull { it.serviceCode == bundle.providerCode }
            val res = repository.executeTelecomRecharge(
                profile = profile,
                wallet = wallet,
                bundle = bundle,
                targetPhone = targetPhone,
                idempotencyKey = key,
                serviceConfig = svc
            )
            _busy.value = false
            res.onSuccess { order ->
                _currentIdempotencyKey.value = SecurityUtils.generateIdempotencyKey()
                _feedbackMessage.value = if (preferences.value.language == "ar") {
                    "تم شحن ${order.bundleName} بنجاح (مرجع: ${order.referenceNumber})"
                } else {
                    "Recharged ${order.bundleName} (Ref: ${order.referenceNumber})"
                }
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Recharge failed"
            }
        }
    }

    fun applyForAgent(businessName: String, city: String) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.applyForAgent(businessName, city)
            _busy.value = false
            res.onSuccess {
                _feedbackMessage.value = if (preferences.value.language == "ar") {
                    "تم إرسال طلب الوكيل للمراجعة الإدارية"
                } else {
                    "Agent application submitted for admin verification"
                }
            }.onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun createMerchantAccount(businessName: String, category: String) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.createMerchantAccount(businessName, category)
            _busy.value = false
            res.onSuccess {
                _feedbackMessage.value = if (preferences.value.language == "ar") {
                    "تم تفعيل حساب التاجر وإصدار رمز QR"
                } else {
                    "Merchant account and QR code activated"
                }
            }.onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun createMerchantPayment(merchant: MerchantAccount, amountCents: Long) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.createMerchantPaymentRequest(merchant, amountCents)
            _busy.value = false
            res.onSuccess { refCode ->
                _feedbackMessage.value = if (preferences.value.language == "ar") {
                    "تم إنشاء طلب دفع برمز مرجعي: $refCode"
                } else {
                    "Payment invoice created: $refCode"
                }
            }.onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun submitKyc(nationalId: String, fullName: String, phone: String, city: String) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.submitKyc(nationalId, fullName, phone, city)
            _busy.value = false
            res.onSuccess {
                _feedbackMessage.value = if (preferences.value.language == "ar") {
                    "تم استلام طلب التحقق من الهوية بنجاح"
                } else {
                    "KYC verification submitted"
                }
            }.onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun submitSupportTicket(category: String, subject: String, message: String, txRef: String?) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.submitSupportTicket(category, subject, message, txRef)
            _busy.value = false
            res.onSuccess { tkt ->
                _feedbackMessage.value = if (preferences.value.language == "ar") {
                    "تم تسجيل الشكوى برقم: $tkt"
                } else {
                    "Support ticket registered: $tkt"
                }
            }.onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notifId)
        }
    }

    fun adminApproveAgent(agentId: String, approve: Boolean, tier: String) {
        viewModelScope.launch {
            repository.adminApproveAgent(agentId, approve, tier)
                .onSuccess {
                    _feedbackMessage.value = if (approve) "Agent approved ($tier)" else "Agent rejected"
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun adminToggleUserStatus(targetUid: String, suspend: Boolean) {
        viewModelScope.launch {
            repository.adminToggleUserStatus(targetUid, suspend)
                .onSuccess {
                    _feedbackMessage.value = if (suspend) "User suspended" else "User reactivated"
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun adminReplyTicket(ticketId: String, reply: String, status: String) {
        viewModelScope.launch {
            repository.adminReplyTicket(ticketId, reply, status)
                .onSuccess { _feedbackMessage.value = "Ticket updated" }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun adminSeedCatalog() {
        viewModelScope.launch {
            _busy.value = true
            repository.adminSeedDefaultCatalog()
                .onSuccess { _feedbackMessage.value = if (preferences.value.language == "ar") "تمت تهيئة الخدمات والباقات في Firestore" else "Default catalog seeded to Firestore" }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
            _busy.value = false
        }
    }

    fun adminUpdateServiceConfig(config: ServiceConfig) {
        viewModelScope.launch {
            repository.adminUpdateServiceConfig(config)
                .onSuccess { _feedbackMessage.value = if (preferences.value.language == "ar") "تم حفظ إعدادات الخدمة" else "Service config saved" }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun adminUpdateDigitalProduct(product: DigitalProduct) {
        viewModelScope.launch {
            repository.adminUpdateDigitalProduct(product)
                .onSuccess { _feedbackMessage.value = if (preferences.value.language == "ar") "تم تحديث المنتج" else "Product updated" }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun adminApplyFxRate(pctChange: Double) {
        viewModelScope.launch {
            _busy.value = true
            repository.adminApplyFxRateUpdate(pctChange, digitalProducts.value)
                .onSuccess { _feedbackMessage.value = if (preferences.value.language == "ar") "تم تحديث الأسعار حسب الصرف" else "Prices updated for FX rate" }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
            _busy.value = false
        }
    }

    private companion object {
        const val TAG = "JCASHViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
