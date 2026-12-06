package com.liar.jmcomicplus.data.network.manwa

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val MANWA_IMG_KEY = "my2ecret782ecret"

actual fun decryptManwaImage(payload: ByteArray): ByteArray? = runCatching {
    val keyBytes = MANWA_IMG_KEY.toByteArray(Charsets.UTF_8)
    val cipher = Cipher.getInstance("AES/CBC/NoPadding")
    cipher.init(
        Cipher.DECRYPT_MODE,
        SecretKeySpec(keyBytes, "AES"),
        IvParameterSpec(keyBytes),
    )
    stripPadding(cipher.doFinal(payload))
}.getOrNull()

private fun stripPadding(bytes: ByteArray): ByteArray {
    if (bytes.isEmpty()) return bytes
    val pad = bytes.last().toInt() and 0xFF
    if (pad in 1..16 && pad <= bytes.size) {
        val start = bytes.size - pad
        var allPad = true
        for (i in start until bytes.size) {
            if ((bytes[i].toInt() and 0xFF) != pad) {
                allPad = false
                break
            }
        }
        if (allPad) return bytes.copyOf(start)
    }
    return bytes
}
