package com.starxi.meowledger.parser

import com.starxi.meowledger.data.TransactionEntity
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class DuplicateGuard {
    private val recentMemory = ConcurrentHashMap<String, Long>()

    fun isMemoryDuplicate(
        channel: String,
        type: String,
        amountCents: Long,
        nowMillis: Long,
        windowSeconds: Int
    ): Boolean {
        val key = "${channel}_${type}_${amountCents}"
        val windowMs = windowSeconds * 1000L
        prune(nowMillis, windowMs * 2)
        val prev = recentMemory[key]
        if (prev != null && abs(nowMillis - prev) <= windowMs) {
            return true
        }
        return false
    }

    fun markSeen(
        channel: String,
        type: String,
        amountCents: Long,
        nowMillis: Long
    ) {
        val key = "${channel}_${type}_${amountCents}"
        recentMemory[key] = nowMillis
    }

    fun isDatabaseDuplicate(
        candidates: List<TransactionEntity>,
        nowMillis: Long,
        windowSeconds: Int
    ): Boolean {
        val windowMs = windowSeconds * 1000L
        return candidates.any { abs(nowMillis - it.timestampMillis) <= windowMs }
    }

    private fun prune(nowMillis: Long, ttlMs: Long) {
        val it = recentMemory.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (nowMillis - e.value > ttlMs) {
                it.remove()
            }
        }
    }
}
