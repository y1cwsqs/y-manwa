package com.liar.jmcomicplus.data.network.crypto

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(DelicateCryptographyApi::class, ExperimentalEncodingApi::class)
suspend fun aesEcbDecryptBase64ToString(cipherTextBase64: String, keyHex: String): String {
    val aes = CryptographyProvider.Default.get(AES.ECB)
    val key = aes.keyDecoder().decodeFromByteArray(AES.Key.Format.RAW, keyHex.encodeToByteArray())
    val cipher = key.cipher()
    val decrypted = cipher.decrypt(Base64.Default.decode(cipherTextBase64))
    return decrypted.decodeToString()
}
