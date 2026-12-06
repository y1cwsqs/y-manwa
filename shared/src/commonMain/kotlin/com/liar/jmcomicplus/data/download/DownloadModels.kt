package com.liar.jmcomicplus.data.download

sealed interface ChapterDownloadState {

    data object Pending : ChapterDownloadState

    data class Downloading(
        val downloadedImages: Int,
        val totalImages: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,

        val speedBytesPerSecond: Long,
    ) : ChapterDownloadState

    data object Completed : ChapterDownloadState

    data class Failed(
        val reason: String,
    ) : ChapterDownloadState

    data object Paused : ChapterDownloadState
}

data class DownloadTaskUi(
    val comicId: Int,
    val comicName: String,
    val chapterId: Long,
    val chapterTitle: String,
    val state: ChapterDownloadState,
) {

    val progressFraction: Float
        get() = when (val s = state) {
            is ChapterDownloadState.Downloading ->
                if (s.totalImages <= 0) 0f else s.downloadedImages.toFloat() / s.totalImages
            ChapterDownloadState.Completed -> 1f
            else -> 0f
        }

    val isFinished: Boolean
        get() = state is ChapterDownloadState.Completed || state is ChapterDownloadState.Failed
}

data class DownloadOverview(
    val isRunning: Boolean = true,
    val totalProgressPercent: Int = 0,
    val totalSpeedBytesPerSecond: Long = 0,
    val totalDownloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val activeCount: Int = 0,
    val pendingCount: Int = 0,
)
