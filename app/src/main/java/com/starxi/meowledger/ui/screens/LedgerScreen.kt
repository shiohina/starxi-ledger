package com.starxi.meowledger.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starxi.meowledger.R
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.RecordSource
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.ui.components.XiCompanionCard
import com.starxi.meowledger.ui.theme.FourPointStar
import com.starxi.meowledger.ui.theme.LocalStarXiColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class LedgerFilter(val label: String) {
    ALL("全部"),
    EXPENSE("支出"),
    INCOME("收入"),
    WECHAT("微信"),
    ALIPAY("支付宝")
}

@Composable
fun LedgerScreen(
    yearMonth: Pair<Int, Int>,
    transactions: List<TransactionEntity>,
    settings: LedgerSettings,
    onShiftMonth: (Int) -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit,
    onUpdateBudget: (String) -> Unit
) {
    val colors = LocalStarXiColors.current
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LedgerFilter.ALL) }
    var showBudgetDialog by remember { mutableStateOf(false) }

    val monthTxs = remember(transactions, yearMonth) {
        val cal = Calendar.getInstance()
        transactions.filter { tx ->
            cal.timeInMillis = tx.timestampMillis
            cal.get(Calendar.YEAR) == yearMonth.first && (cal.get(Calendar.MONTH) + 1) == yearMonth.second
        }
    }

    val totalExpense = remember(monthTxs) {
        monthTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
    }
    val totalIncome = remember(monthTxs) {
        monthTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
    }

    val filteredTxs = remember(monthTxs, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        monthTxs.filter { tx ->
            val matchFilter = when (filter) {
                LedgerFilter.ALL -> true
                LedgerFilter.EXPENSE -> tx.type == TransactionType.EXPENSE
                LedgerFilter.INCOME -> tx.type == TransactionType.INCOME
                LedgerFilter.WECHAT -> tx.channel == PaymentChannel.WECHAT
                LedgerFilter.ALIPAY -> tx.channel == PaymentChannel.ALIPAY
            }
            val matchQuery = q.isEmpty() ||
                tx.merchant.lowercase().contains(q) ||
                tx.category.lowercase().contains(q) ||
                tx.note.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    val dayFormat = remember { SimpleDateFormat("MM月dd日 EEEE", Locale.CHINA) }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.CHINA) }
    val grouped = remember(filteredTxs) {
        filteredTxs.groupBy { tx -> dayFormat.format(Date(tx.timestampMillis)) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Month Summary Card
        item(key = "summary") {
            MonthSummaryCard(
                yearMonth = yearMonth,
                expenseCents = totalExpense,
                incomeCents = totalIncome,
                budgetCents = settings.monthlyBudgetCents,
                onShiftMonth = onShiftMonth,
                onClickBudget = { showBudgetDialog = true }
            )
        }

        // Anime Companion Bubble
        if (settings.animeCompanionMode) {
            item(key = "companion") {
                XiCompanionCard(
                    skin = settings.skin,
                    monthExpenseCents = totalExpense,
                    monthBudgetCents = settings.monthlyBudgetCents,
                    latestTransaction = monthTxs.firstOrNull()
                )
            }
        }

        // Search + Filter Chips
        item(key = "search_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜商户、分类或备注…", fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "清除",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LedgerFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        if (filteredTxs.isEmpty()) {
            item(key = "empty") {
                EmptyLedgerCard(
                    isSearching = searchQuery.isNotBlank() || filter != LedgerFilter.ALL,
                    companionName = settings.skin.companionName.ifBlank { "汐" }
                )
            }
        } else {
            grouped.forEach { (dayLabel, dayList) ->
                val dayExpense = dayList.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
                val dayIncome = dayList.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }

                item(key = "day_$dayLabel") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = dayLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (dayIncome > 0L) {
                            Text(
                                text = "收 ${MoneyFormat.formatYuanSymbol(dayIncome)}",
                                fontSize = 11.sp,
                                color = colors.income,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        if (dayExpense > 0L) {
                            Text(
                                text = "支 ${MoneyFormat.formatYuanSymbol(dayExpense)}",
                                fontSize = 11.sp,
                                color = colors.expense
                            )
                        }
                    }
                }

                items(dayList, key = { it.id }) { tx ->
                    TransactionRowCard(
                        tx = tx,
                        timeText = timeFormat.format(Date(tx.timestampMillis)),
                        onClick = { onEditTransaction(tx) }
                    )
                }
            }
        }
    }

    if (showBudgetDialog) {
        var budgetInput by remember { mutableStateOf(MoneyFormat.formatCents(settings.monthlyBudgetCents)) }
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("设置月度预算（元）") },
            text = {
                OutlinedTextField(
                    value = budgetInput,
                    onValueChange = { budgetInput = it },
                    prefix = { Text("¥ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateBudget(budgetInput)
                        showBudgetDialog = false
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun MonthSummaryCard(
    yearMonth: Pair<Int, Int>,
    expenseCents: Long,
    incomeCents: Long,
    budgetCents: Long,
    onShiftMonth: (Int) -> Unit,
    onClickBudget: () -> Unit
) {
    val colors = LocalStarXiColors.current
    val balanceCents = incomeCents - expenseCents
    val rawProgress = if (budgetCents > 0L) (expenseCents.toFloat() / budgetCents.toFloat()).coerceIn(0f, 1f) else 0f
    val animProgress by animateFloatAsState(targetValue = rawProgress, label = "budget_bar")

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 3.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.primary.copy(alpha = if (colors.isDark) 0.34f else 0.16f),
                            colors.card,
                            colors.expense.copy(alpha = if (colors.isDark) 0.16f else 0.08f)
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FourPointStar(color = colors.primary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "星汐账本",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = { onShiftMonth(-1) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "上月", tint = colors.textPrimary)
                    }
                    Text(
                        text = "${yearMonth.first}年${yearMonth.second}月",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    IconButton(onClick = { onShiftMonth(1) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "下月", tint = colors.textPrimary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("本月支出", fontSize = 12.sp, color = colors.textSecondary)
                        Text(
                            text = MoneyFormat.formatYuanSymbol(expenseCents),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.expense
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("本月收入", fontSize = 12.sp, color = colors.textSecondary)
                        Text(
                            text = MoneyFormat.formatYuanSymbol(incomeCents),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.income
                        )
                        Text(
                            text = "结余 ${if (balanceCents >= 0) "+" else "-"}${MoneyFormat.formatYuanSymbol(kotlin.math.abs(balanceCents))}",
                            fontSize = 11.sp,
                            color = colors.textSecondary
                        )
                    }
                }

                // Budget progress bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onClickBudget() }
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (budgetCents > 0L) {
                                val remain = budgetCents - expenseCents
                                if (remain >= 0) "月度预算剩余 ${MoneyFormat.formatYuanSymbol(remain)}"
                                else "已超预算 ${MoneyFormat.formatYuanSymbol(-remain)}"
                            } else {
                                "点击设置月度预算"
                            },
                            fontSize = 11.sp,
                            color = if (budgetCents > 0L && expenseCents >= budgetCents * 85L / 100L) colors.expense else colors.textSecondary
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (budgetCents > 0L) {
                            Text(
                                text = "预算 ${MoneyFormat.formatYuanSymbol(budgetCents)}",
                                fontSize = 11.sp,
                                color = colors.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { animProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = if (rawProgress >= 0.85f) colors.expense else colors.primary,
                        trackColor = colors.primarySoft,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionRowCard(
    tx: TransactionEntity,
    timeText: String,
    onClick: () -> Unit
) {
    val colors = LocalStarXiColors.current
    val isIncome = tx.type == TransactionType.INCOME
    val amountColor = if (isIncome) colors.income else colors.expense
    val badgeBg = if (isIncome) colors.incomeSoft else colors.primarySoft

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tx.category.take(1),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isIncome) colors.income else colors.primary
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tx.merchant.ifBlank { tx.category },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ChannelTag(channel = tx.channel)
                }
                Spacer(modifier = Modifier.height(2.dp))
                val subParts = buildList {
                    add(tx.category)
                    add(timeText)
                    if (tx.source != RecordSource.MANUAL) add(RecordSource.label(tx.source))
                    if (tx.note.isNotBlank() && tx.note != tx.merchant) add(tx.note)
                }
                Text(
                    text = subParts.joinToString(" · "),
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = "${if (isIncome) "+" else "-"}${MoneyFormat.formatYuanSymbol(tx.amountCents)}",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = amountColor
            )
        }
    }
}

@Composable
private fun ChannelTag(channel: String) {
    val colors = LocalStarXiColors.current
    val (label, tint) = when (channel) {
        PaymentChannel.WECHAT -> "微信" to colors.wechat
        PaymentChannel.ALIPAY -> "支付宝" to colors.alipay
        else -> "手动" to colors.textSecondary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = tint
        )
    }
}

@Composable
private fun EmptyLedgerCard(
    isSearching: Boolean,
    companionName: String
) {
    val colors = LocalStarXiColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 26.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.xi_empty_state),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(148.dp)
            )
            Text(
                text = if (isSearching) "没有找到符合条件的账单喔" else "本月账本还是空空的呢 ✨",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = if (isSearching) {
                    "换个关键词或者切回「全部」看看吧"
                } else {
                    "去设置开启通知监听后，微信/支付宝付款时${companionName}就会自动帮你记下；也可以点右下角手动或语音记一笔喵"
                },
                fontSize = 12.sp,
                color = colors.textSecondary,
                lineHeight = 18.sp
            )
        }
    }
}
