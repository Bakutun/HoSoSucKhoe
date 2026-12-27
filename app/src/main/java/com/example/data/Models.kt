package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val birthYear: Int? = null,
    val gender: String = "Nam",
    val condition: String = "Bệnh thận mạn",
    val heightCm: Double? = null,
    val currentWeightKg: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WeightRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val date: String = "",
    val weightKg: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BpRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val date: String = "",
    val timeLabel: String = "Sáng",
    val systolic: Int = 0,
    val diastolic: Int = 0,
    val pulse: Int? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LabRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val date: String = "",
    val name: String = "",
    val numericValue: Double? = null,
    val textValue: String = "",
    val unit: String = "",
    val refRange: String = "",
    val groupName: String = "Sinh hóa",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PrescriptionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val date: String = "",
    val text: String = "",
    val durationDays: Int? = null,
    val followUpDate: String? = null,
    val reminderEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CostLineRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val visitDate: String = "",
    val categoryIndex: Int = 0,
    val name: String = "",
    val selfPay: Long = 0L,
    val bhyt: Long = 0L,
    val sourceKey: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    /** Total cost for this entry: BHYT + Tự trả (Người bệnh trả). */
    val grandTotal: Long get() = selfPay + bhyt
}

@Keep
@IgnoreExtraProperties
data class CostVisitMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val visitDate: String = "",
    val days: Int = 30,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class HealthSnapshot(
    val profile: UserProfile = UserProfile(),
    val weights: List<WeightRecord> = emptyList(),
    val bpRecords: List<BpRecord> = emptyList(),
    val labRecords: List<LabRecord> = emptyList(),
    val prescriptions: List<PrescriptionRecord> = emptyList(),
    val costLines: List<CostLineRecord> = emptyList(),
    val costVisits: List<CostVisitMeta> = emptyList(),
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class SaveOutcome {
    SAVED,
    UPDATED,
    DUPLICATE,
}

sealed interface AiState {
    data object Idle : AiState
    data class Loading(val label: String = "Đang phân tích…") : AiState
    data class Streaming(val text: String) : AiState
    data class Success(val text: String) : AiState
    data class Error(val message: String) : AiState
}

// Editable preview items returned by AI Document Scanner
data class ScannedLabItem(
    val name: String,
    val valueText: String,
    val unit: String,
    val refRange: String,
    val groupName: String,
    val selected: Boolean = true,
)

data class ScannedLabBatch(
    val sampleDate: String,
    val items: List<ScannedLabItem>,
)

data class ScannedCostItem(
    val categoryIndex: Int,
    val selfPay: Long,
    val bhyt: Long,
    val selected: Boolean = true,
) {
    val name: String get() = HealthAnalytics.COST_CATEGORIES.getOrElse(categoryIndex) { "Chi phí khác" }
    val total: Long get() = selfPay + bhyt
}

data class ScannedCostBatch(
    val visitDate: String,
    val totalCost: Long?,
    val totalBhyt: Long?,
    val totalSelfPay: Long?,
    val isPharmacyReceipt: Boolean,
    val items: List<ScannedCostItem>,
)

data class ScannedPrescription(
    val date: String,
    val durationDays: Int?,
    val followUpDate: String?,
    val text: String,
)
