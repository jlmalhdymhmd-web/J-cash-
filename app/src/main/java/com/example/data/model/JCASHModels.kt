package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val phone: String = "",
    val email: String? = null,
    val role: String = "CUSTOMER",
    val kycStatus: String = "UNVERIFIED",
    val accountStatus: String = "ACTIVE",
    val walletId: String = "",
    val walletNumber: String = "",
    val pinHash: String? = null,
    val phoneVerified: Boolean = false,
    val sandboxMode: Boolean = true,
    val language: String = "ar",
    val avatarBase64: String? = null,
    val lastDevice: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WalletDirectoryEntry(
    @DocumentId val id: String = "",
    val walletId: String = "",
    val walletNumber: String = "",
    val phone: String = "",
    val ownerUid: String = "",
    val displayName: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Wallet(
    @DocumentId val id: String = "",
    val walletNumber: String = "",
    val userId: String = "",
    val ownerName: String = "",
    val availableBalanceCents: Long = 0L,
    val pendingBalanceCents: Long = 0L,
    val currency: String = "SDG",
    val status: String = "ACTIVE",
    val lastTxId: String? = null,
    val sandboxMode: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WalletTransaction(
    @DocumentId val id: String = "",
    val referenceNumber: String = "",
    val idempotencyKey: String = "",
    val senderUid: String = "",
    val senderWalletId: String = "",
    val senderName: String = "",
    val receiverUid: String = "",
    val receiverWalletId: String = "",
    val receiverName: String = "",
    val txType: String = "P2P_WALLET",
    val source: String = "JCASH_WALLET",
    val amountCents: Long = 0L,
    val feeCents: Long = 0L,
    val discountCents: Long = 0L,
    val totalDebitCents: Long = 0L,
    val status: String = "SUCCESS",
    val note: String? = null,
    val sandboxMode: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LedgerEntry(
    @DocumentId val id: String = "",
    val txId: String = "",
    val referenceNumber: String = "",
    val walletId: String = "",
    val userId: String = "",
    val entryType: String = "DEBIT",
    val accountCategory: String = "USER_WALLET",
    val amountCents: Long = 0L,
    val currency: String = "SDG",
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgentAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val agentCode: String = "",
    val businessName: String = "",
    val city: String = "",
    val tier: String = "STANDARD",
    val kycVerified: Boolean = false,
    val commissionRateBps: Long = 50L,
    val floatBalanceCents: Long = 0L,
    val totalCommissionCents: Long = 0L,
    val status: String = "PENDING",
    val rejectionReason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MerchantAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val merchantCode: String = "",
    val businessName: String = "",
    val category: String = "",
    val qrPayload: String = "",
    val totalSalesCents: Long = 0L,
    val settlementPendingCents: Long = 0L,
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MerchantPayment(
    @DocumentId val id: String = "",
    val merchantId: String = "",
    val merchantUid: String = "",
    val merchantName: String = "",
    val payerUid: String? = null,
    val payerWalletId: String? = null,
    val amountCents: Long = 0L,
    val feeCents: Long = 0L,
    val referenceCode: String = "",
    val status: String = "PENDING",
    val verifiedOnServer: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TelecomOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val provider: String = "ZAIN",
    val serviceType: String = "AIRTIME",
    val phoneNumber: String = "",
    val bundleName: String = "",
    val amountCents: Long = 0L,
    val feeCents: Long = 0L,
    val referenceNumber: String = "",
    val adapterMode: String = "SANDBOX",
    val status: String = "SUCCESS",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "TRANSFER",
    val referenceId: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ticketNumber: String = "",
    val category: String = "GENERAL",
    val subject: String = "",
    val message: String = "",
    val relatedTxRef: String? = null,
    val status: String = "OPEN",
    val adminReply: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class KycRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nationalIdNumber: String = "",
    val fullName: String = "",
    val phone: String = "",
    val city: String = "",
    val status: String = "PENDING",
    val reviewerNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorUid: String = "",
    val action: String = "",
    val resourceType: String = "",
    val resourceId: String = "",
    val details: String = "",
    val deviceModel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentProvider(
    @DocumentId val id: String = "",
    val code: String = "",
    val nameAr: String = "",
    val nameEn: String = "",
    val providerType: String = "BANK",
    val enabled: Boolean = true,
    val sandboxOnly: Boolean = true,
    val feeBps: Long = 50L,
    val minFeeCents: Long = 500L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemSetting(
    @DocumentId val id: String = "",
    val p2pFeeBps: Long = 100L,
    val minP2pFeeCents: Long = 500L,
    val maxSingleTxCents: Long = 50000000L,
    val sandboxEnabled: Boolean = true,
    val maintenanceMode: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServiceConfig(
    @DocumentId val id: String = "",
    val serviceCode: String = "",
    val serviceName: String = "",
    val category: String = "SYSTEM",
    val enabled: Boolean = true,
    val feePercentage: Double = 0.0,
    val discountPercentage: Double = 0.0,
    val minVersionRequired: String = "1.0.0",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DigitalProduct(
    @DocumentId val id: String = "",
    val productId: String = "",
    val providerProductId: String = "",
    val serviceCode: String = "",
    val title: String = "",
    val category: String = "PUBG",
    val priceSdgCents: Long = 0L,
    val available: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
