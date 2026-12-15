package com.retrobit.app.ui.screens

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/** A separate, shorter pairing secret; the QR retains its independent 128-bit key. */
internal object PhonePadShortCode {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generate(random: SecureRandom): String = buildString {
        repeat(12) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
    }

    fun expand(code: String): String? {
        val normalized = code.trim().replace("-", "").uppercase(Locale.ROOT)
        if (normalized.length != 12 || normalized.any { it !in ALPHABET }) return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(("retrobit-phonepad-code-v1:" + normalized).toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}
