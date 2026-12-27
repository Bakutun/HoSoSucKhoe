package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.AiState
import com.example.data.HealthAnalytics
import com.example.data.HealthSnapshot
import com.example.ui.components.Glossy3DCard
import com.example.ui.components.GlossyHeroBanner
import com.example.ui.components.GlossyIconBadge
import com.example.ui.components.GlossyPrimaryButton
import com.example.ui.components.SectionHeader3D
import com.example.ui.components.StatusPill3D
import com.example.ui.theme.ClinicalAmber
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.ClinicalPurple
import com.example.ui.theme.ClinicalRed
import com.example.ui.theme.JadeBright
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalClinicalColors
import java.time.LocalDate

private data class KpiSpec(
    val title: String,
    val value: String,
    val unit: String,
    val icon: ImageVector,
    val accent: Color,
    val targetTab: Int,
)

@Composable
fun OverviewScreen(
    snapshot: HealthSnapshot,
    aiSummary: AiState,
    onGenerateAiSummary: () -> Unit,
    onNavigateTab: (Int) -> Unit,
    onOpenProfile: () -> Unit,
) {
    val c = LocalClinicalColors.current
    val gender = snapshot.profile.gender.ifBlank { "Nam" }
    val condition = snapshot.profile.condition.ifBlank { "Bệnh thận mạn" }
    val report = remember(snapshot) { HealthAnalytics.buildOverviewReport(snapshot) }
    val monthlyCost = remember(snapshot.costLines, snapshot.costVisits, snapshot.prescriptions) {
        val visits = snapshot.costLines.groupBy { it.visitDate }
        val latestDate = visits.keys.maxOrNull() ?: return@remember null
        val lines = visits[latestDate].orEmpty()
        val total = lines.sumOf { it.grandTotal }
        val days = snapshot.costVisits.firstOrNull { it.visitDate == latestDate }?.days
            ?: snapshot.prescriptions.filter { it.date == latestDate }.mapNotNull { it.durationDays }.maxOrNull()
        if (days != null && days > 0) (total.toDouble() / days * 30.0).toLong() else null
    }
    val expandedGroups = remember { mutableStateMapOf("Sinh hóa" to true) }

    fun costTile(): KpiSpec = KpiSpec(
        title = "KCB / tháng",
        value = monthlyCost?.let {
            if (it >= 1_000_000L) "${HealthAnalytics.formatDecimal(it / 1_000_000.0, 2)}tr"
            else "${it / 1000}k"
        } ?: "–",
        unit = "quy đổi 30 ngày",
        icon = Icons.Rounded.ReceiptLong,
        accent = ClinicalPurple,
        targetTab = 4,
    )

    val neutralColor = MaterialTheme.colorScheme.onSurfaceVariant

    fun bpTile(): KpiSpec {
        val bpColor = when {
            report.bp7Stat == null -> neutralColor
            report.bp7Stat.avgSys >= 135 || report.bp7Stat.avgDia >= 85 -> c.negative
            report.bp7Stat.avgSys < 95 -> c.warning
            else -> c.positive
        }
        return KpiSpec(
            title = "HA TB 7 ngày",
            value = report.bp7Stat?.let { "${it.avgSys}/${it.avgDia}" } ?: "–/–",
            unit = report.bp7Stat?.avgPulse?.let { "nhịp $it" } ?: "mmHg",
            icon = Icons.Rounded.MonitorHeart,
            accent = bpColor,
            targetTab = 1,
        )
    }

    fun labTile(title: String, metricName: String, defaultUnit: String, icon: ImageVector): KpiSpec {
        val rec = HealthAnalytics.latestLab(snapshot.labRecords, metricName)
        val disp = rec?.let { HealthAnalytics.formatLabValue(it.name, it.numericValue, it.textValue) } ?: "–"
        val rawRef = rec?.refRange.orEmpty().ifBlank { HealthAnalytics.STANDARD_LAB_REFS[metricName]?.refRange.orEmpty() }
        val st = rec?.let { HealthAnalytics.labStatus(it.numericValue, disp, rawRef, gender) }.orEmpty()
        val accent = when {
            rec == null -> ClinicalBlue
            st.isNotEmpty() -> c.negative
            else -> c.positive
        }
        return KpiSpec(
            title = title,
            value = disp,
            unit = rec?.unit?.ifBlank { defaultUnit } ?: defaultUnit,
            icon = icon,
            accent = accent,
            targetTab = 2,
        )
    }

    // Condition-specific top 4 KPI tiles
    val kpis = remember(condition, snapshot, report, monthlyCost, gender, c) {
        when {
            condition.contains("tiểu đường", ignoreCase = true) -> listOf(
                labTile("Đường huyết", "Glucose", "mmol/L", Icons.Rounded.Bloodtype),
                labTile("HbA1c mới nhất", "HbA1c", "%", Icons.Rounded.Biotech),
                bpTile(),
                costTile(),
            )
            condition.contains("gan", ignoreCase = true) -> listOf(
                labTile("Men gan AST", "AST", "U/L", Icons.Rounded.Biotech),
                labTile("Men gan ALT", "ALT", "U/L", Icons.Rounded.Biotech),
                labTile("GGT mới nhất", "GGT", "U/L", Icons.Rounded.HealthAndSafety),
                costTile(),
            )
            condition.contains("gout", ignoreCase = true) -> listOf(
                labTile("Acid uric", "Acid uric", "µmol/L", Icons.Rounded.Biotech),
                labTile("Creatinine", "Creatinine", "µmol/L", Icons.Rounded.WaterDrop),
                bpTile(),
                costTile(),
            )
            condition.contains("huyết áp", ignoreCase = true) || condition.contains("tim", ignoreCase = true) -> {
                val pulseAvg = report.bp7Stat?.avgPulse
                listOf(
                    bpTile(),
                    KpiSpec(
                        title = "Nhịp tim TB",
                        value = pulseAvg?.toString() ?: "–",
                        unit = "lần/phút",
                        icon = Icons.Rounded.Favorite,
                        accent = if (pulseAvg != null && pulseAvg > 100) c.negative else c.positive,
                        targetTab = 1,
                    ),
                    labTile("LDL mỡ máu", "LDL", "mmol/L", Icons.Rounded.Bloodtype),
                    costTile(),
                )
            }
            condition.contains("thận", ignoreCase = true) -> listOf(
                bpTile(),
                labTile("eGFR mới nhất", "eGFR", "mL/ph", Icons.Rounded.WaterDrop),
                labTile("Kali máu", "Kali", "mmol/L", Icons.Rounded.HealthAndSafety),
                costTile(),
            )
            else -> {
                val latestWt = snapshot.weights.maxByOrNull { it.date }?.weightKg ?: snapshot.profile.currentWeightKg
                listOf(
                    bpTile(),
                    KpiSpec(
                        title = "Cân nặng",
                        value = latestWt?.let { HealthAnalytics.formatDecimal(it) } ?: "–",
                        unit = "kg",
                        icon = Icons.Rounded.MonitorWeight,
                        accent = ClinicalBlue,
                        targetTab = 0,
                    ),
                    KpiSpec(
                        title = "Chỉ số lệch chuẩn",
                        value = report.abnormalCount.toString(),
                        unit = "chỉ số cần chú ý",
                        icon = Icons.Rounded.Insights,
                        accent = if (report.abnormalCount > 0) c.warning else c.positive,
                        targetTab = 2,
                    ),
                    costTile(),
                )
            }
        }
    }

    val (badgeTitle, badgeVal) = when {
        condition.contains("thận", ignoreCase = true) -> "Giai đoạn" to (report.ckdStage ?: "–")
        condition.contains("tiểu đường", ignoreCase = true) -> {
            val hba1c = HealthAnalytics.latestLab(snapshot.labRecords, "HbA1c")
            "HbA1c" to (hba1c?.let { "${HealthAnalytics.formatLabValue(it.name, it.numericValue, it.textValue)}%" } ?: "–")
        }
        else -> "Giới tính" to gender
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. 3D Hero Summary Card
        item {
            GlossyHeroBanner {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = snapshot.profile.name.ifBlank { "Hồ sơ của bạn" },
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                        )
                        val age = snapshot.profile.birthYear?.let { "${LocalDate.now().year - it} tuổi" }
                        val bmiTxt = report.bmi?.let { "BMI ${HealthAnalytics.formatDecimal(it)} (${report.bmiLabel})" }
                        val sub = listOfNotNull(gender, age, bmiTxt).joinToString(" • ")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD0F0E9),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                            .clickable(onClick = onOpenProfile)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = badgeTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD0F0E9),
                            )
                            Text(
                                text = badgeVal,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = JadeBright,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "$condition • ${report.bpAdvice}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.92f),
                )
            }
        }

        // 2. Quick Action Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickActionTile(Icons.Rounded.Favorite, "Huyết áp", ClinicalRed, Modifier.weight(1f)) { onNavigateTab(1) }
                QuickActionTile(Icons.Rounded.Biotech, "Xét nghiệm", MaterialTheme.colorScheme.primary, Modifier.weight(1f)) { onNavigateTab(2) }
                QuickActionTile(Icons.Rounded.Medication, "Đơn thuốc", ClinicalBlue, Modifier.weight(1f)) { onNavigateTab(3) }
                QuickActionTile(Icons.Rounded.ReceiptLong, "Chi phí", ClinicalAmber, Modifier.weight(1f)) { onNavigateTab(4) }
            }
        }

        // 3. Dynamic 2x2 Glossy 3D KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Kpi3DTile(kpis[0], Modifier.weight(1f)) {
                        if (kpis[0].title == "Cân nặng") onOpenProfile() else onNavigateTab(kpis[0].targetTab)
                    }
                    Kpi3DTile(kpis[1], Modifier.weight(1f)) {
                        if (kpis[1].title == "Cân nặng") onOpenProfile() else onNavigateTab(kpis[1].targetTab)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Kpi3DTile(kpis[2], Modifier.weight(1f)) {
                        if (kpis[2].title == "Cân nặng") onOpenProfile() else onNavigateTab(kpis[2].targetTab)
                    }
                    Kpi3DTile(kpis[3], Modifier.weight(1f)) {
                        if (kpis[3].title == "Cân nặng") onOpenProfile() else onNavigateTab(kpis[3].targetTab)
                    }
                }
            }
        }

        // 4. Alerts with bolded result values & gender-specific ref ranges
        if (report.generalAlerts.isNotEmpty()) {
            item {
                Glossy3DCard(accentGlow = c.warning) {
                    SectionHeader3D(
                        title = "Chỉ số cần chú ý",
                        subtitle = report.latestLabDate?.let { "XN gần nhất ${HealthAnalytics.formatVnDate(it)}" } ?: "XN gần nhất",
                        icon = Icons.Rounded.Insights,
                        iconTint = c.warning,
                    )
                    Spacer(Modifier.height(10.dp))
                    report.generalAlerts.forEach { alert ->
                        AlertBulletLine(alert, if (alert.isAbnormal) c.negative else c.warning)
                    }
                }
            }
        }

        // 5. Lab Comparison + Prescription Correlation
        item {
            Glossy3DCard {
                SectionHeader3D(
                    title = "So sánh xét nghiệm gần nhất",
                    subtitle = report.latestDateCompared?.let { "Ngày ${HealthAnalytics.formatVnDate(it)} so với lần trước (chuẩn $gender)" }
                        ?: "Cần ít nhất 2 ngày xét nghiệm",
                    icon = Icons.Rounded.Biotech,
                    iconTint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
                if (report.labDiffsByGroup.isEmpty()) {
                    Text(
                        "Nhập thêm kết quả từ ít nhất 2 ngày xét nghiệm khác nhau để tự động so sánh xu hướng tăng/giảm.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    HealthAnalytics.LAB_GROUPS.forEach { grp ->
                        val items = report.labDiffsByGroup[grp] ?: return@forEach
                        val isOpen = expandedGroups[grp] ?: (grp == "Sinh hóa")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { expandedGroups[grp] = !isOpen }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$grp (${items.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AnimatedVisibility(visible = isOpen) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items.forEach { diff ->
                                    val isNeutral = diff.trend == 0
                                    val col = when {
                                        diff.trend > 0 -> c.positive
                                        diff.trend < 0 -> c.negative
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            diff.name,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            "${diff.prevValue} → ${diff.currValue}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = col,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        StatusPill3D(
                                            diff.note,
                                            if (isNeutral) MaterialTheme.colorScheme.onSurface else col,
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Kết hợp với đơn thuốc",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                report.rxCorrelations.forEach { line ->
                    BulletLine(line, MaterialTheme.colorScheme.primary)
                }
            }
        }

        // 6. Personalized Nutrition Advice
        item {
            Glossy3DCard(accentGlow = c.positive) {
                SectionHeader3D(
                    title = report.nutritionTitle,
                    subtitle = "Tham khảo theo $condition & chỉ số hiện tại",
                    icon = Icons.Rounded.Restaurant,
                    iconTint = c.positive,
                )
                Spacer(Modifier.height(10.dp))
                report.nutritionTips.forEach { tip ->
                    BulletLine(tip, c.positive)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Lưu ý: Gợi ý theo quy tắc chung, không thay thế chỉ định bác sĩ.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 7. Optional AI Deep Synthesis Card
        item {
            Glossy3DCard(accentGlow = ClinicalBlue) {
                SectionHeader3D(
                    title = "Phân tích AI tổng hợp",
                    subtitle = "Tóm tắt xu hướng & gợi ý câu hỏi khi tái khám",
                    icon = Icons.Rounded.AutoAwesome,
                    iconTint = ClinicalBlue,
                )
                Spacer(Modifier.height(12.dp))
                when (aiSummary) {
                    is AiState.Idle -> {
                        GlossyPrimaryButton(
                            text = "Phân tích hồ sơ bằng AI",
                            icon = Icons.Rounded.AutoAwesome,
                            onClick = onGenerateAiSummary,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "ai_summary_button",
                            tintStart = Color(0xFF3B82F6),
                            tintEnd = ClinicalBlue,
                        )
                    }
                    is AiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(aiSummary.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    is AiState.Streaming -> {
                        Text(aiSummary.text, style = MaterialTheme.typography.bodyMedium)
                    }
                    is AiState.Success -> {
                        Text(aiSummary.text, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        GlossyPrimaryButton(
                            text = "Phân tích lại",
                            icon = Icons.Rounded.AutoAwesome,
                            onClick = onGenerateAiSummary,
                            tintStart = Color(0xFF3B82F6),
                            tintEnd = ClinicalBlue,
                        )
                    }
                    is AiState.Error -> {
                        Text(aiSummary.message, style = MaterialTheme.typography.bodySmall, color = c.negative)
                        Spacer(Modifier.height(8.dp))
                        GlossyPrimaryButton(
                            text = "Thử lại",
                            onClick = onGenerateAiSummary,
                            tintStart = Color(0xFF3B82F6),
                            tintEnd = ClinicalBlue,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Glossy3DCard(
        modifier = modifier,
        cornerRadius = 18.dp,
        elevation = 6.dp,
        contentPadding = PaddingValues(vertical = 10.dp, horizontal = 4.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlossyIconBadge(icon = icon, tint = tint, size = 34.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Kpi3DTile(
    spec: KpiSpec,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Glossy3DCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        elevation = 9.dp,
        accentGlow = spec.accent,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlossyIconBadge(icon = spec.icon, tint = spec.accent, size = 34.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = spec.title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = spec.value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
            ),
            color = spec.accent,
            maxLines = 1,
        )
        Text(
            text = spec.unit,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun AlertBulletLine(alert: HealthAnalytics.AlertItem, dotColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = buildAnnotatedString {
                append(alert.prefix)
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(alert.highlightValue)
                }
                append(alert.suffix)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun BulletLine(text: String, dotColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
