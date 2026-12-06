package com.liar.jmcomicplus.ui.bookshelf

/**
 * 书架封面磁盘缓存目录；返回 null 表示该平台不做磁盘缓存。
 */
expect fun shelfCoverCacheDir(): String?
