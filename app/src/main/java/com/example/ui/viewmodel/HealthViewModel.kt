package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiDocumentScanner
import com.example.data.AiState
import com.example.data.AppThemeMode
import com.example.data.BpRecord
import com.example.data.CostLineRecord
import com.example.data.AvatarStorage
import com.example.data.FollowUpReminderScheduler
import com.example.data.HealthAnalytics
import com.example.data.HealthRepository
import com.example.data.HealthSnapshot
import com.example.data.PreferencesManager
import com.example.data.PrescriptionFileStorage
import com.example.data.SaveOutcome
import com.example.data.ScannedCostBatch
import com.example.data.ScannedCostItem
import com.example.data.ScannedLabBatch
import com.example.data.ScannedLabItem
import com.example.data.ScannedPrescription
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "HealthViewModel"

class HealthViewModel(
    private val uid: String,
    private val repository: HealthRepository,
    private val aiScanner: AiDocumentScanner,
    private val prefs: PreferencesManager,
) : ViewModel() {

    private val baseFlow = combine(
        repository.observeProfile(uid),
        repository.observeWeights(uid),
        repository.observeBpRecords(uid),
        repository.observeLabRecords(uid),
        repository.observePrescriptions(uid),
    ) { profile, weights, bps, labs, rxs ->
        HealthSnapshot(profile, weights, bps, labs, rxs)
    }

    val snapshotState: StateFlow<UiState<HealthSnapshot>> = combine(
        baseFlow,
        repository.observeCostLines(uid),
        repository.observeCostVisits(uid),
    ) { base, lines, visits ->
        UiState.Success(base.copy(costLines = lines, costVisits = visits)) as UiState<HealthSnapshot>
    }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            emit(UiState.Error(root.message ?: "Không thể đồng bộ dữ liệu sức khỏe."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    val themeMode: StateFlow<AppThemeMode> = prefs.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppThemeMode.SYSTEM)

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private val _aiSummary = MutableStateFlow<AiState>(AiState.Idle)
    val aiSummary: StateFlow<AiState> = _aiSummary.asStateFlow()

    private val _scanLoading = MutableStateFlow<String?>(null)
    val scanLoading: StateFlow<String?> = _scanLoading.asStateFlow()

    private val _pendingLabScan = MutableStateFlow<ScannedLabBatch?>(null)
    val pendingLabScan: StateFlow<ScannedLabBatch?> = _pendingLabScan.asStateFlow()

    private val _pendingCostScan = MutableStateFlow<ScannedCostBatch?>(null)
    val pendingCostScan: StateFlow<ScannedCostBatch?> = _pendingCostScan.asStateFlow()

    private val _pendingRxScan = MutableStateFlow<ScannedPrescription?>(null)
    val pendingRxScan: StateFlow<ScannedPrescription?> = _pendingRxScan.asStateFlow()

    private val _avatarVersion = MutableStateFlow(System.currentTimeMillis())
    val avatarVersion: StateFlow<Long> = _avatarVersion.asStateFlow()

    private val _rxFilesVersion = MutableStateFlow(System.currentTimeMillis())
    val rxFilesVersion: StateFlow<Long> = _rxFilesVersion.asStateFlow()

    private var pendingRxFile: File? = null

    private fun currentSnapshot(): HealthSnapshot =
        (snapshotState.value as? UiState.Success)?.data ?: HealthSnapshot()

    fun notify(message: String) {
        _toast.tryEmit(message)
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    // --- Profile & Weight ---
    fun saveProfile(
        name: String,
        birthYearRaw: String,
        gender: String,
        condition: String,
        heightRaw: String,
    ) {
        val by = birthYearRaw.trim().toIntOrNull()
        val h = HealthAnalytics.parseNumber(heightRaw)
        val latestW = currentSnapshot().weights.maxByOrNull { it.date }?.weightKg
            ?: currentSnapshot().profile.currentWeightKg
        viewModelScope.launch {
            repository.saveProfile(name, by, gender, condition, h, latestW)
                .onSuccess { notify("Đã lưu hồ sơ sức khoẻ.") }
                .onFailure { notify(it.localizedMessage ?: "Lỗi lưu hồ sơ.") }
        }
    }

    fun updateAvatar(context: Context, uri: Uri) {
        viewModelScope.launch {
            AvatarStorage.saveAvatar(context, uid, uri)
                .onSuccess {
                    _avatarVersion.value = System.currentTimeMillis()
                    notify("Đã cập nhật ảnh đại diện.")
                }
                .onFailure { notify(it.localizedMessage ?: "Không thể lưu ảnh đại diện.") }
        }
    }

    fun saveWeight(dateIso: String, weightRaw: String) {
        val w = HealthAnalytics.parseNumber(weightRaw)
        if (w == null || w !in 1.0..400.0) {
            notify("Nhập cân nặng hợp lệ (1–400 kg).")
            return
        }
        viewModelScope.launch {
            repository.saveWeight(dateIso, w).onSuccess { outcome ->
                if (outcome == SaveOutcome.DUPLICATE) {
                    notify("Dữ liệu cân nặng ngày này đã có trên hệ thống.")
                } else {
                    val p = currentSnapshot().profile
                    val maxDate = currentSnapshot().weights.maxOfOrNull { it.date } ?: ""
                    if (dateIso >= maxDate) {
                        repository.saveProfile(p.name, p.birthYear, p.gender, p.condition, p.heightCm, w)
                    }
                    notify("Đã lưu cân nặng ${HealthAnalytics.formatDecimal(w)} kg.")
                }
            }.onFailure { notify(it.localizedMessage ?: "Lỗi lưu cân nặng.") }
        }
    }

    fun deleteWeight(docId: String) {
        viewModelScope.launch {
            repository.deleteWeight(docId)
                .onSuccess { notify("Đã xóa bản ghi cân nặng.") }
                .onFailure { notify(it.localizedMessage ?: "Lỗi xóa.") }
        }
    }

    // --- Blood Pressure ---
    fun addBp(dateIso: String, timeLabel: String, sysRaw: String, diaRaw: String, pulseRaw: String) {
        val s = sysRaw.trim().toIntOrNull()
        val d = diaRaw.trim().toIntOrNull()
        val p = pulseRaw.trim().toIntOrNull()
        if (s == null || d == null || s !in 40..300 || d !in 20..200) {
            notify("Nhập tâm thu (40–300) và tâm trương (20–200) hợp lệ.")
            return
        }
        viewModelScope.launch {
            repository.addBp(dateIso, timeLabel, s, d, p)
                .onSuccess { outcome ->
                    if (outcome == SaveOutcome.DUPLICATE) {
                        notify("Dữ liệu huyết áp này đã có trên hệ thống.")
                    } else {
                        notify("Đã lưu huyết áp $s/$d mmHg.")
                    }
                }
                .onFailure { notify(it.localizedMessage ?: "Lỗi lưu huyết áp.") }
        }
    }

    fun importOmronCsv(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalArgumentException("Không đọc được tệp CSV.")
                }
                val parsed = HealthAnalytics.parseOmronCsv(text)
                if (parsed.isEmpty()) {
                    notify("Không nhận diện được cột tâm thu/tâm trương trong tệp CSV Omron.")
                    return@launch
                }
                val existing = currentSnapshot().bpRecords
                repository.addBpBatch(parsed, existing)
                    .onSuccess { added ->
                        val dups = parsed.size - added
                        if (added == 0 && dups > 0) {
                            notify("Dữ liệu này đã có trên hệ thống ($dups bản ghi trùng lắp).")
                        } else {
                            notify("Đã nhập $added lần đo mới từ file Omron ($dups trùng lắp đã bỏ qua).")
                        }
                    }
                    .onFailure { notify(it.localizedMessage ?: "Lỗi nhập dữ liệu Omron.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notify("Lỗi đọc tệp CSV: ${e.localizedMessage ?: "Định dạng không hỗ trợ"}")
            }
        }
    }

    fun deleteBp(docId: String) {
        viewModelScope.launch {
            repository.deleteBp(docId)
                .onSuccess { notify("Đã xóa số đo huyết áp.") }
                .onFailure { notify(it.localizedMessage ?: "Lỗi xóa.") }
        }
    }

    // --- Labs ---
    fun saveLab(dateIso: String, name: String, value: String, unit: String, refRange: String, groupName: String) {
        if (name.isBlank() || value.isBlank()) {
            notify("Nhập đầy đủ tên chỉ số và kết quả.")
            return
        }
        viewModelScope.launch {
            repository.saveLab(dateIso, name, value, unit, refRange, groupName)
                .onSuccess { outcome ->
                    when (outcome) {
                        SaveOutcome.DUPLICATE -> notify("Dữ liệu xét nghiệm $name ngày ${HealthAnalytics.formatVnDate(dateIso)} đã có trên hệ thống.")
                        SaveOutcome.UPDATED -> notify("Đã cập nhật chỉ số $name.")
                        SaveOutcome.SAVED -> notify("Đã lưu chỉ số $name.")
                    }
                }
                .onFailure { notify(it.localizedMessage ?: "Lỗi lưu xét nghiệm.") }
        }
    }

    fun deleteLab(docId: String) {
        viewModelScope.launch {
            repository.deleteLab(docId)
                .onSuccess { notify("Đã xóa chỉ số xét nghiệm.") }
                .onFailure { notify(it.localizedMessage ?: "Lỗi xóa.") }
        }
    }

    // --- Prescriptions ---
    fun addPrescription(
        dateIso: String,
        text: String,
        daysRaw: String,
        followUpDateIso: String? = null,
        contextForAttachment: Context? = null,
        attachmentToCommit: File? = null,
    ) {
        if (text.isBlank()) {
            PrescriptionFileStorage.discardPending(attachmentToCommit)
            notify("Nhập danh sách thuốc trong đơn.")
            return
        }
        val days = daysRaw.trim().toIntOrNull()?.takeIf { it in 1..365 }
        val cleanFu = followUpDateIso?.trim()?.takeIf { it.isNotBlank() }?.let { HealthAnalytics.parseToIsoDate(it) }
        viewModelScope.launch {
            repository.addPrescription(dateIso, text, days, cleanFu, false)
                .onSuccess { res ->
                    when (res.status) {
                        HealthRepository.RxSaveStatus.DUPLICATE -> {
                            PrescriptionFileStorage.discardPending(attachmentToCommit)
                            notify("Đơn thuốc ngày ${HealthAnalytics.formatVnDate(dateIso)} đã có trên hệ thống.")
                        }
                        HealthRepository.RxSaveStatus.MERGED -> {
                            if (contextForAttachment != null && attachmentToCommit != null) {
                                PrescriptionFileStorage.commitPending(contextForAttachment, uid, dateIso, attachmentToCommit)
                                _rxFilesVersion.value = System.currentTimeMillis()
                            }
                            val parts = buildList {
                                if (res.mergedCount > 0) add("cộng dồn ${res.mergedCount} thuốc trùng")
                                if (res.addedCount > 0) add("thêm ${res.addedCount} thuốc mới")
                            }.joinToString(", ")
                            notify("Đã gộp vào đơn ngày ${HealthAnalytics.formatVnDate(dateIso)}${if (parts.isNotBlank()) " ($parts)" else ""}.")
                        }
                        HealthRepository.RxSaveStatus.SAVED -> {
                            if (contextForAttachment != null && attachmentToCommit != null) {
                                PrescriptionFileStorage.commitPending(contextForAttachment, uid, dateIso, attachmentToCommit)
                                _rxFilesVersion.value = System.currentTimeMillis()
                            }
                            notify("Đã lưu đơn thuốc ngày ${HealthAnalytics.formatVnDate(dateIso)}.")
                        }
                    }
                }
                .onFailure {
                    PrescriptionFileStorage.discardPending(attachmentToCommit)
                    notify(it.localizedMessage ?: "Lỗi lưu đơn thuốc.")
                }
        }
    }

    fun attachPrescriptionFile(context: Context, dateIso: String, uri: Uri) {
        viewModelScope.launch {
            PrescriptionFileStorage.saveAttachment(context, uid, dateIso, uri)
                .onSuccess {
                    _rxFilesVersion.value = System.currentTimeMillis()
                    notify("Đã lưu tệp đơn thuốc ngày ${HealthAnalytics.formatVnDate(dateIso)}.")
                }
                .onFailure { notify(it.localizedMessage ?: "Không thể lưu tệp đơn thuốc.") }
        }
    }

    fun deletePrescriptionFile(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            if (PrescriptionFileStorage.deleteAttachment(file)) {
                _rxFilesVersion.value = System.currentTimeMillis()
                notify("Đã xóa tệp đơn thuốc.")
            }
        }
    }

    fun updateRxDays(docId: String, daysRaw: String) {
        val days = daysRaw.trim().toIntOrNull()?.takeIf { it in 1..365 }
        viewModelScope.launch {
            repository.updatePrescriptionDays(docId, days)
                .onSuccess { notify("Đã cập nhật số ngày dùng thuốc.") }
                .onFailure { notify(it.localizedMessage ?: "Lỗi cập nhật.") }
        }
    }

    fun setFollowUpReminder(context: Context, rxId: String, followUpDateIso: String, enable: Boolean) {
        viewModelScope.launch {
            if (enable) {
                val result = FollowUpReminderScheduler.schedule(context.applicationContext, rxId, followUpDateIso)
                val savedEnable = result.scheduledCount > 0
                repository.updatePrescriptionFollowUp(rxId, followUpDateIso, savedEnable)
                notify(result.message)
            } else {
                FollowUpReminderScheduler.cancel(context.applicationContext, rxId)
                repository.updatePrescriptionFollowUp(rxId, followUpDateIso, false)
                    .onSuccess { notify("Đã hủy nhắc hẹn tái khám.") }
                    .onFailure { notify(it.localizedMessage ?: "Lỗi hủy nhắc hẹn.") }
            }
        }
    }

    fun deletePrescription(context: Context, docId: String, dateIso: String) {
        viewModelScope.launch {
            FollowUpReminderScheduler.cancel(context.applicationContext, docId)
            repository.deletePrescription(docId)
                .onSuccess {
                    val othersSameDate = currentSnapshot().prescriptions.any { it.id != docId && it.date == dateIso }
                    if (!othersSameDate) {
                        PrescriptionFileStorage.deleteAttachmentsForDate(context, uid, dateIso)
                        _rxFilesVersion.value = System.currentTimeMillis()
                    }
                    notify("Đã xóa đơn thuốc.")
                }
                .onFailure { notify(it.localizedMessage ?: "Lỗi xóa.") }
        }
    }

    // --- Costs ---
    fun saveCostLine(
        visitDate: String,
        categoryIndex: Int,
        selfPayRaw: String,
        bhytRaw: String,
    ) {
        val selfPay = selfPayRaw.filter { it.isDigit() }.toLongOrNull() ?: 0L
        val bhyt = bhytRaw.filter { it.isDigit() }.toLongOrNull() ?: 0L
        if (selfPay + bhyt <= 0L) {
            notify("Nhập BHYT hoặc Tự trả lớn hơn 0.")
            return
        }
        val catName = HealthAnalytics.COST_CATEGORIES.getOrElse(categoryIndex) { "Chi phí khác" }
        viewModelScope.launch {
            repository.saveCostLine(visitDate, categoryIndex, catName, selfPay, bhyt)
                .onSuccess { outcome ->
                    if (outcome == SaveOutcome.DUPLICATE) {
                        notify("Dữ liệu chi phí này đã có trên hệ thống, không cộng trùng.")
                    } else {
                        notify("Đã lưu $catName.")
                    }
                }
                .onFailure { notify(it.localizedMessage ?: "Lỗi lưu chi phí.") }
        }
    }

    fun deleteCostVisit(visitDate: String) {
        viewModelScope.launch {
            repository.deleteCostVisit(visitDate)
                .onSuccess { notify("Đã xóa đợt KCB ngày ${HealthAnalytics.formatVnDate(visitDate)}.") }
                .onFailure { notify(it.localizedMessage ?: "Lỗi xóa đợt KCB.") }
        }
    }

    fun saveVisitDays(visitDate: String, daysRaw: String) {
        val days = daysRaw.trim().toIntOrNull()
        if (days == null || days !in 1..365) {
            notify("Nhập số ngày uống thuốc từ 1 đến 365.")
            return
        }
        viewModelScope.launch {
            repository.saveVisitDays(visitDate, days)
                .onSuccess { notify("Đã lưu số ngày dùng thuốc ($days ngày).") }
                .onFailure { notify(it.localizedMessage ?: "Lỗi lưu số ngày.") }
        }
    }

    // --- Backup / Restore JSON (HTML hssk1 compatible) ---
    fun exportBackupJson(): String = HealthAnalytics.exportBackupJson(currentSnapshot())

    fun restoreFromJson(rawJson: String) {
        if (rawJson.isBlank()) {
            notify("Dán nội dung JSON sao lưu trước khi khôi phục.")
            return
        }
        viewModelScope.launch {
            repository.restoreFromHtmlJson(rawJson)
                .onSuccess { notify(it) }
                .onFailure { notify(it.localizedMessage ?: "Khôi phục thất bại.") }
        }
    }

    // --- Firebase AI Logic Scanners & Health Summary ---
    fun scanLabFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _scanLoading.value = "Đang đọc phiếu xét nghiệm bằng AI…"
            try {
                _pendingLabScan.value = aiScanner.scanLabDocument(context, uri)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Lab scan timed out", e)
                notify("Quét phiếu xét nghiệm quá thời gian chờ. Vui lòng thử ảnh rõ hơn.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Lab scan failed", e)
                notify(e.localizedMessage ?: "Không đọc được phiếu xét nghiệm.")
            } finally {
                _scanLoading.value = null
            }
        }
    }

    fun dismissLabScan() { _pendingLabScan.value = null }

    fun confirmLabScan(dateIso: String, items: List<ScannedLabItem>) {
        val selected = items.filter { it.selected && it.name.isNotBlank() && it.valueText.isNotBlank() }
        if (selected.isEmpty()) {
            notify("Chọn ít nhất 1 chỉ số để lưu.")
            return
        }
        _pendingLabScan.value = null
        viewModelScope.launch {
            var saved = 0
            var duplicates = 0
            selected.forEach { item ->
                repository.saveLab(dateIso, item.name, item.valueText, item.unit, item.refRange, item.groupName)
                    .onSuccess { outcome ->
                        if (outcome == SaveOutcome.DUPLICATE) duplicates++ else saved++
                    }
            }
            when {
                saved == 0 && duplicates > 0 -> notify("Dữ liệu xét nghiệm này đã có trên hệ thống ($duplicates chỉ số trùng lắp).")
                duplicates > 0 -> notify("Đã lưu $saved chỉ số mới ($duplicates trùng lắp đã bỏ qua).")
                else -> notify("Đã lưu $saved chỉ số xét nghiệm.")
            }
        }
    }

    fun scanCostFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _scanLoading.value = "Đang đọc phiếu thuốc / bảng kê bằng AI…"
            try {
                _pendingCostScan.value = aiScanner.scanCostDocument(context, uri)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Cost scan timed out", e)
                notify("Quét hóa đơn quá thời gian chờ. Vui lòng thử lại.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cost scan failed", e)
                notify(e.localizedMessage ?: "Không đọc được phiếu chi phí.")
            } finally {
                _scanLoading.value = null
            }
        }
    }

    fun dismissCostScan() { _pendingCostScan.value = null }

    fun confirmCostScan(targetVisitDate: String, items: List<ScannedCostItem>) {
        val selected = items.filter { it.selected && it.total > 0L }
        if (selected.isEmpty()) {
            notify("Chọn ít nhất 1 đầu mục để lưu.")
            return
        }
        _pendingCostScan.value = null
        viewModelScope.launch {
            var saved = 0
            var duplicates = 0
            selected.forEach { item ->
                val src = "ai:$targetVisitDate|cat${item.categoryIndex}|${item.total}"
                repository.saveCostLine(targetVisitDate, item.categoryIndex, item.name, item.selfPay, item.bhyt, src)
                    .onSuccess { outcome ->
                        if (outcome == SaveOutcome.DUPLICATE) duplicates++ else saved++
                    }
            }
            when {
                saved == 0 && duplicates > 0 -> notify("Dữ liệu chi phí này đã có trên hệ thống, không cộng thêm.")
                duplicates > 0 -> notify("Đã lưu $saved đầu mục mới ($duplicates trùng lắp đã bỏ qua).")
                else -> notify("Đã lưu $saved đầu mục chi phí KCB.")
            }
        }
    }

    fun scanPrescriptionFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _scanLoading.value = "Đang đọc đơn thuốc bằng AI…"
            try {
                // Stage file immediately so the original photo/PDF can be viewed later inside the app.
                PrescriptionFileStorage.discardPending(pendingRxFile)
                pendingRxFile = PrescriptionFileStorage.stagePending(context, uri).getOrNull()
                _pendingRxScan.value = aiScanner.scanPrescriptionDocument(context, uri)
            } catch (e: TimeoutCancellationException) {
                PrescriptionFileStorage.discardPending(pendingRxFile)
                pendingRxFile = null
                Log.e(TAG, "Rx scan timed out", e)
                notify("Quét đơn thuốc quá thời gian chờ. Vui lòng thử lại.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PrescriptionFileStorage.discardPending(pendingRxFile)
                pendingRxFile = null
                Log.e(TAG, "Rx scan failed", e)
                notify(e.localizedMessage ?: "Không đọc được đơn thuốc.")
            } finally {
                _scanLoading.value = null
            }
        }
    }

    fun dismissRxScan() {
        PrescriptionFileStorage.discardPending(pendingRxFile)
        pendingRxFile = null
        _pendingRxScan.value = null
    }

    fun confirmRxScan(context: Context, dateIso: String, daysRaw: String, followUpDateIso: String?, text: String) {
        val staged = pendingRxFile
        pendingRxFile = null
        _pendingRxScan.value = null
        addPrescription(
            dateIso = dateIso,
            text = text,
            daysRaw = daysRaw,
            followUpDateIso = followUpDateIso,
            contextForAttachment = context.applicationContext,
            attachmentToCommit = staged,
        )
    }

    fun generateAiSummary() {
        val snap = currentSnapshot()
        val report = HealthAnalytics.buildOverviewReport(snap)
        val bpReport = HealthAnalytics.computeBpReport(snap.bpRecords, snap.prescriptions)
        viewModelScope.launch {
            _aiSummary.value = AiState.Loading("Đang tổng hợp nhận định sức khỏe…")
            try {
                val full = aiScanner.streamHealthSummary(snap, report, bpReport) { partial ->
                    _aiSummary.value = AiState.Streaming(partial)
                }
                if (full.isNotBlank()) {
                    _aiSummary.value = AiState.Success(full)
                } else {
                    _aiSummary.value = AiState.Error("AI không trả về nội dung.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI summary timed out", e)
                _aiSummary.value = AiState.Error("Quá thời gian chờ. Vui lòng thử lại.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI summary failed", e)
                _aiSummary.value = AiState.Error(e.localizedMessage ?: "Không thể phân tích AI lúc này.")
            }
        }
    }
}
