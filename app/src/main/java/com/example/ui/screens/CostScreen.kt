package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.HealthAnalytics
import com.example.data.HealthSnapshot
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.CostDonutChart3D
import com.example.ui.components.DateInputField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.Glossy3DCard
import com.example.ui.components.GlossyPrimaryButton
import com.example.ui.components.SectionHeader3D
import com.example.ui.theme.ClinicalAmber
import com.example.ui.theme.ClinicalGreen
import com.example.ui.theme.ClinicalRed
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalClinicalColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CostScreen(
    snapshot: HealthSnapshot,
    onSaveCostLine: (visitDate: String, categoryIndex: Int, selfPay: String, bhyt: String) -> Unit,
    onDeleteCostVisit: (visitDate: String) -> Unit,
    onSaveVisitDays: (visitDate: String, days: String) -> Unit,
    onScanCostFile: (Uri) -> Unit,
) {
    val c = LocalClinicalColors.current
    var visitDate by remember { mutableStateOf(HealthAnalytics.todayIso()) }
    var catIndex by remember { mutableIntStateOf(3) }
    var catDropdown by remember { mutableStateOf(false) }
    var bhyt by remember { mutableStateOf("") }
    var selfPay by remember { mutableStateOf("") }
    var pendingDeleteVisit by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onScanCostFile) }
    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onScanCostFile) }

    val visits = remember(snapshot.costLines) {
        snapshot.costLines.groupBy { it.visitDate }.entries.sortedByDescending { it.key }
    }
    val visitMeta = remember(snapshot.costVisits) { snapshot.costVisits.associateBy { it.visitDate } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. AI Scan Card
        item {
            Glossy3DCard(accentGlow = ClinicalAmber) {
                SectionHeader3D(
                    title = "Quét bảng kê / phiếu thuốc AI",
                    subtitle = "Lấy Tổng tiền, Quỹ BHYT thanh toán & Người bệnh trả",
                    icon = Icons.Rounded.DocumentScanner,
                    iconTint = ClinicalAmber,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlossyPrimaryButton(
                        text = "Chọn ảnh",
                        icon = Icons.Rounded.DocumentScanner,
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "cost_scan_photo_button",
                        tintStart = Color(0xFFF59E0B),
                        tintEnd = ClinicalAmber,
                    )
                    OutlinedButton(
                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("PDF bảng kê")
                    }
                }
            }
        }

        // 2. Simplified Manual Entry Card (BHYT + Tự trả only)
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "Nhập chi phí KCB",
                    icon = Icons.Rounded.ReceiptLong,
                    iconTint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateInputField("Ngày KCB", visitDate, { visitDate = it }, modifier = Modifier.weight(1.05f))
                    ExposedDropdownMenuBox(
                        expanded = catDropdown,
                        onExpandedChange = { catDropdown = it },
                        modifier = Modifier.weight(1f),
                    ) {
                        OutlinedTextField(
                            value = HealthAnalytics.COST_CATEGORIES[catIndex],
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Đầu mục") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catDropdown) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                        )
                        ExposedDropdownMenu(
                            expanded = catDropdown,
                            onDismissRequest = { catDropdown = false },
                        ) {
                            HealthAnalytics.COST_CATEGORIES.forEachIndexed { idx, label ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        catIndex = idx
                                        catDropdown = false
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bhyt,
                        onValueChange = { bhyt = it.filter(Char::isDigit) },
                        label = { Text("BHYT") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = selfPay,
                        onValueChange = { selfPay = it.filter(Char::isDigit) },
                        label = { Text("Tự trả") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                GlossyPrimaryButton(
                    text = "Lưu khoản chi",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        onSaveCostLine(visitDate, catIndex, selfPay, bhyt)
                        bhyt = ""
                        selfPay = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "cost_save_button",
                )
            }
        }

        // 3. Visit Summary Cards (Categories only, delete button on visit header)
        if (visits.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "Chưa có chi phí KCB",
                    description = "Quét ảnh/PDF bảng kê hoặc nhập tay BHYT và Tự trả theo từng đầu mục.",
                )
            }
        } else {
            items(visits, key = { it.key }) { (date, lines) ->
                val totalBhyt = lines.sumOf { it.bhyt }
                val totalSelf = lines.sumOf { it.selfPay }
                val grandTotal = totalBhyt + totalSelf

                val defaultDays = visitMeta[date]?.days
                    ?: snapshot.prescriptions.filter { it.date == date }.mapNotNull { it.durationDays }.maxOrNull()
                var daysInput by remember(defaultDays) { mutableStateOf(defaultDays?.toString().orEmpty()) }

                Glossy3DCard(accentGlow = MaterialTheme.colorScheme.primary) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Đợt KCB ngày ${HealthAnalytics.formatVnDate(date)}",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { pendingDeleteVisit = date }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Xóa đợt KCB",
                                tint = c.negative,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CostDonutChart3D(bhyt = totalBhyt, selfPay = totalSelf, size = 136.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CostSplitRow("BHYT", totalBhyt, grandTotal, ClinicalGreen)
                            CostSplitRow("Tự trả", totalSelf, grandTotal, ClinicalRed)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    HealthAnalytics.COST_CATEGORIES.forEachIndexed { gi, gLabel ->
                        val catLines = lines.filter { it.categoryIndex == gi }
                        if (catLines.isEmpty()) return@forEachIndexed
                        val catSum = catLines.sumOf { it.grandTotal }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = gLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = HealthAnalytics.formatMoney(catSum),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = daysInput,
                            onValueChange = { daysInput = it.filter(Char::isDigit) },
                            label = { Text("Số ngày thuốc") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { onSaveVisitDays(date, daysInput) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Lưu ngày") }
                    }
                    Spacer(Modifier.height(10.dp))
                    val monthly = if (defaultDays != null && defaultDays > 0) {
                        HealthAnalytics.formatMoney((grandTotal.toDouble() / defaultDays * 30.0).toLong()) + " ($defaultDays ngày)"
                    } else "nhập số ngày uống thuốc"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.negative.copy(alpha = 0.1f))
                            .border(1.dp, c.negative.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "Chi phí KCB / tháng: $monthly",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.negative,
                        )
                    }
                }
            }
        }
    }

    pendingDeleteVisit?.let { date ->
        ConfirmDeleteDialog(
            title = "Xóa đợt KCB?",
            message = "Xóa toàn bộ chi phí đợt KCB ngày ${HealthAnalytics.formatVnDate(date)}?",
            onConfirm = {
                onDeleteCostVisit(date)
                pendingDeleteVisit = null
            },
            onDismiss = { pendingDeleteVisit = null },
        )
    }
}

@Composable
private fun CostSplitRow(label: String, amount: Long, total: Long, color: Color) {
    val pct = if (total > 0L) (amount * 100.0 / total) else 0.0
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${HealthAnalytics.formatMoney(amount)} (${HealthAnalytics.formatDecimal(pct)}%)",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}
