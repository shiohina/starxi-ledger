package com.starxi.meowledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.ui.components.CategoryVisuals
import com.starxi.meowledger.ui.theme.FourPointStar
import com.starxi.meowledger.ui.theme.LocalStarXiColors
import java.util.Calendar

private data class CategorySlice(
    val category: String,
    val totalCents: Long,
    val count: Int,
    val ratio: Float,
    val color: Color
)

@Composable
fun StatsScreen(
    yearMonth: Pair<Int, Int>,
    transactions: List<TransactionEntity>,
    onShiftMonth: (Int) -> Unit
) {
    val colors = LocalStarXiColors.current
    var byYear by remember { mutableStateOf(false) }
    var targetType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var selectedSliceIndex by remember { mutableIntStateOf(-1) }

    val periodTxs = remember(transactions, yearMonth, byYear, targetType) {
        val cal = Calendar.getInstance()
        transactions.filter { tx ->
            if (tx.type != targetType) return@filter false
            cal.timeInMillis = tx.timestampMillis
            val sameYear = cal.get(Calendar.YEAR) == yearMonth.first
            val sameMonth = (cal.get(Calendar.MONTH) + 1) == yearMonth.second
            if (byYear) sameYear else (sameYear && sameMonth)
        }
    }

    val totalCents = remember(periodTxs) { periodTxs.sumOf { it.amountCents } }

    val slicePalette = remember(colors) {
        listOf(
            colors.primary,
            colors.expense,
            colors.income,
            Color(0xFF4EC5CB),
            Color(0xFFB388FF),
            Color(0xFFFF9F7A),
            Color(0xFF64C98A),
            Color(0xFF7CA7FF)
        )
    }

    val slices = remember(periodTxs, totalCents, slicePalette) {
        if (totalCents <= 0L) {
            emptyList()
        } else {
            periodTxs.groupBy { it.category }
                .entries
                .map { (cat, list) -> Triple(cat, list.sumOf { it.amountCents }, list.size) }
                .sortedByDescending { it.second }
                .mapIndexed { idx, (cat, sum, cnt) ->
                    CategorySlice(
                        category = cat,
                        totalCents = sum,
                        count = cnt,
                        ratio = sum.toFloat() / totalCents.toFloat(),
                        color = slicePalette[idx % slicePalette.size]
                    )
                }
        }
    }

    val channelTotals = remember(periodTxs) {
        val base = mutableListOf(
            Triple("微信支付", periodTxs.filter { it.channel == PaymentChannel.WECHAT }.sumOf { it.amountCents }, colors.wechat),
            Triple("支付宝", periodTxs.filter { it.channel == PaymentChannel.ALIPAY }.sumOf { it.amountCents }, colors.alipay)
        )
        val unionPaySum = periodTxs.filter { it.channel == PaymentChannel.UNIONPAY }.sumOf { it.amountCents }
        if (unionPaySum > 0L) base.add(Triple("云闪付", unionPaySum, colors.income))
        val bankSum = periodTxs.filter { PaymentChannel.isBankFallback(it.channel) }.sumOf { it.amountCents }
        if (bankSum > 0L) base.add(Triple("银行卡", bankSum, colors.expense))
        base.add(Triple("手动记账", periodTxs.filter { it.channel == PaymentChannel.MANUAL }.sumOf { it.amountCents }, colors.primary))
        base.toList()
    }

    val dailyBars = remember(periodTxs, byYear, yearMonth) {
        if (byYear) {
            emptyList()
        } else {
            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, yearMonth.first)
                set(Calendar.MONTH, yearMonth.second - 1)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val buckets = LongArray(daysInMonth)
            val c2 = Calendar.getInstance()
            for (tx in periodTxs) {
                c2.timeInMillis = tx.timestampMillis
                val day = (c2.get(Calendar.DAY_OF_MONTH) - 1).coerceIn(0, daysInMonth - 1)
                buckets[day] += tx.amountCents
            }
            buckets.toList()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        item(key = "controls") {
            Surface(
                shape = RoundedCornerShape(colors.cardRadiusDp.dp),
                color = colors.card,
                border = BorderStroke(1.2.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FourPointStar(color = colors.primary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("星轨账单统计", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(onClick = { onShiftMonth(if (byYear) -12 else -1) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一周期")
                        }
                        Text(
                            text = if (byYear) "${yearMonth.first}年" else "${yearMonth.first}年${yearMonth.second}月",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        IconButton(onClick = { onShiftMonth(if (byYear) 12 else 1) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "下一周期")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !byYear, onClick = { byYear = false; selectedSliceIndex = -1 }, label = { Text("按月") })
                        FilterChip(selected = byYear, onClick = { byYear = true; selectedSliceIndex = -1 }, label = { Text("按年") })
                        Spacer(modifier = Modifier.width(6.dp))
                        FilterChip(
                            selected = targetType == TransactionType.EXPENSE,
                            onClick = { targetType = TransactionType.EXPENSE; selectedSliceIndex = -1 },
                            label = { Text("支出") }
                        )
                        FilterChip(
                            selected = targetType == TransactionType.INCOME,
                            onClick = { targetType = TransactionType.INCOME; selectedSliceIndex = -1 },
                            label = { Text("收入") }
                        )
                    }
                }
            }
        }

        item(key = "donut") {
            Surface(
                shape = RoundedCornerShape(colors.cardRadiusDp.dp),
                color = colors.card,
                border = BorderStroke(1.2.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val activeSlice = slices.getOrNull(selectedSliceIndex)
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(196.dp)) {
                        Canvas(modifier = Modifier.size(180.dp)) {
                            val strokeWidth = 26.dp.toPx()
                            val inset = strokeWidth / 2f
                            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                            if (slices.isEmpty()) {
                                drawArc(
                                    color = colors.primarySoft,
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth)
                                )
                            } else {
                                var start = -90f
                                slices.forEachIndexed { idx, slice ->
                                    val sweep = (slice.ratio * 360f).coerceAtLeast(2f)
                                    val width = if (idx == selectedSliceIndex) strokeWidth * 1.2f else strokeWidth
                                    drawArc(
                                        color = slice.color,
                                        startAngle = start,
                                        sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = width, cap = StrokeCap.Butt)
                                    )
                                    start += sweep
                                }
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = activeSlice?.let { "${CategoryVisuals.emojiFor(it.category)} ${it.category}" }
                                    ?: if (targetType == TransactionType.EXPENSE) "总支出" else "总收入",
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                            Text(
                                text = MoneyFormat.formatYuanSymbol(activeSlice?.totalCents ?: totalCents),
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Black,
                                color = colors.textPrimary
                            )
                            Text(
                                text = activeSlice?.let { "${(it.ratio * 100).toInt()}% · ${it.count}笔" } ?: "共 ${periodTxs.size} 笔",
                                fontSize = 11.sp,
                                color = activeSlice?.color ?: colors.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (slices.isEmpty()) {
                        Text("当前周期暂无记录", fontSize = 13.sp, color = colors.textSecondary)
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            slices.forEachIndexed { idx, slice ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selectedSliceIndex == idx) colors.primarySoft else Color.Transparent)
                                        .clickable {
                                            selectedSliceIndex = if (selectedSliceIndex == idx) -1 else idx
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(CategoryVisuals.emojiFor(slice.category), fontSize = 18.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = "${slice.category}（${slice.count}笔）",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            Spacer(modifier = Modifier.weight(1f))
                                            Text(
                                                text = "${MoneyFormat.formatYuanSymbol(slice.totalCents)} · ${(slice.ratio * 100).toInt()}%",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        LinearProgressIndicator(
                                            progress = { slice.ratio },
                                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                                            color = slice.color,
                                            trackColor = colors.primarySoft
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!byYear && dailyBars.isNotEmpty()) {
            item(key = "daily") {
                val maxVal = (dailyBars.maxOrNull() ?: 0L).coerceAtLeast(1L)
                Surface(
                    shape = RoundedCornerShape(colors.cardRadiusDp.dp),
                    color = colors.card,
                    border = BorderStroke(1.2.dp, colors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FourPointStar(color = colors.primary, modifier = Modifier.size(11.dp))
                            Text("每日花销星柱", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(84.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            dailyBars.forEach { cents ->
                                val ratio = (cents.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((76 * if (cents == 0L) 0.06f else ratio).dp)
                                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .background(
                                            if (cents == 0L) colors.primarySoft
                                            else if (targetType == TransactionType.EXPENSE) colors.expense else colors.income
                                        )
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text("1日", fontSize = 10.sp, color = colors.textSecondary)
                            Spacer(modifier = Modifier.weight(1f))
                            Text("15日", fontSize = 10.sp, color = colors.textSecondary)
                            Spacer(modifier = Modifier.weight(1f))
                            Text("${dailyBars.size}日", fontSize = 10.sp, color = colors.textSecondary)
                        }
                    }
                }
            }
        }

        item(key = "channels") {
            Surface(
                shape = RoundedCornerShape(colors.cardRadiusDp.dp),
                color = colors.card,
                border = BorderStroke(1.2.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FourPointStar(color = colors.primary, modifier = Modifier.size(11.dp))
                        Text("支付渠道分布", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                    }
                    channelTotals.forEach { (label, sum, tint) ->
                        val ratio = if (totalCents > 0L) sum.toFloat() / totalCents.toFloat() else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = "${MoneyFormat.formatYuanSymbol(sum)} (${(ratio * 100).toInt()}%)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tint
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                                color = tint,
                                trackColor = colors.primarySoft
                            )
                        }
                    }
                }
            }
        }
    }
}
