package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BpRecord
import com.example.data.HealthAnalytics
import com.example.data.HealthSnapshot
import com.example.ui.components.BpChart3D
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DateInputField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.Glossy3DCard
import com.example.ui.components.GlossyPrimaryButton
import com.example.ui.components.SectionHeader3D
import com.example.ui.components.StatusPill3D
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.ClinicalRed
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalClinicalColors

@Composable
fun BloodPressureScreen(
    snapshot: HealthSnapshot,
    onAddBp: (String, String, String, String, String) -> Unit,
    onDeleteBp: (String) -> Unit,
    onImportOmron: (android.net.Uri) -> Unit,
    onNotify: (String) -> Unit,
) {
    val c = LocalClinicalColors.current
    val clipboard = LocalClipboardManager.current

    var dateIso by remember { mutableStateOf(HealthAnalytics.todayIso()) }
    var period by remember { mutableStateOf("Sáng") }
    var sys by remember { mutableStateOf("") }
    var dia by remember { mutableStateOf("") }
    var pulse by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<BpRecord?>(null) }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportOmron) }

    val report = remember(snapshot.bpRecords, snapshot.prescriptions) {
        HealthAnalytics.computeBpReport(snapshot.bpRecords, snapshot.prescriptions)
    }
    val sortedDesc = remember(snapshot.bpRecords) {
        snapshot.bpRecords.sortedByDescending { it.date + it.timeLabel }.take(80)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Entry Form
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "Ghi nhận huyết áp",
                    subtitle = "Nhập tay hoặc tải file CSV Omron",
                    icon = Icons.Rounded.Favorite,
                    iconTint = ClinicalRed,
                )
                Spacer(Modifier.height(12.dp))
                DateInputField("Ngày đo", dateIso, { dateIso = it })
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = period == "Sáng",
                        onClick = { period = "Sáng" },
                        label = { Text("Sáng") },
                    )
                    FilterChip(
                        selected = period == "Tối",
                        onClick = { period = "Tối" },
                        label = { Text("Chiều/Tối") },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sys,
                        onValueChange = { sys = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Tâm thu") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("bp_sys_input"),
                    )
                    OutlinedTextField(
                        value = dia,
                        onValueChange = { dia = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Tâm trương") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("bp_dia_input"),
                    )
                    OutlinedTextField(
                        value = pulse,
                        onValueChange = { pulse = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Nhịp") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.9f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlossyPrimaryButton(
                        text = "Lưu số đo",
                        icon = Icons.Rounded.Add,
                        onClick = {
                            onAddBp(dateIso, period, sys, dia, pulse)
                            sys = ""
                            dia = ""
                            pulse = ""
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "bp_save_button",
                    )
                    OutlinedButton(
                        onClick = { csvLauncher.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel")) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Omron CSV")
                    }
                }
            }
        }

        // 2. 3D Chart
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "Biểu đồ 30 lần đo gần nhất",
                    subtitle = "Vạch đứt: 135 mmHg (ngưỡng cao) • 120 mmHg (tối ưu)",
                    icon = Icons.Rounded.MonitorHeart,
                    iconTint = ClinicalBlue,
                )
                Spacer(Modifier.height(12.dp))
                BpChart3D(records = snapshot.bpRecords)
            }
        }

        // 3. Detailed BP Report with bolded, scannable metrics
        if (snapshot.bpRecords.isNotEmpty()) {
            item {
                Glossy3DCard(accentGlow = MaterialTheme.colorScheme.primary) {
                    Text(
                        "Báo cáo huyết áp",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Spacer(Modifier.height(10.dp))
                    BpReportStatBox(
                        title = "Trung bình 30 ngày gần nhất",
                        stat = report.last30Days,
                        accent = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(8.dp))
                    BpReportStatBox(
                        title = "Giữa 2 đơn thuốc gần nhất",
                        stat = if (snapshot.prescriptions.size >= 2) report.betweenLastTwoRx else null,
                        emptyText = if (snapshot.prescriptions.size >= 2) "Chưa có số đo" else "Cần lưu ít nhất 2 đơn thuốc.",
                        accent = ClinicalBlue,
                    )
                    if (report.perRxPeriods.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Theo từng đơn thuốc",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            report.perRxPeriods.forEach { p ->
                                BpReportStatBox(
                                    title = p.label,
                                    stat = p.stat,
                                    deltaSys = p.deltaSys,
                                    deltaDia = p.deltaDia,
                                    accent = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    if (report.bullets.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Tình trạng hiện tại",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(4.dp))
                        report.bullets.forEach { b ->
                            BpBulletHighlighted(
                                text = b,
                                dotColor = ClinicalRed,
                                highlightColor = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(HealthAnalytics.formatBpTsv(snapshot.bpRecords)))
                            onNotify("Đã sao chép bảng huyết áp để dán vào Excel.")
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Sao chép bảng (Excel)")
                    }
                }
            }
        }

        // 4. History List
        if (sortedDesc.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.MonitorHeart,
                    title = "Chưa có lịch sử huyết áp",
                    description = "Hãy ghi nhận lần đo đầu tiên ở biểu mẫu phía trên hoặc nhập file CSV từ máy Omron.",
                )
            }
        } else {
            item {
                Text(
                    "Lịch sử đo (${snapshot.bpRecords.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            items(sortedDesc, key = { it.id.ifBlank { "${it.date}_${it.timeLabel}_${it.systolic}" } }) { rec ->
                val badge = when {
                    rec.systolic >= 135 || rec.diastolic >= 85 -> "Cao" to c.negative
                    rec.systolic < 95 || rec.diastolic < 60 -> "Thấp" to c.warning
                    rec.systolic < 120 && rec.diastolic < 80 -> "Tối ưu" to c.positive
                    else -> "Ổn" to ClinicalBlue
                }
                Glossy3DCard(
                    cornerRadius = 18.dp,
                    elevation = 5.dp,
                    contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${rec.systolic}/${rec.diastolic} mmHg",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = badge.second,
                            )
                            Text(
                                "${HealthAnalytics.formatVnDate(rec.date)} • ${rec.timeLabel}" +
                                    (rec.pulse?.let { " • Nhịp $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusPill3D(badge.first, badge.second)
                        IconButton(onClick = { pendingDelete = rec }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Xóa số đo",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { rec ->
        ConfirmDeleteDialog(
            title = "Xóa số đo huyết áp?",
            message = "Xóa kết quả ${rec.systolic}/${rec.diastolic} ngày ${HealthAnalytics.formatVnDate(rec.date)}?",
            onConfirm = {
                onDeleteBp(rec.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

private val bpMetricHighlightRegex = Regex(
    "(?:\\d{2,3}/\\d{2,3}(?:\\s*mmHg)?|nhịp\\s*[<>≥≤]?\\s*\\d{2,3}(?:\\s*bpm)?|Δ\\s*[+-]?\\d+/[+-]?\\d+|\\d+/\\d+\\s*lần)"
)

@Composable
private fun BpReportStatBox(
    title: String,
    stat: HealthAnalytics.BpStat?,
    accent: Color,
    emptyText: String = "Chưa có số đo",
    deltaSys: Int? = null,
    deltaDia: Int? = null,
) {
    val c = LocalClinicalColors.current
    val bpColor = when {
        stat == null -> MaterialTheme.colorScheme.onSurfaceVariant
        stat.avgSys >= 135 || stat.avgDia >= 85 -> c.negative
        stat.avgSys < 95 || stat.avgDia < 60 -> c.warning
        stat.avgSys < 120 && stat.avgDia < 80 -> c.positive
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.06f))
            .border(1.dp, accent.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(3.dp))
        if (stat == null) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${stat.avgSys}/${stat.avgDia} mmHg",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = bpColor,
                )
                Text(
                    text = "Nhịp ${stat.avgPulse?.toString() ?: "–"}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = ClinicalBlue,
                )
                if (deltaSys != null && deltaDia != null) {
                    val dColor = if (deltaSys > 0 || deltaDia > 0) c.negative else if (deltaSys < 0 || deltaDia < 0) c.positive else MaterialTheme.colorScheme.onSurfaceVariant
                    val signS = if (deltaSys > 0) "+" else ""
                    val signD = if (deltaDia > 0) "+" else ""
                    Text(
                        text = "(Δ $signS$deltaSys/$signD$deltaDia)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = dColor,
                    )
                }
            }
            Text(
                text = "${stat.count} lần đo • ${HealthAnalytics.formatShortVnDate(stat.fromDate)}–${HealthAnalytics.formatShortVnDate(stat.toDate)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BpBulletHighlighted(
    text: String,
    dotColor: Color,
    highlightColor: Color,
) {
    val annotated = remember(text, highlightColor) {
        buildAnnotatedString {
            var cursor = 0
            bpMetricHighlightRegex.findAll(text).forEach { m ->
                if (m.range.first > cursor) {
                    append(text.substring(cursor, m.range.first))
                }
                pushStyle(
                    SpanStyle(
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = JetBrainsMonoFamily,
                        color = highlightColor,
                    )
                )
                append(m.value)
                pop()
                cursor = m.range.last + 1
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "•",
            color = dotColor,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(end = 6.dp),
        )
        Text(
            text = annotated,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
