package com.liar.jmcomicplus.data.network.manwa

/** 解密漫蛙章节图片：AES/CBC/NoPadding，key = iv = "my2ecret782ecret"。 */
expect fun decryptManwaImage(payload: ByteArray): ByteArray?
