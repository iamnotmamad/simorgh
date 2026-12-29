package com.simorgh.data

internal fun shouldRecordDownloadStart(existingStartTimeMillis: Long): Boolean {
    return existingStartTimeMillis <= 0L
}

internal fun validDownloadDurationMillis(
    startTimeMillis: Long,
    nowMillis: Long,
): Long? {
    if (startTimeMillis <= 0L || startTimeMillis > nowMillis) {
        return null
    }
    return nowMillis - startTimeMillis
}
