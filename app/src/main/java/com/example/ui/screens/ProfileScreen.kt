package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.AppThemeMode
import com.example.data.HealthAnalytics
import com.example.data.HealthSnapshot
import com.example.data.WeightRecord
import com.example.ui.components.ChartPoint
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DateInputField
import com.example.ui.components.Glossy3DCard
import com.example.ui.components.GlossyPrimaryButton
import com.example.ui.components.MetricTrendChart3D
import com.example.ui.components.SectionHeader3D
import com.example.ui.components.StatusPill3D
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.JadePrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalClinicalColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    snapshot: HealthSnapshot,
    userEmail: String?,
    avatarFile: File?,
    avatarVersion: Long,
    themeMode: AppThemeMode,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSaveProfile: (String, String, String, String, String) -> Unit,
    onPickAvatar: (Uri) -> Unit,
    onSaveWeight: (String, String) -> Unit,
    onDeleteWeight: (String) -> Unit,
    onExportJson: () -> String,
    onRestoreJson: (String) -> Unit,
    onSignOut: () -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val c = LocalClinicalColors.current

    var name by remember(snapshot.profile.name) { mutableStateOf(snapshot.profile.name) }
    var birthYear by remember(snapshot.profile.birthYear) { mutableStateOf(snapshot.profile.birthYear?.toString().orEmpty()) }
    var gender by remember(snapshot.profile.gender) { mutableStateOf(snapshot.profile.gender.ifBlank { "Nam" }) }
    var condition by remember(snapshot.profile.condition) {
        mutableStateOf(snapshot.profile.condition.ifBlank { "Bệnh thận mạn" })
    }
    var condDropdown by remember { mutableStateOf(false) }
    var height by remember(snapshot.profile.heightCm) {
        mutableStateOf(snapshot.profile.heightCm?.let { HealthAnalytics.formatDecimal(it) }.orEmpty())
    }

    var wDate by remember { mutableStateOf(HealthAnalytics.todayIso()) }
    var wVal by remember { mutableStateOf("") }
    var backupJson by remember { mutableStateOf("") }
    var pendingDeleteWt by remember { mutableStateOf<WeightRecord?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onPickAvatar) }

    val report = remember(snapshot) { HealthAnalytics.buildOverviewReport(snapshot) }
    val wtPoints = remember(snapshot.weights) {
        snapshot.weights.sortedBy { it.date }.map { ChartPoint(HealthAnalytics.formatShortVnDate(it.date), it.weightKg) }
    }
    val wtDesc = remember(snapshot.weights) { snapshot.weights.sortedByDescending { it.date } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
                }
                Text("Hồ sơ & Cài đặt", style = MaterialTheme.typography.headlineSmall)
            }
        }

        // 1. Personal Info + Avatar + Gender + Condition
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "Thông tin cá nhân",
                    subtitle = userEmail ?: "Tài khoản Google",
                    icon = Icons.Rounded.Person,
                    iconTint = MaterialTheme.colorScheme.primary,
                    trailing = report.bmi?.let {
                        {
                            StatusPill3D("BMI ${HealthAnalytics.formatDecimal(it)}", c.positive)
                        }
                    },
                )
                Spacer(Modifier.height(14.dp))

                // Avatar Picker Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .testTag("avatar_picker_button")
                            .clickable {
                                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(JadePrimary.copy(alpha = 0.14f))
                                .border(2.dp, JadePrimary.copy(alpha = 0.55f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (avatarFile != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(avatarFile)
                                        .memoryCacheKey("avatar_$avatarVersion")
                                        .diskCacheKey("avatar_$avatarVersion")
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Ảnh đại diện",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Person,
                                    contentDescription = "Chọn ảnh đại diện",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Ảnh đại diện",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Chạm vào vòng tròn để chọn ảnh từ máy",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Họ và tên") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))

                // Gender selection (Nam / Nữ)
                Text(
                    text = "Giới tính (để đối chiếu đúng chuẩn xét nghiệm)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("Nam", "Nữ").forEach { g ->
                        FilterChip(
                            selected = gender == g,
                            onClick = { gender = g },
                            label = { Text(g, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.height(48.dp).testTag("gender_chip_$g"),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                // Chronic condition dropdown / editable field
                ExposedDropdownMenuBox(
                    expanded = condDropdown,
                    onExpandedChange = { condDropdown = it },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = condition,
                        onValueChange = { condition = it },
                        label = { Text("Bệnh lý theo dõi") },
                        singleLine = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = condDropdown) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryEditable)
                            .fillMaxWidth()
                            .testTag("condition_input"),
                    )
                    ExposedDropdownMenu(
                        expanded = condDropdown,
                        onDismissRequest = { condDropdown = false },
                    ) {
                        HealthAnalytics.CHRONIC_CONDITIONS.forEach { preset ->
                            DropdownMenuItem(
                                text = { Text(preset) },
                                onClick = {
                                    condition = preset
                                    condDropdown = false
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Màn hình chính sẽ tự động hiển thị 4 chỉ số quan trọng nhất phù hợp với bệnh lý đã chọn.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = birthYear,
                        onValueChange = { birthYear = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Năm sinh") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = height,
                        onValueChange = { height = it },
                        label = { Text("Chiều cao (cm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                GlossyPrimaryButton(
                    text = "Lưu hồ sơ",
                    icon = Icons.Rounded.Save,
                    onClick = { onSaveProfile(name, birthYear, gender, condition, height) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "profile_save_button",
                )
            }
        }

        // 2. Weight Tracker
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "Theo dõi cân nặng",
                    subtitle = snapshot.weights.maxByOrNull { it.date }?.let { "Mới nhất: ${HealthAnalytics.formatDecimal(it.weightKg)} kg" }
                        ?: "Chưa có dữ liệu",
                    icon = Icons.Rounded.MonitorWeight,
                    iconTint = ClinicalBlue,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateInputField("Ngày cân", wDate, { wDate = it }, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(
                        value = wVal,
                        onValueChange = { wVal = it },
                        label = { Text("kg") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.8f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                GlossyPrimaryButton(
                    text = "Lưu cân nặng",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        onSaveWeight(wDate, wVal)
                        wVal = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (wtPoints.size >= 2) {
                    Spacer(Modifier.height(14.dp))
                    MetricTrendChart3D(points = wtPoints, lineColor = ClinicalBlue, height = 140.dp)
                }
            }
        }

        if (wtDesc.isNotEmpty()) {
            items(wtDesc.take(15), key = { it.id.ifBlank { it.date } }) { rec ->
                Glossy3DCard(
                    cornerRadius = 16.dp,
                    elevation = 4.dp,
                    contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            HealthAnalytics.formatVnDate(rec.date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${HealthAnalytics.formatDecimal(rec.weightKg)} kg",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        IconButton(onClick = { pendingDeleteWt = rec }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa cân nặng", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // 3. Theme Mode
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "Giao diện",
                    icon = Icons.Rounded.Palette,
                    iconTint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }
        }

        // 4. Backup & Restore JSON (100% compatible with HTML hssk1)
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "Sao lưu & Khôi phục JSON",
                    subtitle = "Tương thích trực tiếp dữ liệu từ file HTML gốc",
                    icon = Icons.Rounded.Backup,
                    iconTint = ClinicalBlue,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val json = onExportJson()
                            backupJson = json
                            clipboard.setText(AnnotatedString(json))
                            onNotify("Đã xuất & sao chép bản sao lưu JSON vào bộ nhớ tạm.")
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Xuất JSON")
                    }
                    GlossyPrimaryButton(
                        text = "Khôi phục",
                        icon = Icons.Rounded.Restore,
                        onClick = { onRestoreJson(backupJson) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = backupJson,
                    onValueChange = { backupJson = it },
                    label = { Text("Dán nội dung JSON để khôi phục") },
                    minLines = 3,
                    maxLines = 8,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 5. Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.negative),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Đăng xuất tài khoản Google", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    pendingDeleteWt?.let { wt ->
        ConfirmDeleteDialog(
            title = "Xóa cân nặng?",
            message = "Xóa ghi nhận ${HealthAnalytics.formatDecimal(wt.weightKg)} kg ngày ${HealthAnalytics.formatVnDate(wt.date)}?",
            onConfirm = {
                onDeleteWeight(wt.id)
                pendingDeleteWt = null
            },
            onDismiss = { pendingDeleteWt = null },
        )
    }
}
