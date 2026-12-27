package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.HealthAnalytics
import com.example.data.ScannedCostBatch
import com.example.data.ScannedCostItem
import com.example.data.ScannedLabBatch
import com.example.data.ScannedLabItem
import com.example.data.ScannedPrescription
import com.example.ui.components.DateInputField
import com.example.ui.components.GlossyPrimaryButton
import com.example.ui.components.StatusPill3D
import com.example.ui.theme.ClinicalGreen
import com.example.ui.theme.ClinicalRed

@Composable
fun LabScanPreviewDialog(
    batch: ScannedLabBatch,
    onConfirm: (String, List<ScannedLabItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    var sampleDate by remember(batch) { mutableStateOf(batch.sampleDate) }
    val items = remember(batch) { mutableStateListOf<ScannedLabItem>().apply { addAll(batch.items) } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp,
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Xác nhận kết quả xét nghiệm", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "AI đọc được ${items.size} chỉ số. Kiểm tra trước khi lưu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                DateInputField("Ngày xét nghiệm", sampleDate, { sampleDate = it })
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(items) { idx, item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = item.selected,
                                    onCheckedChange = { items[idx] = item.copy(selected = it) },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${item.name} (${item.groupName})",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        "${item.unit.ifBlank { "–" }} • BT: ${item.refRange.ifBlank { "–" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                OutlinedTextField(
                                    value = item.valueText,
                                    onValueChange = { items[idx] = item.copy(valueText = it) },
                                    singleLine = true,
                                    modifier = Modifier.width(100.dp),
                                    shape = RoundedCornerShape(12.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Hủy") }
                    Spacer(Modifier.width(8.dp))
                    GlossyPrimaryButton(
                        text = "Lưu ${items.count { it.selected }} chỉ số",
                        onClick = { onConfirm(sampleDate, items.toList()) },
                    )
                }
            }
        }
    }
}

@Composable
fun CostScanPreviewDialog(
    batch: ScannedCostBatch,
    onConfirm: (String, List<ScannedCostItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    var visitDate by remember(batch) { mutableStateOf(batch.visitDate) }
    val items = remember(batch) { mutableStateListOf<ScannedCostItem>().apply { addAll(batch.items) } }
    val sumBhyt = items.filter { it.selected }.sumOf { it.bhyt }
    val sumSelf = items.filter { it.selected }.sumOf { it.selfPay }
    val sumSelected = sumBhyt + sumSelf
    val mismatch = batch.totalCost != null && kotlin.math.abs(batch.totalCost - sumSelected) > 5L

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp,
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    if (batch.isPharmacyReceipt) "Hóa đơn mua thuốc đã quét" else "Bảng kê KCB đã quét",
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tổng KCB: ${HealthAnalytics.formatMoney(sumSelected)} • " +
                        "BHYT: ${HealthAnalytics.formatMoney(sumBhyt)} • " +
                        "Tự trả: ${HealthAnalytics.formatMoney(sumSelf)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = ClinicalGreen,
                )
                if (mismatch) {
                    Spacer(Modifier.height(6.dp))
                    StatusPill3D(
                        "Tổng cuối bảng kê: ${HealthAnalytics.formatMoney(batch.totalCost!!)} — kiểm tra lại",
                        ClinicalRed,
                    )
                }
                Spacer(Modifier.height(10.dp))
                DateInputField("Tính vào ngày KCB", visitDate, { visitDate = it })
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(items) { idx, item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = item.selected,
                                    onCheckedChange = { items[idx] = item.copy(selected = it) },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "BHYT ${HealthAnalytics.formatMoney(item.bhyt)} • Tự trả ${HealthAnalytics.formatMoney(item.selfPay)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    HealthAnalytics.formatMoney(item.total),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Hủy") }
                    Spacer(Modifier.width(8.dp))
                    GlossyPrimaryButton(
                        text = "Lưu ${items.count { it.selected }} khoản",
                        onClick = { onConfirm(visitDate, items.toList()) },
                    )
                }
            }
        }
    }
}

@Composable
fun RxScanPreviewDialog(
    scan: ScannedPrescription,
    existingDates: Set<String> = emptySet(),
    onConfirm: (String, String, String?, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var dateIso by remember(scan) { mutableStateOf(scan.date) }
    var days by remember(scan) { mutableStateOf(scan.durationDays?.toString().orEmpty()) }
    var followUpDate by remember(scan) { mutableStateOf(scan.followUpDate.orEmpty()) }
    var text by remember(scan) { mutableStateOf(scan.text) }
    val willMerge = dateIso in existingDates

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp,
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Xác nhận đơn thuốc đã quét", style = MaterialTheme.typography.titleLarge)
                if (willMerge) {
                    Spacer(Modifier.height(6.dp))
                    StatusPill3D(
                        "Đã có đơn ngày ${HealthAnalytics.formatVnDate(dateIso)} — lưu sẽ gộp & cộng dồn thuốc trùng",
                        ClinicalGreen,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateInputField("Ngày ký đơn", dateIso, { dateIso = it }, modifier = Modifier.weight(1.3f))
                    OutlinedTextField(
                        value = days,
                        onValueChange = { days = it.filter { c -> c.isDigit() } },
                        label = { Text("Số ngày") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(0.7f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DateInputField(
                        label = "Ngày hẹn tái khám (tùy chọn)",
                        isoDate = followUpDate.ifBlank { dateIso },
                        onIsoDateChange = { followUpDate = it },
                        modifier = Modifier.weight(1f),
                    )
                    if (followUpDate.isNotBlank()) {
                        TextButton(onClick = { followUpDate = "" }) { Text("Xóa") }
                    }
                }
                if (followUpDate.isBlank()) {
                    Text(
                        "Không phát hiện ngày hẹn tái khám trên đơn (chọn ngày phía trên nếu có).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Thuốc và cách dùng") },
                    minLines = 5,
                    maxLines = 11,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Hủy") }
                    Spacer(Modifier.width(8.dp))
                    GlossyPrimaryButton(
                        text = "Lưu đơn thuốc",
                        onClick = { onConfirm(dateIso, days, followUpDate.ifBlank { null }, text) },
                    )
                }
            }
        }
    }
}
