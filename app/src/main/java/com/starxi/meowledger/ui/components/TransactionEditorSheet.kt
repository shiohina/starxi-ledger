package com.starxi.meowledger.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starxi.meowledger.data.LedgerCategories
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.RecordSource
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.ui.theme.LocalStarXiColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    editingTx: TransactionEntity?,
    prefillTx: TransactionEntity?,
    onDismiss: () -> Unit,
    onRequestVoiceInput: () -> Unit,
    onSave: (TransactionEntity) -> Unit,
    onDelete: ((TransactionEntity) -> Unit)?
) {
    val colors = LocalStarXiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initial = editingTx ?: prefillTx

    var type by remember(initial) { mutableStateOf(initial?.type ?: TransactionType.EXPENSE) }
    var amountText by remember(initial) {
        mutableStateOf(
            if (initial != null && initial.amountCents > 0L) MoneyFormat.formatCents(initial.amountCents) else ""
        )
    }
    var category by remember(initial) {
        mutableStateOf(initial?.category ?: LedgerCategories.listFor(type).first())
    }
    var channel by remember(initial) { mutableStateOf(initial?.channel ?: PaymentChannel.MANUAL) }
    var merchant by remember(initial) { mutableStateOf(initial?.merchant ?: "") }
    var note by remember(initial) { mutableStateOf(initial?.note ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val categories = LedgerCategories.listFor(type)
    LaunchedEffect(type) {
        if (category !in categories) {
            category = categories.first()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingTx != null) "修改账单" else "记一笔",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = onRequestVoiceInput,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "语音速记",
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("语音速记", fontSize = 12.sp, color = colors.primary)
                }
                if (editingTx != null && onDelete != null) {
                    IconButton(onClick = { onDelete(editingTx) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "删除",
                            tint = colors.expense
                        )
                    }
                }
            }

            // Expense / Income toggle
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    TransactionType.EXPENSE to "支出",
                    TransactionType.INCOME to "收入"
                ).forEach { (value, label) ->
                    val selected = type == value
                    val accent = if (value == TransactionType.EXPENSE) colors.expense else colors.income
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { type = value },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
                        border = BorderStroke(1.dp, if (selected) accent else colors.cardBorder)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else colors.textSecondary
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it
                    errorMsg = null
                },
                label = { Text("金额（元）") },
                prefix = { Text("¥ ", fontWeight = FontWeight.Bold) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            // Categories
            Text("分类", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat, fontSize = 12.sp) }
                    )
                }
            }

            // Channel
            Text("渠道", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    PaymentChannel.WECHAT to "微信支付",
                    PaymentChannel.ALIPAY to "支付宝",
                    PaymentChannel.MANUAL to "手动/现金"
                ).forEach { (ch, label) ->
                    FilterChip(
                        selected = channel == ch,
                        onClick = { channel = ch },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("商户 / 对象（可选）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("备注（可选）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            if (errorMsg != null) {
                Text(errorMsg!!, fontSize = 12.sp, color = colors.expense)
            }

            Button(
                onClick = {
                    val cents = MoneyFormat.parseToCents(amountText)
                    if (cents == null || cents <= 0L) {
                        errorMsg = "请输入大于 0 的有效金额（例如 18.50）"
                        return@Button
                    }
                    val now = System.currentTimeMillis()
                    val result = if (editingTx != null) {
                        editingTx.copy(
                            amountCents = cents,
                            type = type,
                            category = category,
                            channel = channel,
                            merchant = merchant.trim(),
                            note = note.trim()
                        )
                    } else {
                        TransactionEntity(
                            amountCents = cents,
                            type = type,
                            category = category,
                            channel = channel,
                            merchant = merchant.trim().ifBlank { category },
                            note = note.trim(),
                            source = prefillTx?.source ?: RecordSource.MANUAL,
                            timestampMillis = now,
                            createdAtMillis = now
                        )
                    }
                    onSave(result)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
            ) {
                Text(
                    text = if (editingTx != null) "保存修改" else "记入账本",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
