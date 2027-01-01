package com.starxi.meowledger.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    @Test
    fun csvHasBomChineseHeaderAndRfc4180Escaping() {
        val txs = listOf(
            TransactionEntity(
                id = 1L,
                amountCents = 2850L,
                type = TransactionType.EXPENSE,
                category = "餐饮",
                merchant = "老王,面馆\"总店\"\n分店",
                note = "加了,一份牛肉",
                channel = PaymentChannel.WECHAT,
                source = RecordSource.MANUAL,
                timestampMillis = 1_700_000_000_000L
            ),
            TransactionEntity(
                id = 2L,
                amountCents = 50000L,
                type = TransactionType.INCOME,
                category = "工资",
                merchant = "普通公司",
                note = "无特殊字符",
                channel = PaymentChannel.ALIPAY,
                source = RecordSource.AUTO_NOTIFICATION,
                timestampMillis = 1_700_000_100_000L
            )
        )

        val csv = BackupCodec.exportCsv(txs)
        assertTrue(csv.startsWith("\uFEFF"))

        val withoutBom = csv.removePrefix("\uFEFF")
        val firstLine = withoutBom.substringBefore("\r\n")
        assertTrue(firstLine.contains("时间"))
        assertTrue(firstLine.contains("金额"))
        assertTrue(firstLine.contains("分类"))
        assertTrue(firstLine.contains("备注"))

        assertTrue(csv.contains("\"老王,面馆\"\"总店\"\"\n分店\""))
        assertTrue(csv.contains("\"加了,一份牛肉\""))

        assertTrue(csv.contains(",普通公司,"))
        assertFalse(csv.contains("\"普通公司\""))
        assertTrue(csv.contains(",28.50,"))
        assertTrue(csv.contains(",500.00,"))
    }

    @Test
    fun jsonRoundTripPreservesAllFields() {
        val payload = BackupPayload(
            transactions = listOf(
                TransactionEntity(
                    id = 7L,
                    amountCents = 123456L,
                    type = TransactionType.INCOME,
                    category = "兼职",
                    merchant = "张三\"设计\"",
                    note = "第一行\n第二行\r\n第三行\\反斜杠，逗号，emoji 🌟",
                    channel = PaymentChannel.ALIPAY,
                    source = RecordSource.AUTO_ACCESSIBILITY,
                    timestampMillis = 1_800_000_000_123L,
                    rawSignature = "sig_abc_123",
                    createdAtMillis = 1_800_000_000_999L
                ),
                TransactionEntity(
                    id = 0L,
                    amountCents = 99L,
                    type = TransactionType.EXPENSE,
                    category = "其他",
                    merchant = "",
                    note = "",
                    channel = PaymentChannel.MANUAL,
                    source = RecordSource.MANUAL,
                    timestampMillis = 1L,
                    rawSignature = "",
                    createdAtMillis = 2L
                )
            ),
            customRules = listOf(
                CategoryRuleEntity(
                    id = 11L,
                    keyword = "谷子店",
                    category = "购物",
                    type = TransactionType.EXPENSE,
                    isBuiltIn = false,
                    priority = 5
                ),
                CategoryRuleEntity(
                    id = 12L,
                    keyword = "稿费",
                    category = "兼职",
                    type = TransactionType.INCOME,
                    isBuiltIn = false,
                    priority = 20
                )
            ),
            skin = CustomSkinConfig(
                presetId = "shrine_crimson",
                useCustomColors = true,
                customPrimaryHex = 0xFF112233,
                customExpenseHex = 0xFF445566,
                customIncomeHex = 0xFF778899,
                customLightBgHex = 0xFFAABBCC,
                customDarkBgHex = 0xFF010203,
                wallpaperPath = "/data/user/0/com.starxi.meowledger/files/wp.png",
                wallpaperAlpha = 0.37f,
                customAvatarPath = "/data/user/0/com.starxi.meowledger/files/avatar.png",
                companionName = "星汐",
                userTitle = "小鱼",
                cardAlpha = 0.76f,
                cornerRadiusDp = 28,
                fontScale = 1.12f,
                stardustEnabled = false,
                wallpaperBlurDp = 9.5f
            ),
            exportedAtMillis = 1_800_000_123_456L
        )

        val json = BackupCodec.exportJson(payload)
        val restored = BackupCodec.importJson(json)

        assertEquals(payload, restored)
        assertEquals(payload.transactions, restored.transactions)
        assertEquals(payload.customRules, restored.customRules)
        assertEquals(payload.skin, restored.skin)
        assertEquals(payload.exportedAtMillis, restored.exportedAtMillis)
    }

    @Test
    fun jsonRoundTripAllowsNullSkinAndEmptyLists() {
        val payload = BackupPayload(
            transactions = emptyList(),
            customRules = emptyList(),
            skin = null,
            exportedAtMillis = 42L
        )
        val restored = BackupCodec.importJson(BackupCodec.exportJson(payload))
        assertNull(restored.skin)
        assertTrue(restored.transactions.isEmpty())
        assertTrue(restored.customRules.isEmpty())
        assertEquals(42L, restored.exportedAtMillis)
    }

    @Test
    fun importLegacyV1SkinUsesV11DefaultsForNewFields() {
        val legacy = """
            {
              "formatVersion": 1,
              "transactions": [],
              "customRules": [],
              "skin": {
                "presetId": "cream_cheese",
                "useCustomColors": false,
                "companionName": "汐",
                "userTitle": "主人"
              }
            }
        """.trimIndent()
        val restored = BackupCodec.importJson(legacy)
        val skin = restored.skin!!
        assertEquals("cream_cheese", skin.presetId)
        assertEquals(0.72f, skin.wallpaperAlpha)
        assertEquals(0.72f, skin.cardAlpha)
        assertEquals(22, skin.cornerRadiusDp)
        assertEquals(1.0f, skin.fontScale)
        assertTrue(skin.stardustEnabled)
        assertEquals(0f, skin.wallpaperBlurDp)
    }
}
