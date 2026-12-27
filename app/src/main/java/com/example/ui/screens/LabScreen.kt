package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PictureAsPdf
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.HealthAnalytics
import com.example.data.HealthSnapshot
import com.example.data.LabRecord
import com.example.ui.components.ChartPoint
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DateInputField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.Glossy3DCard
import com.example.ui.components.GlossyPrimaryButton
import com.example.ui.components.MetricTrendChart3D
import com.example.ui.components.SectionHeader3D
import com.example.ui.components.StatusPill3D
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalClinicalColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabScreen(
    snapshot: HealthSnapshot,
    onSaveLab: (String, String, String, String, String, String) -> Unit,
    onDeleteLab: (String) -> Unit,
    onScanLabFile: (android.net.Uri) -> Unit,
) {
    val c = LocalClinicalColors.current
    val gender = snapshot.profile.gender.ifBlank { "Nam" }
    var dateIso by remember { mutableStateOf(HealthAnalytics.todayIso()) }
    var name by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var refRange by remember { mutableStateOf("") }
    var groupExpanded by remember { mutableStateOf(false) }
    var selectedGroup by remember { mutableStateOf("Sinh hóa") }
    var nameDropdown by remember { mutableStateOf(false) }

    val openedGroups = remember { mutableStateMapOf("Sinh hóa" to true) }
    var expandedMetric by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<LabRecord?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onScanLabFile) }
    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onScanLabFile) }

    val suggestions = remember(snapshot.labRecords) {
        (HealthAnalytics.STANDARD_LAB_REFS.keys + snapshot.labRecords.map { it.name }).distinct()
    }
    val groupedByMetric = remember(snapshot.labRecords) {
        snapshot.labRecords.groupBy { it.name }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. AI Scan Card
        item {
            Glossy3DCard(accentGlow = ClinicalBlue) {
                SectionHeader3D(
                    title = "Quét phiếu xét nghiệm AI",
                    subtitle = "Tự động đọc ảnh chụp hoặc file PDF kết quả",
                    icon = Icons.Rounded.DocumentScanner,
                    iconTint = ClinicalBlue,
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
                        testTag = "lab_scan_photo_button",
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
                        Text("File PDF")
                    }
                }
            }
        }

        // 2. Manual Entry Card
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "Nhập tay một chỉ số",
                    icon = Icons.Rounded.Biotech,
                    iconTint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
                DateInputField("Ngày xét nghiệm", dateIso, { dateIso = it })
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = nameDropdown,
                        onExpandedChange = { nameDropdown = it },
                        modifier = Modifier.weight(1.3f),
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                nameDropdown = true
                                HealthAnalytics.STANDARD_LAB_REFS[HealthAnalytics.canonicalLabName(it)]?.let { ref ->
                                    unit = ref.unit
                                    refRange = ref.refRange
                                    selectedGroup = ref.defaultGroup
                                }
                            },
                            label = { Text("Tên chỉ số") },
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = nameDropdown) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth(),
                        )
                        val filtered = suggestions.filter { name.isBlank() || it.contains(name, ignoreCase = true) }.take(8)
                        if (filtered.isNotEmpty()) {
                            ExposedDropdownMenu(
                                expanded = nameDropdown,
                                onDismissRequest = { nameDropdown = false },
                            ) {
                                filtered.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s) },
                                        onClick = {
                                            name = s
                                            HealthAnalytics.STANDARD_LAB_REFS[s]?.let { ref ->
                                                unit = ref.unit
                                                refRange = ref.refRange
                                                selectedGroup = ref.defaultGroup
                                            }
                                            nameDropdown = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("Kết quả") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.9f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Đơn vị") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = refRange,
                        onValueChange = { refRange = it },
                        label = { Text("BT (vd 3.4-4.5)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = groupExpanded,
                        onExpandedChange = { groupExpanded = it },
                        modifier = Modifier.weight(1f),
                    ) {
                        OutlinedTextField(
                            value = selectedGroup,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Nhóm") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = groupExpanded) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                        )
                        ExposedDropdownMenu(
                            expanded = groupExpanded,
                            onDismissRequest = { groupExpanded = false },
                        ) {
                            HealthAnalytics.LAB_GROUPS.forEach { g ->
                                DropdownMenuItem(
                                    text = { Text(g) },
                                    onClick = {
                                        selectedGroup = g
                                        groupExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    GlossyPrimaryButton(
                        text = "Lưu",
                        icon = Icons.Rounded.Add,
                        onClick = {
                            onSaveLab(dateIso, name, value, unit, refRange, selectedGroup)
                            value = ""
                        },
                        testTag = "lab_save_button",
                    )
                }
            }
        }

        // 2b. Note between manual entry and lab results list
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = ClinicalBlue.copy(alpha = 0.09f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = ClinicalBlue,
                    )
                    Text(
                        text = "Ghi chú: Bảng hiển thị các kết quả xét nghiệm gần nhất, nhấp vào từng kết quả để xem biểu đồ tăng giảm.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // 3. Grouped Lab Results
        if (snapshot.labRecords.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Biotech,
                    title = "Chưa có kết quả xét nghiệm",
                    description = "Quét ảnh hoặc PDF phiếu xét nghiệm bằng AI, hoặc nhập tay chỉ số eGFR, Creatinine, Kali…",
                )
            }
        } else {
            HealthAnalytics.LAB_GROUPS.forEach { groupName ->
                val metrics = groupedByMetric.entries.filter { (_, list) ->
                    HealthAnalytics.inferLabGroup(list.first().name, list.first().groupName) == groupName
                }.sortedBy { it.key }
                if (metrics.isEmpty()) return@forEach

                item(key = "grp_$groupName") {
                    val isOpen = openedGroups[groupName] ?: (groupName == "Sinh hóa")
                    Glossy3DCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { openedGroups[groupName] = !isOpen }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$groupName (${metrics.size})",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                            )
                        }
                        AnimatedVisibility(visible = isOpen) {
                            Column {
                                metrics.forEachIndexed { idx, (metricName, rows) ->
                                    val descRows = rows.sortedByDescending { it.date }
                                    val latest = descRows.first()
                                    val rawRef = latest.refRange.ifBlank { HealthAnalytics.STANDARD_LAB_REFS[metricName]?.refRange.orEmpty() }
                                    val displayRef = HealthAnalytics.resolveGenderRefRange(rawRef, gender)
                                    val displayVal = HealthAnalytics.formatLabValue(latest.name, latest.numericValue, latest.textValue)
                                    val status = HealthAnalytics.labStatus(latest.numericValue, displayVal, rawRef, gender)
                                    val valColor = when (status) {
                                        "cao", "thấp" -> c.negative
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    val isExpanded = expandedMetric == metricName

                                    if (idx > 0) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { expandedMetric = if (isExpanded) null else metricName }
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = (if (isExpanded) "▾ " else "▸ ") + metricName,
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                            Text(
                                                text = "BT ($gender): ${displayRef.ifBlank { "–" }}" +
                                                    if (latest.unit.isNotBlank() && !displayRef.contains(latest.unit)) " ${latest.unit}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = displayVal,
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontFamily = JetBrainsMonoFamily,
                                                        fontWeight = FontWeight.Bold,
                                                    ),
                                                    color = valColor,
                                                )
                                                if (status.isNotEmpty()) {
                                                    Spacer(Modifier.width(6.dp))
                                                    StatusPill3D(status.uppercase(), c.negative)
                                                }
                                            }
                                            Text(
                                                text = HealthAnalytics.formatVnDate(latest.date),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    AnimatedVisibility(visible = isExpanded) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, bottom = 10.dp),
                                        ) {
                                            val pts = rows.sortedBy { it.date }.mapNotNull { r ->
                                                r.numericValue?.let { ChartPoint(HealthAnalytics.formatShortVnDate(r.date), it) }
                                            }
                                            if (pts.size >= 2) {
                                                MetricTrendChart3D(
                                                    points = pts,
                                                    lineColor = MaterialTheme.colorScheme.primary,
                                                    height = 130.dp,
                                                )
                                                Spacer(Modifier.height(8.dp))
                                            }
                                            descRows.forEach { r ->
                                                val rRef = r.refRange.ifBlank { HealthAnalytics.STANDARD_LAB_REFS[r.name]?.refRange.orEmpty() }
                                                val rDisp = HealthAnalytics.formatLabValue(r.name, r.numericValue, r.textValue)
                                                val st = HealthAnalytics.labStatus(r.numericValue, rDisp, rRef, gender)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        HealthAnalytics.formatVnDate(r.date),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Text(
                                                        rDisp,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontFamily = JetBrainsMonoFamily,
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                        color = if (st.isNotEmpty()) c.negative else MaterialTheme.colorScheme.onSurface,
                                                    )
                                                    IconButton(onClick = { pendingDelete = r }) {
                                                        Icon(
                                                            Icons.Rounded.DeleteOutline,
                                                            contentDescription = "Xóa chỉ số",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { rec ->
        ConfirmDeleteDialog(
            title = "Xóa chỉ số xét nghiệm?",
            message = "Xóa ${rec.name} (${rec.textValue}) ngày ${HealthAnalytics.formatVnDate(rec.date)}?",
            onConfirm = {
                onDeleteLab(rec.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}
