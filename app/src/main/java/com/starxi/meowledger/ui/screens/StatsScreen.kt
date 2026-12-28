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
import androidx.compose.foundation.shape.CircleShape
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
            Color(0xFF56C2C9),
            Color(0xFFB388FF),
            Color(0xFFFFA07A),
            Color(0xFF69C789),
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
        listOf(
            Triple("微信支付", periodTxs.filter { it.channel == PaymentChannel.WECHAT }.sumOf { it.amountCents }, colors.wechat),
            Triple("支付宝", periodTxs.filter { it.channel == PaymentChannel.ALIPAY }.sumOf { it.amountCents }, colors.alipay),
            Triple("手动/语音", periodTxs.filter { it.channel == PaymentChannel.MANUAL }.sumOf { it.amountCents }, colors.primary)
        )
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "controls") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("账单统计", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(onClick = { onShiftMonth(if (byYear) -12 else -1) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一周期")
                        }
                        Text(
                            text = if (byYear) "${yearMonth.first}年" else "${yearMonth.first}年${yearMonth.second}月",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        IconButton(onClick = { onShiftMonth(if (byYear) 12 else 1) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "下一周期")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !byYear, onClick = { byYear = false; selectedSliceIndex = -1 }, label = { Text("按月") })
                        FilterChip(selected = byYear, onClick = { byYear = true; selectedSliceIndex = -1 }, label = { Text("按年") })
                        Spacer(modifier = Modifier.width(8.dp))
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

        // Donut Chart Card
        item(key = "donut") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val activeSlice = slices.getOrNull(selectedSliceIndex)
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(196.dp)) {
                        Canvas(modifier = Modifier.size(180.dp)) {
                            val strokeWidth = 28.dp.toPx()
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
                                    val width = if (idx == selectedSliceIndex) strokeWidth * 1.18f else strokeWidth
                                    drawArc(
                                        color = slice.color,
                                        startAngle = start,
                                        sweepAngle = (sweep - 1.2f).coerceAtLeast(1f),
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
                                text = activeSlice?.category ?: if (targetType == TransactionType.EXPENSE) "总支出" else "总收入",
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                            Text(
                                text = MoneyFormat.formatYuanSymbol(activeSlice?.totalCents ?: totalCents),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                            if (activeSlice != null) {
                                Text(
                                    text = "${(activeSlice.ratio * 100).toInt()}% · ${activeSlice.count}笔",
                                    fontSize = 11.sp,
                                    color = activeSlice.color,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Text(
                                    text = "共 ${periodTxs.size} 笔",
                                    fontSize = 11.sp,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    if (slices.isEmpty()) {
                        Text("当前周期暂无记录", fontSize = 13.sp, color = colors.textSecondary)
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            slices.forEachIndexed { idx, slice ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selectedSliceIndex == idx) colors.primarySoft else Color.Transparent)
                                        .clickable {
                                            selectedSliceIndex = if (selectedSliceIndex == idx) -1 else idx
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(slice.color)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = "${slice.category}（${slice.count}笔）",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textPrimary
                                            )
                                            Spacer(modifier = Modifier.weight(1f))
                                            Text(
                                                text = "${MoneyFormat.formatYuanSymbol(slice.totalCents)} · ${(slice.ratio * 100).toInt()}%",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        LinearProgressIndicator(
                                            progress = { slice.ratio },
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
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

        // Daily sparkline (monthly view)
        if (!byYear && dailyBars.isNotEmpty()) {
            item(key = "daily") {
                val maxVal = (dailyBars.maxOrNull() ?: 0L).coerceAtLeast(1L)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "本月每日走势",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().height(84.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            dailyBars.forEach { cents ->
                                val ratio = (cents.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 1f)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((76 * if (cents == 0L) 0.05f else ratio).dp)
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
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

        // Channel breakdown
        item(key = "channels") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("支付渠道占比", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    channelTotals.forEach { (label, sum, tint) ->
                        val ratio = if (totalCents > 0L) sum.toFloat() / totalCents.toFloat() else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(label, fontSize = 13.sp, color = colors.textPrimary)
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = "${MoneyFormat.formatYuanSymbol(sum)} (${(ratio * 100).toInt()}%)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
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
