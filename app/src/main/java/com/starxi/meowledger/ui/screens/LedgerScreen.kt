package com.starxi.meowledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starxi.meowledger.R
import com.starxi.meowledger.data.CaptureLogEntity
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.RecordSource
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.service.PermissionHealth
import com.starxi.meowledger.ui.components.CaptureLogQuickStrip
import com.starxi.meowledger.ui.components.CategoryVisuals
import com.starxi.meowledger.ui.components.MissingPermissionBanner
import com.starxi.meowledger.ui.components.XiHeroStageCard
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
    permissionHealth: PermissionHealth,
    logs: List<CaptureLogEntity>,
    onShiftMonth: (Int) -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit,
    onUpdateBudget: (String) -> Unit,
    onOpenPermissionGuide: () -> Unit,
    onOpenCaptureLogs: () -> Unit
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
        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 118.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item(key = "perm_banner") {
            MissingPermissionBanner(
                permissionHealth = permissionHealth,
                onOpenGuide = onOpenPermissionGuide
            )
        }

        item(key = "hero_stage") {
            XiHeroStageCard(
                yearMonth = yearMonth,
                expenseCents = totalExpense,
                incomeCents = totalIncome,
                budgetCents = settings.monthlyBudgetCents,
                latestTransaction = monthTxs.firstOrNull(),
                skin = settings.skin,
                animeCompanionMode = settings.animeCompanionMode,
                onShiftMonth = onShiftMonth,
                onClickBudget = { showBudgetDialog = true }
            )
        }

        item(key = "capture_log_strip") {
            CaptureLogQuickStrip(
                logCount = logs.size,
                latestLog = logs.firstOrNull(),
                onOpenLogs = onOpenCaptureLogs
            )
        }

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
                                Icon(Icons.Rounded.Close, contentDescription = "清除", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape((colors.cardRadiusDp - 6).coerceAtLeast(8).dp),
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
                        FourPointStar(color = colors.primary, modifier = Modifier.size(9.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = dayLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (dayIncome > 0L) {
                            Text(
                                text = "收 ${MoneyFormat.formatYuanSymbol(dayIncome)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.income,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        if (dayExpense > 0L) {
                            Text(
                                text = "支 ${MoneyFormat.formatYuanSymbol(dayExpense)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.expense
                            )
                        }
                    }
                }

                items(dayList, key = { it.id }) { tx ->
                    StickerTransactionCard(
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
            title = { Text("✦ 设置月度星能预算（元）", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = budgetInput,
                        onValueChange = { budgetInput = it },
                        prefix = { Text("¥ ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1000", "2000", "3000", "5000").forEach { quick ->
                            FilterChip(
                                selected = budgetInput == quick || budgetInput == "$quick.00",
                                onClick = { budgetInput = quick },
                                label = { Text("¥$quick", fontSize = 11.sp) }
                            )
                        }
                    }
                }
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
private fun StickerTransactionCard(
    tx: TransactionEntity,
    timeText: String,
    onClick: () -> Unit
) {
    val colors = LocalStarXiColors.current
    val isIncome = tx.type == TransactionType.INCOME
    val amountColor = if (isIncome) colors.income else colors.expense
    val accentBarColor = if (isIncome) colors.income else colors.primary
    val rowRadius = (colors.cardRadiusDp - 3).coerceAtLeast(8).dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(rowRadius),
        color = colors.card,
        border = BorderStroke(1.1.dp, colors.cardBorder),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 14.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left vertical starlight accent strip
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    .background(accentBarColor.copy(alpha = 0.78f))
            )

            Spacer(modifier = Modifier.width(10.dp))

            // Sticker category badge
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            if (isIncome) {
                                listOf(colors.incomeSoft, colors.primarySoft)
                            } else {
                                listOf(colors.primarySoft, colors.expenseSoft)
                            }
                        )
                    )
                    .border(
                        1.2.dp,
                        (if (isIncome) colors.income else colors.primary).copy(alpha = 0.30f),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(text = CategoryVisuals.emojiFor(tx.category), fontSize = 18.sp)
            }

            Spacer(modifier = Modifier.width(11.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tx.merchant.ifBlank { tx.category },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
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
                fontWeight = FontWeight.Black,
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
        PaymentChannel.UNIONPAY -> "云闪付" to colors.income
        PaymentChannel.CMB -> "招行" to colors.expense
        PaymentChannel.BANK -> "银行卡" to colors.expense
        else -> "手动" to colors.primary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.15f))
            .padding(horizontal = 6.dp, vertical = 1.5.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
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
        shape = RoundedCornerShape(colors.cardRadiusDp.dp),
        color = colors.card,
        border = BorderStroke(1.2.dp, colors.cardBorder)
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
                modifier = Modifier.height(142.dp)
            )
            Text(
                text = if (isSearching) "没有找到匹配的账单呢 ✨" else "本月账本还是空空的呢 ✨",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = if (isSearching) {
                    "换个关键词或者切回「全部」看看吧"
                } else {
                    "去设置开启通知读取后，微信/支付宝付款时${companionName}就会自动静默记好；也可以点右下角 ＋ 手动记一笔喵"
                },
                fontSize = 12.sp,
                color = colors.textSecondary,
                lineHeight = 18.sp
            )
        }
    }
}
