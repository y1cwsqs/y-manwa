package com.liar.jmcomicplus.data.network.crypto

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.MD5

@OptIn(DelicateCryptographyApi::class)
suspend fun md5Hex(value: String): String {
    val digest = CryptographyProvider.Default.get(MD5).hasher().hash(value.encodeToByteArray())
    return digest.joinToString("") { byte ->
        (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
    }
}
