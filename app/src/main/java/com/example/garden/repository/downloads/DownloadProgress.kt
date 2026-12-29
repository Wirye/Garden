package com.example.garden.repository.downloads

/**
 * @param fraction доля от 0 до 1
 * @param totalBytes сколько весит файл целиком; null, пока это неизвестно
 * @param isEstimated вес посчитан по уже скачанным частям: у потоков HLS и глав манги сервер его не называет
 */
data class DownloadProgress(
    val fraction: Float,
    val totalBytes: Long? = null,
    val isEstimated: Boolean = false
) {
    companion object {
        /** Скачано [finished] частей из [count], и вместе они весят [bytes] */
        fun ofParts(finished: Int, count: Int, bytes: Long) = DownloadProgress(
            fraction = finished.toFloat() / count,
            totalBytes = if (finished > 0) bytes * count / finished else null,
            isEstimated = finished < count
        )
    }
}
