package com.example.core.security

import java.security.MessageDigest
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToLong

object SecurityUtils {

    fun hashPin(pin: String, salt: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$pin:jcash-sudan-v1".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, salt: String, expectedHash: String): Boolean {
        if (expectedHash.isBlank()) return true
        return hashPin(pin, salt) == expectedHash
    }

    fun normalizeSudanesePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.startsWith("249") && digits.length >= 12 -> "+$digits"
            digits.startsWith("0") && digits.length == 10 -> "+249${digits.drop(1)}"
            digits.length == 9 -> "+249$digits"
            else -> if (raw.startsWith("+")) raw.trim() else "+$digits"
        }
    }

    fun isValidSudanesePhone(raw: String): Boolean {
        val normalized = normalizeSudanesePhone(raw)
        return Regex("^\\+249[19][0-9]{8}$").matches(normalized) ||
            Regex("^\\+249[0-9]{9}$").matches(normalized)
    }

    fun phoneLookupDocId(phone: String): String {
        val clean = normalizeSudanesePhone(phone)
            .replace("+", "p_")
            .replace(Regex("[^A-Za-z0-9_]"), "_")
        return "ph_$clean"
    }

    fun walletLookupDocId(walletNumber: String): String {
        val clean = walletNumber.uppercase(Locale.US).replace(Regex("[^A-Z0-9_]"), "_")
        return "wn_$clean"
    }

    fun generateWalletId(uid: String): String {
        val suffix = uid.filter { it.isLetterOrDigit() }.take(10).ifBlank { "user" }
        return "w_${suffix}_${System.currentTimeMillis().toString().takeLast(6)}"
    }

    fun generateWalletNumber(): String {
        val num = (100000..999999).random()
        return "JC-$num"
    }

    fun generateReferenceNumber(prefix: String = "JC"): String {
        val rand = (100000..999999).random()
        val ts = (System.currentTimeMillis() % 1000000L).toString().padStart(6, '0')
        return "$prefix$ts$rand"
    }

    fun generateIdempotencyKey(): String = "idem_${UUID.randomUUID().toString().replace("-", "")}"

    fun calculateFeeCents(amountCents: Long, feeBps: Long, minFeeCents: Long): Long {
        if (amountCents <= 0L || feeBps <= 0L) return 0L
        val computed = ((amountCents.toDouble() * feeBps.toDouble()) / 10000.0).roundToLong()
        return max(computed, minFeeCents)
    }

    fun computeServiceTotals(
        grossCents: Long,
        feePercentage: Double,
        discountPercentage: Double
    ): Triple<Long, Long, Long> {
        if (grossCents <= 0L) return Triple(0L, 0L, 0L)
        val feeCents = ((grossCents.toDouble() * feePercentage.coerceAtLeast(0.0)) / 100.0).roundToLong()
        val discountCents = ((grossCents.toDouble() * discountPercentage.coerceAtLeast(0.0)) / 100.0).roundToLong()
        val netDebitCents = max(1L, grossCents + feeCents - discountCents)
        return Triple(feeCents, discountCents, netDebitCents)
    }

    fun compareVersions(current: String, minRequired: String): Int {
        val currParts = current.trim().split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val minParts = minRequired.trim().split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val maxLen = max(currParts.size, minParts.size)
        for (i in 0 until maxLen) {
            val c = currParts.getOrElse(i) { 0 }
            val m = minParts.getOrElse(i) { 0 }
            if (c != m) return c.compareTo(m)
        }
        return 0
    }

    fun formatSdg(cents: Long, isArabic: Boolean = true): String {
        val amount = cents / 100.0
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val formatted = nf.format(amount)
        return if (isArabic) "$formatted ج.س" else "$formatted SDG"
    }

    fun parseSdgToCents(input: String): Long? {
        val normalized = input.trim().replace(",", "")
        val value = normalized.toDoubleOrNull() ?: return null
        if (value <= 0.0 || value > 50_000_000.0) return null
        return (value * 100.0).roundToLong()
    }
}
