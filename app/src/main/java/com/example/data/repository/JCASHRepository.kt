package com.example.data.repository

import android.content.Context
import android.os.Build
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.core.security.SecurityUtils
import com.example.data.adapters.SudanPartnerCatalog
import com.example.data.adapters.TelecomBundleOption
import com.example.data.model.*
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class JCASHRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing J-CASH.")
    }

    private fun <T> Flow<T>.guardStream(uid: String, op: OperationType, path: String): Flow<T> {
        return this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }
    }

    // --- REALTIME STREAMS ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) { emit(null); return@flow }
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .guardStream(uid, OperationType.GET, "users/$uid")
        )
    }

    fun observeWallet(uid: String): Flow<Wallet?> = flow {
        if (uid.isBlank()) { emit(null); return@flow }
        emitAll(
            db.collection("wallets")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Wallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                .guardStream(uid, OperationType.LIST, "wallets")
        )
    }

    fun observeTransactions(uid: String): Flow<List<WalletTransaction>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        val sentFlow = db.collection("transactions")
            .whereEqualTo("senderUid", uid)
            .snapshots()
            .map { it.toObjects(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardStream(uid, OperationType.LIST, "transactions(sender)")

        val receivedFlow = db.collection("transactions")
            .whereEqualTo("receiverUid", uid)
            .snapshots()
            .map { it.toObjects(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardStream(uid, OperationType.LIST, "transactions(receiver)")

        emitAll(
            combine(sentFlow, receivedFlow) { sent, received ->
                (sent + received)
                    .distinctBy { it.id }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
        )
    }

    fun observeLedgerEntries(uid: String): Flow<List<LedgerEntry>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("ledger_entries")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(uid, OperationType.LIST, "ledger_entries")
        )
    }

    fun observeNotifications(uid: String): Flow<List<NotificationItem>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("notifications")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(uid, OperationType.LIST, "notifications")
        )
    }

    fun observeTelecomOrders(uid: String): Flow<List<TelecomOrder>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("telecom_services")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TelecomOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(uid, OperationType.LIST, "telecom_services")
        )
    }

    fun observeAgentAccount(uid: String): Flow<AgentAccount?> = flow {
        if (uid.isBlank()) { emit(null); return@flow }
        emitAll(
            db.collection("agents")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AgentAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                .guardStream(uid, OperationType.LIST, "agents")
        )
    }

    fun observeMerchantAccount(uid: String): Flow<MerchantAccount?> = flow {
        if (uid.isBlank()) { emit(null); return@flow }
        emitAll(
            db.collection("merchants")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MerchantAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                .guardStream(uid, OperationType.LIST, "merchants")
        )
    }

    fun observeApprovedMerchants(uid: String): Flow<List<MerchantAccount>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("merchants")
                .whereEqualTo("status", "APPROVED")
                .snapshots()
                .map { snap ->
                    snap.toObjects(MerchantAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .guardStream(uid, OperationType.LIST, "merchants(approved)")
        )
    }

    fun observeMerchantPayments(uid: String): Flow<List<MerchantPayment>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("payments")
                .whereEqualTo("merchantUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MerchantPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(uid, OperationType.LIST, "payments")
        )
    }

    fun observeSupportTickets(uid: String): Flow<List<SupportTicket>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("support_tickets")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(uid, OperationType.LIST, "support_tickets")
        )
    }

    fun observeKycRecord(uid: String): Flow<KycRecord?> = flow {
        if (uid.isBlank()) { emit(null); return@flow }
        emitAll(
            db.collection("kyc_records")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(KycRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .firstOrNull()
                }
                .guardStream(uid, OperationType.LIST, "kyc_records")
        )
    }

    fun observeAuditLogs(uid: String): Flow<List<AuditLog>> = flow {
        if (uid.isBlank()) { emit(emptyList()); return@flow }
        emitAll(
            db.collection("audit_logs")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(uid, OperationType.LIST, "audit_logs")
        )
    }

    fun observeServiceConfigs(uid: String): Flow<List<ServiceConfig>> = flow {
        if (uid.isBlank()) { emit(SudanPartnerCatalog.defaultServiceConfigs); return@flow }
        emitAll(
            db.collection("service_configs")
                .snapshots()
                .map { snap ->
                    val remote = snap.toObjects(ServiceConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (remote.isEmpty()) SudanPartnerCatalog.defaultServiceConfigs
                    else {
                        val map = SudanPartnerCatalog.defaultServiceConfigs.associateBy { it.serviceCode }.toMutableMap()
                        remote.forEach { map[it.serviceCode] = it }
                        map.values.toList()
                    }
                }
                .guardStream(uid, OperationType.LIST, "service_configs")
        )
    }

    fun observeDigitalProducts(uid: String): Flow<List<DigitalProduct>> = flow {
        if (uid.isBlank()) { emit(SudanPartnerCatalog.defaultDigitalProducts); return@flow }
        emitAll(
            db.collection("digital_products")
                .snapshots()
                .map { snap ->
                    val remote = snap.toObjects(DigitalProduct::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (remote.isEmpty()) SudanPartnerCatalog.defaultDigitalProducts else remote
                }
                .guardStream(uid, OperationType.LIST, "digital_products")
        )
    }

    fun observeIsAdmin(uid: String): Flow<Boolean> = flow {
        if (uid.isBlank()) { emit(false); return@flow }
        val email = auth.currentUser?.email
        val isVerified = auth.currentUser?.isEmailVerified == true
        if (isVerified && email == "mr7853026@gmail.com") {
            emit(true)
            return@flow
        }
        emitAll(
            db.collection("admins").document(uid)
                .snapshots()
                .map { it.exists() && (it.getBoolean("active") != false) }
                .catch { emit(false) }
        )
    }

    // Admin-only full streams (only collected when isAdmin == true)
    fun observeAdminTransactions(uid: String): Flow<List<WalletTransaction>> = flow {
        emitAll(
            db.collection("transactions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(uid, OperationType.LIST, "transactions(admin)")
        )
    }

    fun observeAdminUsers(uid: String): Flow<List<UserProfile>> = flow {
        emitAll(
            db.collection("users")
                .snapshots()
                .map { it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardStream(uid, OperationType.LIST, "users(admin)")
        )
    }

    fun observeAdminAgents(uid: String): Flow<List<AgentAccount>> = flow {
        emitAll(
            db.collection("agents")
                .snapshots()
                .map { it.toObjects(AgentAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardStream(uid, OperationType.LIST, "agents(admin)")
        )
    }

    fun observeAdminMerchants(uid: String): Flow<List<MerchantAccount>> = flow {
        emitAll(
            db.collection("merchants")
                .snapshots()
                .map { it.toObjects(MerchantAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardStream(uid, OperationType.LIST, "merchants(admin)")
        )
    }

    fun observeAdminTickets(uid: String): Flow<List<SupportTicket>> = flow {
        emitAll(
            db.collection("support_tickets")
                .snapshots()
                .map { it.toObjects(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guardStream(uid, OperationType.LIST, "support_tickets(admin)")
        )
    }

    // --- ATOMIC MUTATIONS ---

    suspend fun createUserAndWallet(
        fullName: String,
        rawPhone: String,
        pin: String,
        language: String
    ): Result<Wallet> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val normalizedPhone = SecurityUtils.normalizeSudanesePhone(rawPhone)
        if (fullName.trim().length < 2) {
            return Result.failure(IllegalArgumentException("Full name must be at least 2 characters"))
        }
        if (!SecurityUtils.isValidSudanesePhone(normalizedPhone)) {
            return Result.failure(IllegalArgumentException("Invalid Sudanese phone number (+249...)"))
        }
        if (pin.length != 4 || !pin.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("PIN must be 4 digits"))
        }

        val walletId = SecurityUtils.generateWalletId(uid)
        val walletNumber = SecurityUtils.generateWalletNumber()
        val pinHash = SecurityUtils.hashPin(pin, uid)
        val initialSandboxCents = 2500000L // 25,000.00 SDG Sandbox Virtual Balance
        val grantTxId = "tx_init_${uid.take(12)}_${System.currentTimeMillis()}"
        val grantRef = SecurityUtils.generateReferenceNumber("SBX")

        return try {
            requireUserId()
            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            val walletRef = db.collection("wallets").document(walletId)
            val phoneDirRef = db.collection("wallet_directory").document(SecurityUtils.phoneLookupDocId(normalizedPhone))
            val walletDirRef = db.collection("wallet_directory").document(SecurityUtils.walletLookupDocId(walletNumber))
            val txRef = db.collection("transactions").document(grantTxId)
            val debitLedgerRef = db.collection("ledger_entries").document("${grantTxId}_debit")
            val creditLedgerRef = db.collection("ledger_entries").document("${grantTxId}_credit")
            val notifRef = db.collection("notifications").document("notif_welcome_$uid")
            val auditRef = db.collection("audit_logs").document("audit_init_${System.currentTimeMillis()}")

            val userMap = mutableMapOf<String, Any>(
                "userId" to uid,
                "fullName" to fullName.trim(),
                "phone" to normalizedPhone,
                "role" to "CUSTOMER",
                "kycStatus" to "UNVERIFIED",
                "accountStatus" to "ACTIVE",
                "walletId" to walletId,
                "walletNumber" to walletNumber,
                "pinHash" to pinHash,
                "phoneVerified" to true,
                "sandboxMode" to true,
                "language" to language,
                "lastDevice" to "${Build.MANUFACTURER} ${Build.MODEL}",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(userRef, userMap)

            val walletMap = mapOf(
                "walletNumber" to walletNumber,
                "userId" to uid,
                "ownerName" to fullName.trim(),
                "availableBalanceCents" to initialSandboxCents,
                "pendingBalanceCents" to 0L,
                "currency" to "SDG",
                "status" to "ACTIVE",
                "lastTxId" to grantTxId,
                "sandboxMode" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(walletRef, walletMap)

            val dirMap = mapOf(
                "walletId" to walletId,
                "walletNumber" to walletNumber,
                "phone" to normalizedPhone,
                "ownerUid" to uid,
                "displayName" to fullName.trim(),
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )
            batch.set(phoneDirRef, dirMap)
            batch.set(walletDirRef, dirMap)

            batch.set(
                txRef,
                mapOf(
                    "referenceNumber" to grantRef,
                    "idempotencyKey" to "init_$uid",
                    "senderUid" to "SANDBOX_TREASURY",
                    "senderWalletId" to "SANDBOX_FLOAT",
                    "senderName" to "J-CASH Sandbox Treasury",
                    "receiverUid" to uid,
                    "receiverWalletId" to walletId,
                    "receiverName" to fullName.trim(),
                    "txType" to "DEPOSIT",
                    "source" to "SANDBOX_GRANT",
                    "amountCents" to initialSandboxCents,
                    "feeCents" to 0L,
                    "totalDebitCents" to initialSandboxCents,
                    "status" to "SUCCESS",
                    "note" to "Initial virtual Sandbox wallet balance",
                    "sandboxMode" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                debitLedgerRef,
                mapOf(
                    "txId" to grantTxId,
                    "referenceNumber" to grantRef,
                    "walletId" to "SANDBOX_FLOAT",
                    "userId" to uid,
                    "entryType" to "DEBIT",
                    "accountCategory" to "SANDBOX_FLOAT",
                    "amountCents" to initialSandboxCents,
                    "currency" to "SDG",
                    "description" to "Sandbox Treasury Virtual Grant Allocation",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                creditLedgerRef,
                mapOf(
                    "txId" to grantTxId,
                    "referenceNumber" to grantRef,
                    "walletId" to walletId,
                    "userId" to uid,
                    "entryType" to "CREDIT",
                    "accountCategory" to "USER_WALLET",
                    "amountCents" to initialSandboxCents,
                    "currency" to "SDG",
                    "description" to "Wallet Opening Virtual Balance ($walletNumber)",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                notifRef,
                mapOf(
                    "userId" to uid,
                    "title" to "مرحباً بك في J-CASH",
                    "body" to "تم إنشاء محفظتك رقم $walletNumber برصيد تجريبي 25,000.00 ج.س",
                    "category" to "ACCOUNT",
                    "referenceId" to grantTxId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "actorUid" to uid,
                    "action" to "WALLET_ACTIVATED",
                    "resourceType" to "wallet",
                    "resourceId" to walletId,
                    "details" to "Activated wallet $walletNumber with verified phone $normalizedPhone",
                    "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(
                Wallet(
                    id = walletId,
                    walletNumber = walletNumber,
                    userId = uid,
                    ownerName = fullName.trim(),
                    availableBalanceCents = initialSandboxCents,
                    pendingBalanceCents = 0L,
                    currency = "SDG",
                    status = "ACTIVE",
                    lastTxId = grantTxId,
                    sandboxMode = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun lookupRecipient(query: String): Result<WalletDirectoryEntry?> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return Result.success(null)
        return try {
            requireUserId()
            val byWalletNum = db.collection("wallet_directory")
                .document(SecurityUtils.walletLookupDocId(trimmed))
                .get()
                .await()
            if (byWalletNum.exists()) {
                val entry = byWalletNum.toObject(WalletDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (entry?.active == true) return Result.success(entry)
            }

            val normalizedPhone = SecurityUtils.normalizeSudanesePhone(trimmed)
            if (SecurityUtils.isValidSudanesePhone(normalizedPhone)) {
                val byPhone = db.collection("wallet_directory")
                    .document(SecurityUtils.phoneLookupDocId(normalizedPhone))
                    .get()
                    .await()
                if (byPhone.exists()) {
                    val entry = byPhone.toObject(WalletDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (entry?.active == true) return Result.success(entry)
                }
            }
            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "wallet_directory")
            Result.failure(e)
        }
    }

    suspend fun executeAtomicP2PTransfer(
        senderProfile: UserProfile,
        senderWallet: Wallet,
        recipient: WalletDirectoryEntry,
        amountCents: Long,
        pin: String,
        idempotencyKey: String,
        txType: String,
        note: String?,
        biometricVerified: Boolean = false
    ): Result<WalletTransaction> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (recipient.ownerUid == uid) {
            return Result.failure(IllegalArgumentException("Cannot transfer to your own wallet"))
        }
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("Amount must be greater than zero"))
        }
        if (!biometricVerified) {
            val expectedPinHash = senderProfile.pinHash
            if (!expectedPinHash.isNullOrBlank() && !SecurityUtils.verifyPin(pin, uid, expectedPinHash)) {
                return Result.failure(IllegalArgumentException("Incorrect Wallet PIN"))
            }
        }

        val feeCents = SecurityUtils.calculateFeeCents(amountCents, 100L, 500L) // 1% min 5.00 SDG
        val totalDebitCents = amountCents + feeCents
        val txId = idempotencyKey
        val refNum = SecurityUtils.generateReferenceNumber("JC")

        return try {
            requireUserId()
            val txRef = db.collection("transactions").document(txId)
            val senderWalletRef = db.collection("wallets").document(senderWallet.id)
            val receiverWalletRef = db.collection("wallets").document(recipient.walletId)

            val createdTx = db.runTransaction { transaction ->
                val existingTx = transaction.get(txRef)
                if (existingTx.exists()) {
                    return@runTransaction existingTx.toObject(
                        WalletTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: throw IllegalStateException("Duplicate idempotency key")
                }

                val freshSenderSnap = transaction.get(senderWalletRef)
                val freshBalance = freshSenderSnap.getLong("availableBalanceCents") ?: 0L
                val walletStatus = freshSenderSnap.getString("status") ?: "ACTIVE"
                if (walletStatus != "ACTIVE") {
                    throw IllegalStateException("Wallet is $walletStatus")
                }
                if (freshBalance < totalDebitCents) {
                    throw IllegalStateException("Insufficient balance")
                }

                transaction.update(
                    senderWalletRef,
                    mapOf(
                        "availableBalanceCents" to (freshBalance - totalDebitCents),
                        "lastTxId" to txId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.update(
                    receiverWalletRef,
                    mapOf(
                        "availableBalanceCents" to FieldValue.increment(amountCents),
                        "lastTxId" to txId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val cleanNote = note?.trim()?.takeIf { it.isNotBlank() }
                val txPayload = mutableMapOf<String, Any>(
                    "referenceNumber" to refNum,
                    "idempotencyKey" to idempotencyKey,
                    "senderUid" to uid,
                    "senderWalletId" to senderWallet.id,
                    "senderName" to senderProfile.fullName,
                    "receiverUid" to recipient.ownerUid,
                    "receiverWalletId" to recipient.walletId,
                    "receiverName" to recipient.displayName,
                    "txType" to txType,
                    "source" to "JCASH_WALLET",
                    "amountCents" to amountCents,
                    "feeCents" to feeCents,
                    "totalDebitCents" to totalDebitCents,
                    "status" to "SUCCESS",
                    "sandboxMode" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanNote != null) txPayload["note"] = cleanNote
                transaction.set(txRef, txPayload)

                // Double-entry ledger: DEBIT total == CREDIT receiver + CREDIT fee
                transaction.set(
                    db.collection("ledger_entries").document("${txId}_debit"),
                    mapOf(
                        "txId" to txId,
                        "referenceNumber" to refNum,
                        "walletId" to senderWallet.id,
                        "userId" to uid,
                        "entryType" to "DEBIT",
                        "accountCategory" to "USER_WALLET",
                        "amountCents" to totalDebitCents,
                        "currency" to "SDG",
                        "description" to "Transfer to ${recipient.displayName}",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(
                    db.collection("ledger_entries").document("${txId}_credit"),
                    mapOf(
                        "txId" to txId,
                        "referenceNumber" to refNum,
                        "walletId" to recipient.walletId,
                        "userId" to recipient.ownerUid,
                        "entryType" to "CREDIT",
                        "accountCategory" to "USER_WALLET",
                        "amountCents" to amountCents,
                        "currency" to "SDG",
                        "description" to "Transfer from ${senderProfile.fullName}",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(
                    db.collection("ledger_entries").document("${txId}_fee"),
                    mapOf(
                        "txId" to txId,
                        "referenceNumber" to refNum,
                        "walletId" to "SYSTEM_TREASURY",
                        "userId" to uid,
                        "entryType" to "CREDIT",
                        "accountCategory" to "FEE_REVENUE",
                        "amountCents" to feeCents,
                        "currency" to "SDG",
                        "description" to "J-CASH Transfer Fee ($refNum)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    db.collection("notifications").document("notif_s_$txId"),
                    mapOf(
                        "userId" to uid,
                        "title" to "تم إرسال أموال",
                        "body" to "تم تحويل ${SecurityUtils.formatSdg(amountCents)} إلى ${recipient.displayName} (مرجع: $refNum)",
                        "category" to "TRANSFER",
                        "referenceId" to txId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(
                    db.collection("notifications").document("notif_r_$txId"),
                    mapOf(
                        "userId" to recipient.ownerUid,
                        "title" to "تم استلام أموال",
                        "body" to "استلمت ${SecurityUtils.formatSdg(amountCents)} من ${senderProfile.fullName} (مرجع: $refNum)",
                        "category" to "TRANSFER",
                        "referenceId" to txId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                transaction.set(
                    db.collection("audit_logs").document("audit_$txId"),
                    mapOf(
                        "userId" to uid,
                        "actorUid" to uid,
                        "action" to "P2P_TRANSFER_EXECUTED",
                        "resourceType" to "transaction",
                        "resourceId" to txId,
                        "details" to "Sent $amountCents cents (fee $feeCents) to ${recipient.walletNumber}",
                        "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                WalletTransaction(
                    id = txId,
                    referenceNumber = refNum,
                    idempotencyKey = idempotencyKey,
                    senderUid = uid,
                    senderWalletId = senderWallet.id,
                    senderName = senderProfile.fullName,
                    receiverUid = recipient.ownerUid,
                    receiverWalletId = recipient.walletId,
                    receiverName = recipient.displayName,
                    txType = txType,
                    source = "JCASH_WALLET",
                    amountCents = amountCents,
                    feeCents = feeCents,
                    totalDebitCents = totalDebitCents,
                    status = "SUCCESS",
                    note = cleanNote,
                    sandboxMode = true,
                    createdAt = Timestamp.now(),
                    updatedAt = Timestamp.now()
                )
            }.await()

            Result.success(createdTx)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "transactions/$txId")
            Result.failure(e)
        }
    }

    suspend fun executeExternalProviderOperation(
        profile: UserProfile,
        wallet: Wallet,
        providerCode: String,
        providerName: String,
        externalTarget: String,
        amountCents: Long,
        operationKind: String, // "DEPOSIT", "WITHDRAWAL", "BANK_TRANSFER", "BILL_PAYMENT"
        pin: String,
        idempotencyKey: String,
        serviceConfig: ServiceConfig? = null,
        biometricVerified: Boolean = false
    ): Result<WalletTransaction> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (serviceConfig != null && !serviceConfig.enabled) {
            return Result.failure(IllegalStateException("This service is currently disabled by Admin"))
        }
        if (amountCents <= 0L) return Result.failure(IllegalArgumentException("Invalid amount"))
        if (!biometricVerified && operationKind != "DEPOSIT" && !profile.pinHash.isNullOrBlank() && !SecurityUtils.verifyPin(pin, uid, profile.pinHash)) {
            return Result.failure(IllegalArgumentException("Incorrect Wallet PIN"))
        }

        val refNum = SecurityUtils.generateReferenceNumber("EXT")
        val adapterResult = SudanPartnerCatalog.bankAdapter(providerCode)
            .executeRailOperation(externalTarget, amountCents, operationKind, refNum)
        if (!adapterResult.accepted) {
            return Result.failure(IllegalStateException(adapterResult.messageEn))
        }

        val feeCents = if (operationKind == "DEPOSIT") {
            0L
        } else if (serviceConfig != null) {
            val (fee, _, _) = SecurityUtils.computeServiceTotals(amountCents, serviceConfig.feePercentage, 0.0)
            fee
        } else {
            SecurityUtils.calculateFeeCents(amountCents, 75L, 500L)
        }
        val totalDebitCents = amountCents + feeCents
        val txId = idempotencyKey

        return try {
            requireUserId()
            val walletRef = db.collection("wallets").document(wallet.id)
            val txRef = db.collection("transactions").document(txId)

            val tx = db.runTransaction { transaction ->
                val existingTx = transaction.get(txRef)
                if (existingTx.exists()) {
                    return@runTransaction existingTx.toObject(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)!!
                }

                val snap = transaction.get(walletRef)
                val currentBal = snap.getLong("availableBalanceCents") ?: 0L
                val status = snap.getString("status") ?: "ACTIVE"
                if (status != "ACTIVE") throw IllegalStateException("Wallet is $status")

                val newBalance = if (operationKind == "DEPOSIT") {
                    currentBal + amountCents
                } else {
                    if (currentBal < totalDebitCents) throw IllegalStateException("Insufficient balance")
                    currentBal - totalDebitCents
                }

                transaction.update(
                    walletRef,
                    mapOf(
                        "availableBalanceCents" to newBalance,
                        "lastTxId" to txId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val senderUid = if (operationKind == "DEPOSIT") "EXTERNAL_$providerCode" else uid
                val receiverUid = if (operationKind == "DEPOSIT") uid else "EXTERNAL_$providerCode"
                val senderName = if (operationKind == "DEPOSIT") providerName else profile.fullName
                val receiverName = if (operationKind == "DEPOSIT") profile.fullName else "$providerName ($externalTarget)"

                transaction.set(
                    txRef,
                    mapOf(
                        "referenceNumber" to refNum,
                        "idempotencyKey" to idempotencyKey,
                        "senderUid" to senderUid,
                        "senderWalletId" to if (operationKind == "DEPOSIT") providerCode else wallet.id,
                        "senderName" to senderName,
                        "receiverUid" to receiverUid,
                        "receiverWalletId" to if (operationKind == "DEPOSIT") wallet.id else providerCode,
                        "receiverName" to receiverName,
                        "txType" to operationKind,
                        "source" to "${providerCode}_SANDBOX_ADAPTER",
                        "amountCents" to amountCents,
                        "feeCents" to feeCents,
                        "totalDebitCents" to totalDebitCents,
                        "status" to "SUCCESS",
                        "note" to "Sandbox Adapter: ${adapterResult.providerRef}",
                        "sandboxMode" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (operationKind == "DEPOSIT") {
                    transaction.set(
                        db.collection("deposits").document("dep_$txId"),
                        mapOf(
                            "userId" to uid,
                            "walletId" to wallet.id,
                            "sourceProvider" to providerCode,
                            "amountCents" to amountCents,
                            "feeCents" to 0L,
                            "referenceNumber" to refNum,
                            "status" to "SUCCESS",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    transaction.set(
                        db.collection("ledger_entries").document("${txId}_credit"),
                        mapOf(
                            "txId" to txId,
                            "referenceNumber" to refNum,
                            "walletId" to wallet.id,
                            "userId" to uid,
                            "entryType" to "CREDIT",
                            "accountCategory" to "USER_WALLET",
                            "amountCents" to amountCents,
                            "currency" to "SDG",
                            "description" to "Deposit via $providerName",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    if (operationKind == "WITHDRAWAL") {
                        transaction.set(
                            db.collection("withdrawals").document("wdr_$txId"),
                            mapOf(
                                "userId" to uid,
                                "walletId" to wallet.id,
                                "destinationProvider" to providerCode,
                                "amountCents" to amountCents,
                                "feeCents" to feeCents,
                                "referenceNumber" to refNum,
                                "status" to "SUCCESS",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    transaction.set(
                        db.collection("ledger_entries").document("${txId}_debit"),
                        mapOf(
                            "txId" to txId,
                            "referenceNumber" to refNum,
                            "walletId" to wallet.id,
                            "userId" to uid,
                            "entryType" to "DEBIT",
                            "accountCategory" to "USER_WALLET",
                            "amountCents" to totalDebitCents,
                            "currency" to "SDG",
                            "description" to "$operationKind via $providerName",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (feeCents > 0L) {
                        transaction.set(
                            db.collection("ledger_entries").document("${txId}_fee"),
                            mapOf(
                                "txId" to txId,
                                "referenceNumber" to refNum,
                                "walletId" to "SYSTEM_TREASURY",
                                "userId" to uid,
                                "entryType" to "CREDIT",
                                "accountCategory" to "FEE_REVENUE",
                                "amountCents" to feeCents,
                                "currency" to "SDG",
                                "description" to "Provider Fee ($refNum)",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                transaction.set(
                    db.collection("notifications").document("notif_$txId"),
                    mapOf(
                        "userId" to uid,
                        "title" to if (operationKind == "DEPOSIT") "نجاح الإيداع" else "تنفيذ عملية $operationKind",
                        "body" to "${SecurityUtils.formatSdg(amountCents)} عبر $providerName (مرجع: $refNum)",
                        "category" to if (operationKind == "DEPOSIT") "DEPOSIT" else "WITHDRAWAL",
                        "referenceId" to txId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                WalletTransaction(
                    id = txId,
                    referenceNumber = refNum,
                    idempotencyKey = idempotencyKey,
                    senderUid = senderUid,
                    senderWalletId = if (operationKind == "DEPOSIT") providerCode else wallet.id,
                    senderName = senderName,
                    receiverUid = receiverUid,
                    receiverWalletId = if (operationKind == "DEPOSIT") wallet.id else providerCode,
                    receiverName = receiverName,
                    txType = operationKind,
                    source = "${providerCode}_SANDBOX_ADAPTER",
                    amountCents = amountCents,
                    feeCents = feeCents,
                    totalDebitCents = totalDebitCents,
                    status = "SUCCESS",
                    note = "Sandbox Adapter: ${adapterResult.providerRef}",
                    sandboxMode = true,
                    createdAt = Timestamp.now(),
                    updatedAt = Timestamp.now()
                )
            }.await()
            Result.success(tx)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "transactions/$txId")
            Result.failure(e)
        }
    }

    suspend fun executeTelecomRecharge(
        profile: UserProfile,
        wallet: Wallet,
        bundle: TelecomBundleOption,
        targetPhone: String,
        idempotencyKey: String,
        serviceConfig: ServiceConfig? = null
    ): Result<TelecomOrder> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (serviceConfig != null && !serviceConfig.enabled) {
            return Result.failure(IllegalStateException("This telecom provider is currently disabled by Admin"))
        }
        val normalizedPhone = SecurityUtils.normalizeSudanesePhone(targetPhone)
        if (!SecurityUtils.isValidSudanesePhone(normalizedPhone)) {
            return Result.failure(IllegalArgumentException("Invalid Sudanese phone number (+249...)"))
        }

        val refNum = SecurityUtils.generateReferenceNumber("TEL")
        val adapterRes = SudanPartnerCatalog.telecomAdapter(bundle.providerCode)
            .executeTopUp(normalizedPhone, bundle, refNum)
        if (!adapterRes.accepted) {
            return Result.failure(IllegalStateException(adapterRes.messageEn))
        }

        val txId = idempotencyKey
        return try {
            requireUserId()
            val walletRef = db.collection("wallets").document(wallet.id)
            val txRef = db.collection("transactions").document(txId)
            val orderRef = db.collection("telecom_services").document("tel_$txId")

            val order = db.runTransaction { transaction ->
                val snap = transaction.get(walletRef)
                val currentBal = snap.getLong("availableBalanceCents") ?: 0L
                if (currentBal < bundle.amountCents) throw IllegalStateException("Insufficient balance")

                transaction.update(
                    walletRef,
                    mapOf(
                        "availableBalanceCents" to (currentBal - bundle.amountCents),
                        "lastTxId" to txId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    orderRef,
                    mapOf(
                        "userId" to uid,
                        "provider" to bundle.providerCode,
                        "serviceType" to bundle.serviceType,
                        "phoneNumber" to normalizedPhone,
                        "bundleName" to bundle.nameAr,
                        "amountCents" to bundle.amountCents,
                        "feeCents" to 0L,
                        "referenceNumber" to refNum,
                        "adapterMode" to adapterRes.adapterMode,
                        "status" to "SUCCESS",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    txRef,
                    mapOf(
                        "referenceNumber" to refNum,
                        "idempotencyKey" to idempotencyKey,
                        "senderUid" to uid,
                        "senderWalletId" to wallet.id,
                        "senderName" to profile.fullName,
                        "receiverUid" to "TELECOM_${bundle.providerCode}",
                        "receiverWalletId" to bundle.providerCode,
                        "receiverName" to "${bundle.providerCode} ($normalizedPhone)",
                        "txType" to "TELECOM_RECHARGE",
                        "source" to "${bundle.providerCode}_SANDBOX",
                        "amountCents" to bundle.amountCents,
                        "feeCents" to 0L,
                        "totalDebitCents" to bundle.amountCents,
                        "status" to "SUCCESS",
                        "note" to "${bundle.nameAr} - $normalizedPhone",
                        "sandboxMode" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    db.collection("ledger_entries").document("${txId}_debit"),
                    mapOf(
                        "txId" to txId,
                        "referenceNumber" to refNum,
                        "walletId" to wallet.id,
                        "userId" to uid,
                        "entryType" to "DEBIT",
                        "accountCategory" to "USER_WALLET",
                        "amountCents" to bundle.amountCents,
                        "currency" to "SDG",
                        "description" to "Telecom Recharge ${bundle.providerCode}: $normalizedPhone",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    db.collection("notifications").document("notif_tel_$txId"),
                    mapOf(
                        "userId" to uid,
                        "title" to "تم شحن ${bundle.providerCode}",
                        "body" to "${bundle.nameAr} للرقم $normalizedPhone (مرجع: $refNum)",
                        "category" to "TELECOM",
                        "referenceId" to txId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                TelecomOrder(
                    id = "tel_$txId",
                    userId = uid,
                    provider = bundle.providerCode,
                    serviceType = bundle.serviceType,
                    phoneNumber = normalizedPhone,
                    bundleName = bundle.nameAr,
                    amountCents = bundle.amountCents,
                    feeCents = 0L,
                    referenceNumber = refNum,
                    adapterMode = adapterRes.adapterMode,
                    status = "SUCCESS",
                    createdAt = Timestamp.now()
                )
            }.await()
            Result.success(order)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "telecom_services/tel_$txId")
            Result.failure(e)
        }
    }

    suspend fun applyForAgent(businessName: String, city: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            requireUserId()
            val code = "AG-SD-${(1000..9999).random()}"
            db.collection("agents").document("agent_$uid").set(
                mapOf(
                    "userId" to uid,
                    "agentCode" to code,
                    "businessName" to businessName.trim(),
                    "city" to city.trim(),
                    "tier" to "STANDARD",
                    "kycVerified" to false,
                    "commissionRateBps" to 50L,
                    "floatBalanceCents" to 0L,
                    "totalCommissionCents" to 0L,
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "agents/agent_$uid")
            Result.failure(e)
        }
    }

    suspend fun createMerchantAccount(businessName: String, category: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            requireUserId()
            val code = "MRC-SD-${(1000..9999).random()}"
            val qrPayload = "JCASH://PAY?merchant=$code&uid=$uid"
            db.collection("merchants").document("merchant_$uid").set(
                mapOf(
                    "userId" to uid,
                    "merchantCode" to code,
                    "businessName" to businessName.trim(),
                    "category" to category.trim(),
                    "qrPayload" to qrPayload,
                    "totalSalesCents" to 0L,
                    "settlementPendingCents" to 0L,
                    "status" to "APPROVED",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "merchants/merchant_$uid")
            Result.failure(e)
        }
    }

    suspend fun createMerchantPaymentRequest(merchant: MerchantAccount, amountCents: Long): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            requireUserId()
            val refCode = SecurityUtils.generateReferenceNumber("PAY")
            val payId = "pay_${System.currentTimeMillis()}"
            db.collection("payments").document(payId).set(
                mapOf(
                    "merchantId" to merchant.id,
                    "merchantUid" to uid,
                    "merchantName" to merchant.businessName,
                    "amountCents" to amountCents,
                    "feeCents" to SecurityUtils.calculateFeeCents(amountCents, 50L, 100L),
                    "referenceCode" to refCode,
                    "status" to "PENDING",
                    "verifiedOnServer" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(refCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "payments")
            Result.failure(e)
        }
    }

    suspend fun submitKyc(nationalId: String, fullName: String, phone: String, city: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            requireUserId()
            db.collection("kyc_records").document("kyc_$uid").set(
                mapOf(
                    "userId" to uid,
                    "nationalIdNumber" to nationalId.trim(),
                    "fullName" to fullName.trim(),
                    "phone" to SecurityUtils.normalizeSudanesePhone(phone),
                    "city" to city.trim(),
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "kyc_records/kyc_$uid")
            Result.failure(e)
        }
    }

    suspend fun submitSupportTicket(category: String, subject: String, message: String, txRef: String?): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            requireUserId()
            val ticketNum = SecurityUtils.generateReferenceNumber("TKT")
            val docId = "tkt_${System.currentTimeMillis()}"
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "ticketNumber" to ticketNum,
                "category" to category,
                "subject" to subject.trim(),
                "message" to message.trim(),
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!txRef.isNullOrBlank()) payload["relatedTxRef"] = txRef.trim()
            db.collection("support_tickets").document(docId).set(payload).await()
            Result.success(ticketNum)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "support_tickets")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("notifications").document(notifId)
                .update("read", true)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications/$notifId")
            Result.failure(e)
        }
    }

    suspend fun updateLanguageInProfile(language: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val docRef = db.collection("users").document(uid)
            if (docRef.get().await().exists()) {
                docRef.update(
                    mapOf(
                        "language" to language,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    // --- ADMIN ACTIONS (Protected by Firestore isAdmin() rules) ---

    suspend fun adminApproveAgent(agentId: String, approve: Boolean, tier: String, reason: String? = null): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            requireUserId()
            val updateMap = mutableMapOf<String, Any>(
                "status" to if (approve) "APPROVED" else "REJECTED",
                "kycVerified" to approve,
                "tier" to tier,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!approve && !reason.isNullOrBlank()) updateMap["rejectionReason"] = reason.trim()
            db.collection("agents").document(agentId).update(updateMap).await()
            db.collection("audit_logs").document("audit_admin_${System.currentTimeMillis()}").set(
                mapOf(
                    "userId" to uid,
                    "actorUid" to uid,
                    "action" to if (approve) "AGENT_APPROVED" else "AGENT_REJECTED",
                    "resourceType" to "agent",
                    "resourceId" to agentId,
                    "details" to "Agent $agentId updated to ${if (approve) "APPROVED ($tier)" else "REJECTED"}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "agents/$agentId")
            Result.failure(e)
        }
    }

    suspend fun adminToggleUserStatus(targetUid: String, suspend: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            requireUserId()
            db.collection("users").document(targetUid).update(
                mapOf(
                    "accountStatus" to if (suspend) "SUSPENDED" else "ACTIVE",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("audit_logs").document("audit_usr_${System.currentTimeMillis()}").set(
                mapOf(
                    "userId" to uid,
                    "actorUid" to uid,
                    "action" to if (suspend) "USER_SUSPENDED" else "USER_REACTIVATED",
                    "resourceType" to "user",
                    "resourceId" to targetUid,
                    "details" to "Admin updated accountStatus for $targetUid",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun adminReplyTicket(ticketId: String, reply: String, status: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("support_tickets").document(ticketId).update(
                mapOf(
                    "adminReply" to reply.trim(),
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "support_tickets/$ticketId")
            Result.failure(e)
        }
    }

    suspend fun updateUserAvatar(avatarBase64: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (avatarBase64.length > 135_000) {
            return Result.failure(IllegalArgumentException("Compressed image exceeds allowed limit"))
        }
        return try {
            requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "avatarBase64" to avatarBase64,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun changeWalletPin(profile: UserProfile, currentPin: String, newPin: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (newPin.length != 4 || !newPin.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("New PIN must be 4 digits"))
        }
        val expectedHash = profile.pinHash
        if (!expectedHash.isNullOrBlank() && !SecurityUtils.verifyPin(currentPin, uid, expectedHash)) {
            return Result.failure(IllegalArgumentException("Current PIN is incorrect"))
        }
        val newHash = SecurityUtils.hashPin(newPin, uid)
        return try {
            requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "pinHash" to newHash,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("audit_logs").document("audit_pin_${System.currentTimeMillis()}").set(
                mapOf(
                    "userId" to uid,
                    "actorUid" to uid,
                    "action" to "WALLET_PIN_CHANGED",
                    "resourceType" to "user",
                    "resourceId" to uid,
                    "details" to "Wallet security PIN updated by user",
                    "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun purchaseDigitalProduct(
        profile: UserProfile,
        wallet: Wallet,
        product: DigitalProduct,
        serviceConfig: ServiceConfig?,
        targetAccountId: String,
        pin: String,
        idempotencyKey: String,
        biometricVerified: Boolean = false
    ): Result<WalletTransaction> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!product.available || (serviceConfig != null && !serviceConfig.enabled)) {
            return Result.failure(IllegalStateException("This digital service is currently unavailable"))
        }
        if (targetAccountId.trim().length < 3) {
            return Result.failure(IllegalArgumentException("Enter valid Player ID or Account Email"))
        }
        if (!biometricVerified) {
            val expectedHash = profile.pinHash
            if (!expectedHash.isNullOrBlank() && !SecurityUtils.verifyPin(pin, uid, expectedHash)) {
                return Result.failure(IllegalArgumentException("Incorrect Wallet PIN"))
            }
        }

        val (feeCents, discountCents, netDebitCents) = SecurityUtils.computeServiceTotals(
            grossCents = product.priceSdgCents,
            feePercentage = serviceConfig?.feePercentage ?: 0.0,
            discountPercentage = serviceConfig?.discountPercentage ?: 0.0
        )
        val txId = idempotencyKey
        val refNum = SecurityUtils.generateReferenceNumber("DIG")
        val voucherSuffix = java.util.UUID.randomUUID().toString().take(8).uppercase()
        val voucherCode = "JC-${product.category}-$voucherSuffix"

        return try {
            requireUserId()
            val walletRef = db.collection("wallets").document(wallet.id)
            val txRef = db.collection("transactions").document(txId)

            val createdTx = db.runTransaction { transaction ->
                val existingTx = transaction.get(txRef)
                if (existingTx.exists()) {
                    return@runTransaction existingTx.toObject(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)!!
                }
                val snap = transaction.get(walletRef)
                val currentBal = snap.getLong("availableBalanceCents") ?: 0L
                val status = snap.getString("status") ?: "ACTIVE"
                if (status != "ACTIVE") throw IllegalStateException("Wallet is $status")
                if (currentBal < netDebitCents) throw IllegalStateException("Insufficient balance")

                transaction.update(
                    walletRef,
                    mapOf(
                        "availableBalanceCents" to (currentBal - netDebitCents),
                        "lastTxId" to txId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val cleanTarget = targetAccountId.trim()
                val noteStr = "Voucher: $voucherCode | ID: $cleanTarget"
                transaction.set(
                    txRef,
                    mapOf(
                        "referenceNumber" to refNum,
                        "idempotencyKey" to idempotencyKey,
                        "senderUid" to uid,
                        "senderWalletId" to wallet.id,
                        "senderName" to profile.fullName,
                        "receiverUid" to "PROVIDER_${product.serviceCode}",
                        "receiverWalletId" to product.serviceCode,
                        "receiverName" to "${product.title} ($cleanTarget)",
                        "txType" to "GAME_APP_PURCHASE",
                        "source" to product.serviceCode,
                        "amountCents" to product.priceSdgCents,
                        "feeCents" to feeCents,
                        "discountCents" to discountCents,
                        "totalDebitCents" to netDebitCents,
                        "status" to "SUCCESS",
                        "note" to noteStr,
                        "sandboxMode" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    db.collection("ledger_entries").document("${txId}_debit"),
                    mapOf(
                        "txId" to txId,
                        "referenceNumber" to refNum,
                        "walletId" to wallet.id,
                        "userId" to uid,
                        "entryType" to "DEBIT",
                        "accountCategory" to "USER_WALLET",
                        "amountCents" to netDebitCents,
                        "currency" to "SDG",
                        "description" to "Purchase ${product.title} ($cleanTarget)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    db.collection("notifications").document("notif_dig_$txId"),
                    mapOf(
                        "userId" to uid,
                        "title" to "تم شحن ${product.title}",
                        "body" to "الكود/الطلب: $voucherCode • الحساب: $cleanTarget (مرجع: $refNum)",
                        "category" to "GAMES",
                        "referenceId" to txId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                WalletTransaction(
                    id = txId,
                    referenceNumber = refNum,
                    idempotencyKey = idempotencyKey,
                    senderUid = uid,
                    senderWalletId = wallet.id,
                    senderName = profile.fullName,
                    receiverUid = "PROVIDER_${product.serviceCode}",
                    receiverWalletId = product.serviceCode,
                    receiverName = "${product.title} ($cleanTarget)",
                    txType = "GAME_APP_PURCHASE",
                    source = product.serviceCode,
                    amountCents = product.priceSdgCents,
                    feeCents = feeCents,
                    discountCents = discountCents,
                    totalDebitCents = netDebitCents,
                    status = "SUCCESS",
                    note = noteStr,
                    sandboxMode = true,
                    createdAt = Timestamp.now(),
                    updatedAt = Timestamp.now()
                )
            }.await()
            Result.success(createdTx)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "transactions/$txId")
            Result.failure(e)
        }
    }

    suspend fun adminSeedDefaultCatalog(): Result<Unit> {
        return try {
            requireUserId()
            val batch = db.batch()
            SudanPartnerCatalog.defaultServiceConfigs.forEach { svc ->
                batch.set(
                    db.collection("service_configs").document(svc.serviceCode),
                    mapOf(
                        "serviceCode" to svc.serviceCode,
                        "serviceName" to svc.serviceName,
                        "category" to svc.category,
                        "enabled" to svc.enabled,
                        "feePercentage" to svc.feePercentage,
                        "discountPercentage" to svc.discountPercentage,
                        "minVersionRequired" to svc.minVersionRequired,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            SudanPartnerCatalog.defaultDigitalProducts.forEach { p ->
                batch.set(
                    db.collection("digital_products").document(p.productId),
                    mapOf(
                        "productId" to p.productId,
                        "providerProductId" to p.providerProductId,
                        "serviceCode" to p.serviceCode,
                        "title" to p.title,
                        "category" to p.category,
                        "priceSdgCents" to p.priceSdgCents,
                        "available" to p.available,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "service_configs")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateServiceConfig(config: ServiceConfig): Result<Unit> {
        return try {
            requireUserId()
            db.collection("service_configs").document(config.serviceCode).set(
                mapOf(
                    "serviceCode" to config.serviceCode,
                    "serviceName" to config.serviceName,
                    "category" to config.category,
                    "enabled" to config.enabled,
                    "feePercentage" to config.feePercentage,
                    "discountPercentage" to config.discountPercentage,
                    "minVersionRequired" to config.minVersionRequired,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "service_configs/${config.serviceCode}")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateDigitalProduct(product: DigitalProduct): Result<Unit> {
        return try {
            requireUserId()
            db.collection("digital_products").document(product.productId).set(
                mapOf(
                    "productId" to product.productId,
                    "providerProductId" to product.providerProductId,
                    "serviceCode" to product.serviceCode,
                    "title" to product.title,
                    "category" to product.category,
                    "priceSdgCents" to product.priceSdgCents,
                    "available" to product.available,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "digital_products/${product.productId}")
            Result.failure(e)
        }
    }

    suspend fun adminApplyFxRateUpdate(pctChange: Double, products: List<DigitalProduct>): Result<Unit> {
        return try {
            requireUserId()
            val batch = db.batch()
            products.forEach { p ->
                val updatedCents = kotlin.math.max(100L, (p.priceSdgCents * (1.0 + pctChange / 100.0)).toLong())
                batch.set(
                    db.collection("digital_products").document(p.productId),
                    mapOf(
                        "productId" to p.productId,
                        "providerProductId" to p.providerProductId,
                        "serviceCode" to p.serviceCode,
                        "title" to p.title,
                        "category" to p.category,
                        "priceSdgCents" to updatedCents,
                        "available" to p.available,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "digital_products")
            Result.failure(e)
        }
    }
}
