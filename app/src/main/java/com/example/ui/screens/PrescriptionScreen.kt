package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.HealthAnalytics
import com.example.data.HealthSnapshot
import com.example.data.PrescriptionFileStorage
import com.example.data.PrescriptionRecord
import java.io.File
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DateInputField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.Glossy3DCard
import com.example.ui.components.GlossyPrimaryButton
import com.example.ui.components.SectionHeader3D
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.LocalClinicalColors

@Composable
fun PrescriptionScreen(
    uid: String,
    rxFilesVersion: Long,
    snapshot: HealthSnapshot,
    onAddRx: (String, String, String, String?) -> Unit,
    onUpdateDays: (String, String) -> Unit,
    onToggleReminder: (PrescriptionRecord, Boolean) -> Unit,
    onDeleteRx: (String, String) -> Unit,
    onScanRxFile: (android.net.Uri) -> Unit,
    onAttachRxFile: (String, android.net.Uri) -> Unit,
    onDeleteRxFile: (File) -> Unit,
) {
    val c = LocalClinicalColors.current
    val context = LocalContext.current
    val todayIso = remember { HealthAnalytics.todayIso() }
    var dateIso by remember { mutableStateOf(todayIso) }
    var followUpIso by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<PrescriptionRecord?>(null) }
    var viewingAttachmentsDate by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onScanRxFile) }
    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onScanRxFile) }

    val sortedAsc = remember(snapshot.prescriptions) { snapshot.prescriptions.sortedBy { it.date } }
    val cards = remember(sortedAsc) {
        sortedAsc.mapIndexed { idx, rx -> rx to sortedAsc.getOrNull(idx - 1) }.reversed()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Add / Scan Form
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "Thêm đơn thuốc mới",
                    subtitle = "Cùng ngày sẽ tự gộp (cộng dồn nếu trùng hoạt chất/biệt dược)",
                    icon = Icons.Rounded.Medication,
                    iconTint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlossyPrimaryButton(
                        text = "Quét ảnh đơn",
                        icon = Icons.Rounded.DocumentScanner,
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "rx_scan_photo_button",
                        tintStart = Color(0xFF3B82F6),
                        tintEnd = ClinicalBlue,
                    )
                    OutlinedButton(
                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("PDF đơn")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateInputField("Ngày ký đơn", dateIso, { dateIso = it }, modifier = Modifier.weight(1.3f))
                    OutlinedTextField(
                        value = days,
                        onValueChange = { days = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Số ngày") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.7f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DateInputField(
                        label = "Ngày hẹn tái khám (tùy chọn)",
                        isoDate = followUpIso.ifBlank { dateIso },
                        onIsoDateChange = { followUpIso = it },
                        modifier = Modifier.weight(1f),
                    )
                    if (followUpIso.isNotBlank()) {
                        TextButton(onClick = { followUpIso = "" }) { Text("Xóa") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Thuốc và cách dùng") },
                    placeholder = { Text("1. Irbesartan 150mg\n   Ngày 1 lần, mỗi lần 1 viên sau ăn") },
                    minLines = 4,
                    maxLines = 10,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("rx_text_input"),
                )
                Spacer(Modifier.height(12.dp))
                GlossyPrimaryButton(
                    text = "Lưu đơn thuốc",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        onAddRx(dateIso, text, days, followUpIso.ifBlank { null })
                        text = ""
                        days = ""
                        followUpIso = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "rx_save_button",
                )
            }
        }

        // 2. Prescription Comparison Cards
        if (cards.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Medication,
                    title = "Chưa có đơn thuốc nào",
                    description = "Lưu ít nhất 2 đơn để ứng dụng tự động so sánh thuốc mới, bỏ thuốc, tăng/giảm liều và nhắc lịch tái khám.",
                )
            }
        } else {
            itemsIndexed(cards, key = { _, (rx, _) -> rx.id.ifBlank { rx.date } }) { idx, (rx, prev) ->
                val diffs = remember(rx, prev, snapshot.labRecords, snapshot.bpRecords) {
                    HealthAnalytics.diffPrescription(rx, prev, snapshot.labRecords, snapshot.bpRecords)
                }
                val fileCount = remember(uid, rx.date, rxFilesVersion) {
                    PrescriptionFileStorage.listAttachments(context, uid, rx.date).size
                }
                var daysInput by remember(rx.durationDays) { mutableStateOf(rx.durationDays?.toString().orEmpty()) }

                Glossy3DCard(
                    accentGlow = if (prev != null && diffs.any { it.kind != HealthAnalytics.MedChangeKind.NONE }) ClinicalBlue else null,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Đơn thuốc ngày ${HealthAnalytics.formatVnDate(rx.date)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = if (prev != null) "So sánh với đơn ${HealthAnalytics.formatVnDate(prev.date)}"
                                else "Đơn đầu tiên trong hồ sơ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { viewingAttachmentsDate = rx.date },
                                modifier = Modifier.testTag("rx_view_files_${rx.date}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = "Xem đơn thuốc đã lưu",
                                    tint = ClinicalBlue,
                                )
                            }
                            if (fileCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 6.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(ClinicalBlue),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = fileCount.coerceAtMost(9).toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { pendingDelete = rx }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa đơn", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // Follow-up appointment row: ONLY show for the latest prescription AND if not past due
                    val fuDate = rx.followUpDate
                    if (idx == 0 && !fuDate.isNullOrBlank() && fuDate >= todayIso) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ClinicalBlue.copy(alpha = 0.09f))
                                .border(1.dp, ClinicalBlue.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EventAvailable,
                                contentDescription = null,
                                tint = ClinicalBlue,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hẹn tái khám: ${HealthAnalytics.formatVnDate(fuDate)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = ClinicalBlue,
                                )
                                Text(
                                    text = if (rx.reminderEnabled) "Đang nhắc trước 3 ngày & 1 ngày" else "Nhắc trước 3 ngày & 1 ngày lúc 08:00",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (rx.reminderEnabled) {
                                OutlinedButton(
                                    onClick = { onToggleReminder(rx, false) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.negative),
                                    modifier = Modifier.height(48.dp).testTag("rx_cancel_reminder_${rx.id}"),
                                ) {
                                    Icon(Icons.Rounded.NotificationsOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Hủy")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onToggleReminder(rx, true) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp).testTag("rx_set_reminder_${rx.id}"),
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Nhắc hẹn")
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    if (diffs.isEmpty()) {
                        Text(rx.text, style = MaterialTheme.typography.bodySmall)
                    } else {
                        var indexCounter = 0
                        diffs.forEach { row ->
                            val isRemoved = row.kind == HealthAnalytics.MedChangeKind.REMOVED
                            val prefix = if (isRemoved) "" else "${++indexCounter}. "
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                Text(
                                    text = "$prefix${row.displayName}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isRemoved) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                )
                                if (row.subtitle.isNotBlank()) {
                                    Text(
                                        text = row.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (row.tag.isNotBlank()) {
                                    val tagColor = when (row.kind) {
                                        HealthAnalytics.MedChangeKind.NEW, HealthAnalytics.MedChangeKind.DOSE_UP -> c.negative
                                        HealthAnalytics.MedChangeKind.REMOVED, HealthAnalytics.MedChangeKind.DOSE_DOWN -> c.positive
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(tagColor.copy(alpha = 0.08f))
                                            .border(1.dp, tagColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                            .padding(10.dp),
                                    ) {
                                        Text(
                                            text = row.tag,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontStyle = FontStyle.Italic,
                                            ),
                                            color = tagColor,
                                        )
                                        if (row.reason.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "Phỏng đoán: ${row.reason}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                                color = tagColor.copy(alpha = 0.9f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = daysInput,
                            onValueChange = { daysInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Số ngày uống thuốc") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { onUpdateDays(rx.id, daysInput) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("Cập nhật")
                        }
                    }
                }
            }
        }
    }

    viewingAttachmentsDate?.let { date ->
        val files = remember(uid, date, rxFilesVersion) {
            PrescriptionFileStorage.listAttachments(context, uid, date)
        }
        PrescriptionAttachmentsDialog(
            dateIso = date,
            files = files,
            onAddFile = { uri -> onAttachRxFile(date, uri) },
            onDeleteFile = { file -> onDeleteRxFile(file) },
            onDismiss = { viewingAttachmentsDate = null },
        )
    }

    pendingDelete?.let { rx ->
        ConfirmDeleteDialog(
            title = "Xóa đơn thuốc?",
            message = "Xóa đơn thuốc ngày ${HealthAnalytics.formatVnDate(rx.date)}?",
            onConfirm = {
                onDeleteRx(rx.id, rx.date)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}
