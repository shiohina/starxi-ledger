package com.starxi.meowledger.parser

import com.starxi.meowledger.data.RecordSource
import com.starxi.meowledger.data.TransactionEntity
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class DuplicateGuard {

    private data class SeenEntry(
        val timestampMillis: Long,
        val merchantNorm: String,
        val source: String
    )

    private val recentMemory = ConcurrentHashMap<String, MutableList<SeenEntry>>()

    fun isMemoryDuplicate(
        channel: String,
        type: String,
        amountCents: Long,
        nowMillis: Long,
        windowSeconds: Int,
        merchantNorm: String = "",
        source: String = ""
    ): Boolean {
        val key = "${channel}_${type}_${amountCents}"
        val windowMs = windowSeconds * 1000L
        prune(nowMillis, windowMs * 2)
        val entries = recentMemory[key] ?: return false
        synchronized(entries) {
            return entries.any { prev ->
                abs(nowMillis - prev.timestampMillis) <= windowMs &&
                    isLikelySameTransaction(prev.merchantNorm, prev.source, merchantNorm, source)
            }
        }
    }

    fun markSeen(
        channel: String,
        type: String,
        amountCents: Long,
        nowMillis: Long,
        merchantNorm: String = "",
        source: String = ""
    ) {
        val key = "${channel}_${type}_${amountCents}"
        val list = recentMemory.computeIfAbsent(key) { mutableListOf() }
        synchronized(list) {
            list.add(SeenEntry(nowMillis, merchantNorm, source))
            if (list.size > 8) {
                list.removeAt(0)
            }
        }
    }

    fun isDatabaseDuplicate(
        candidates: List<TransactionEntity>,
        nowMillis: Long,
        windowSeconds: Int,
        merchantNorm: String = "",
        source: String = ""
    ): Boolean {
        val windowMs = windowSeconds * 1000L
        return candidates.any { tx ->
            abs(nowMillis - tx.timestampMillis) <= windowMs &&
                isLikelySameTransaction(
                    PaymentParser.normalizeMerchantForMatch(tx.merchant),
                    tx.source,
                    merchantNorm,
                    source
                )
        }
    }

    private fun isLikelySameTransaction(
        prevMerchantNorm: String,
        prevSource: String,
        incomingMerchantNorm: String,
        incomingSource: String
    ): Boolean {
        // Two formal notifications within 60s with two clearly DIFFERENT non-generic merchants
        // (e.g. Stall A ¥12.00 then Drink Shop B ¥12.00) are distinct real-world purchases.
        if (prevSource == RecordSource.AUTO_NOTIFICATION &&
            incomingSource == RecordSource.AUTO_NOTIFICATION &&
            prevMerchantNorm.length >= 2 &&
            incomingMerchantNorm.length >= 2 &&
            !prevMerchantNorm.contains(incomingMerchantNorm) &&
            !incomingMerchantNorm.contains(prevMerchantNorm)
        ) {
            return false
        }
        return true
    }

    private fun prune(nowMillis: Long, ttlMs: Long) {
        val it = recentMemory.entries.iterator()
        while (it.hasNext()) {
            val entries = it.next().value
            synchronized(entries) {
                entries.removeAll { nowMillis - it.timestampMillis > ttlMs }
                if (entries.isEmpty()) it.remove()
            }
        }
    }
}
