package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.HealthAnalytics
import com.example.data.PrescriptionRecord
import com.example.ui.components.StatusPill3D
import com.example.ui.theme.ClinicalAmber
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.LocalClinicalColors
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun FollowUpAppointmentsDialog(
    prescriptions: List<PrescriptionRecord>,
    onToggleReminder: (PrescriptionRecord, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalClinicalColors.current
    val today = LocalDate.now()
    val todayIso = today.toString()
    val latestRx = prescriptions.maxByOrNull { it.date }
    val appointments = listOfNotNull(
        latestRx?.takeIf { !it.followUpDate.isNullOrBlank() && it.followUpDate >= todayIso }
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.EventAvailable,
                        contentDescription = null,
                        tint = ClinicalBlue,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Lịch hẹn tái khám", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Nhắc trước 3 ngày và 1 ngày lúc 08:00",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))

                if (appointments.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Chưa có lịch hẹn tái khám nào. Hãy quét hoặc nhập đơn thuốc có ghi ngày hẹn tái khám ở tab Đơn thuốc.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(appointments, key = { it.id.ifBlank { it.date + it.followUpDate } }) { rx ->
                            val fuIso = rx.followUpDate.orEmpty()
                            val fuDate = runCatching { LocalDate.parse(fuIso) }.getOrNull()
                            val daysLeft = fuDate?.let { ChronoUnit.DAYS.between(today, it) }
                            val countdownLabel = when {
                                daysLeft == null -> ""
                                daysLeft < 0 -> "Đã qua ${-daysLeft} ngày"
                                daysLeft == 0L -> "Hôm nay"
                                else -> "Còn $daysLeft ngày"
                            }
                            val pillColor = when {
                                daysLeft == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                daysLeft < 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                                daysLeft <= 3 -> ClinicalAmber
                                else -> ClinicalBlue
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = HealthAnalytics.formatVnDate(fuIso),
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "Từ đơn thuốc ngày ${HealthAnalytics.formatVnDate(rx.date)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (countdownLabel.isNotBlank()) {
                                            StatusPill3D(countdownLabel, pillColor)
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = if (rx.reminderEnabled) "Đang bật nhắc hẹn" else "Chưa bật nhắc hẹn",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (rx.reminderEnabled) c.positive else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (rx.reminderEnabled) {
                                            OutlinedButton(
                                                onClick = { onToggleReminder(rx, false) },
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.negative),
                                                modifier = Modifier.height(48.dp),
                                            ) {
                                                Icon(Icons.Rounded.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Hủy nhắc")
                                            }
                                        } else if (daysLeft == null || daysLeft >= 1) {
                                            OutlinedButton(
                                                onClick = { onToggleReminder(rx, true) },
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier.height(48.dp),
                                            ) {
                                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Nhắc hẹn")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Đóng") }
                }
            }
        }
    }
}
