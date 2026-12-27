package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import kotlin.math.roundToInt

class HealthRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Vui lòng đăng nhập Google trước khi truy cập dữ liệu.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> Flow<T>.handleFirestoreStreamError(uid: String, path: String): Flow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val toLog = fsError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, OperationType.LIST, path)
            }
            throw error
        }

    fun observeProfile(uid: String): Flow<UserProfile> = flow {
        require(uid.isNotBlank())
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: UserProfile(userId = uid)
                }
                .handleFirestoreStreamError(uid, "users/$uid")
        )
    }

    fun observeWeights(uid: String): Flow<List<WeightRecord>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/weights"
        emitAll(
            userDoc(uid).collection("weights").snapshots()
                .map { it.toObjects(WeightRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleFirestoreStreamError(uid, path)
        )
    }

    fun observeBpRecords(uid: String): Flow<List<BpRecord>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/bp_records"
        emitAll(
            userDoc(uid).collection("bp_records").snapshots()
                .map { it.toObjects(BpRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleFirestoreStreamError(uid, path)
        )
    }

    fun observeLabRecords(uid: String): Flow<List<LabRecord>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/lab_records"
        emitAll(
            userDoc(uid).collection("lab_records").snapshots()
                .map { it.toObjects(LabRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleFirestoreStreamError(uid, path)
        )
    }

    fun observePrescriptions(uid: String): Flow<List<PrescriptionRecord>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/prescriptions"
        emitAll(
            userDoc(uid).collection("prescriptions").snapshots()
                .map { it.toObjects(PrescriptionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleFirestoreStreamError(uid, path)
        )
    }

    fun observeCostLines(uid: String): Flow<List<CostLineRecord>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/cost_lines"
        emitAll(
            userDoc(uid).collection("cost_lines").snapshots()
                .map { it.toObjects(CostLineRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleFirestoreStreamError(uid, path)
        )
    }

    fun observeCostVisits(uid: String): Flow<List<CostVisitMeta>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/cost_visits"
        emitAll(
            userDoc(uid).collection("cost_visits").snapshots()
                .map { it.toObjects(CostVisitMeta::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleFirestoreStreamError(uid, path)
        )
    }

    // --- Mutations ---
    suspend fun saveProfile(
        name: String,
        birthYear: Int?,
        gender: String = "Nam",
        condition: String = "Bệnh thận mạn",
        heightCm: Double?,
        currentWeightKg: Double?,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val existing = ref.get().await()
            val safeGender = if (gender.equals("Nữ", ignoreCase = true)) "Nữ" else "Nam"
            val safeCondition = condition.trim().ifBlank { "Bệnh thận mạn" }.take(100)
            val base = mapOf(
                "name" to name.trim().take(120),
                "birthYear" to birthYear?.takeIf { it in 1900..2100 },
                "gender" to safeGender,
                "condition" to safeCondition,
                "heightCm" to heightCm?.takeIf { it in 30.0..260.0 },
                "currentWeightKg" to currentWeightKg?.takeIf { it in 1.0..400.0 },
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            if (existing.exists()) {
                ref.update(base).await()
            } else {
                val createPayload = base + mapOf(
                    "userId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                ref.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveWeight(dateIso: String, weightKg: Double): Result<SaveOutcome> {
        var path = "weights"
        return try {
            val uid = requireUserId()
            require(weightKg > 0 && weightKg <= 400.0) { "Cân nặng không hợp lệ (1–400 kg)." }
            require(Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateIso)) { "Ngày không hợp lệ." }
            val ref = userDoc(uid).collection("weights").document(dateIso)
            path = ref.path
            val existing = ref.get().await()
            if (existing.exists()) {
                val oldW = existing.getDouble("weightKg")
                if (oldW != null && kotlin.math.abs(oldW - weightKg) < 1e-6) {
                    return Result.success(SaveOutcome.DUPLICATE)
                }
                ref.update(
                    mapOf("date" to dateIso, "weightKg" to weightKg, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                Result.success(SaveOutcome.UPDATED)
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "date" to dateIso,
                        "weightKg" to weightKg,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                Result.success(SaveOutcome.SAVED)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWeight(docId: String): Result<Unit> = deleteSubDoc("weights", docId)

    suspend fun addBp(dateIso: String, timeLabel: String, systolic: Int, diastolic: Int, pulse: Int?): Result<SaveOutcome> {
        var path = "bp_records"
        return try {
            val uid = requireUserId()
            require(systolic in 40..300) { "Tâm thu phải từ 40–300 mmHg." }
            require(diastolic in 20..200) { "Tâm trương phải từ 20–200 mmHg." }
            val safeLabel = timeLabel.trim().ifEmpty { "Sáng" }.take(20)
            val safePulse = pulse?.takeIf { it in 20..260 }
            val col = userDoc(uid).collection("bp_records")
            val sameDay = col.whereEqualTo("date", dateIso).get().await()
            val isDup = sameDay.documents.any { doc ->
                val lbl = doc.getString("timeLabel").orEmpty()
                val s = doc.getLong("systolic")?.toInt()
                val d = doc.getLong("diastolic")?.toInt()
                val u = doc.getLong("pulse")?.toInt()
                lbl.equals(safeLabel, ignoreCase = true) && s == systolic && d == diastolic && u == safePulse
            }
            if (isDup) return Result.success(SaveOutcome.DUPLICATE)
            val ref = col.document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "date" to dateIso,
                "timeLabel" to safeLabel,
                "systolic" to systolic,
                "diastolic" to diastolic,
                "pulse" to safePulse,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(SaveOutcome.SAVED)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addBpBatch(records: List<BpRecord>, existing: List<BpRecord>): Result<Int> {
        var path = "bp_records"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("bp_records")
            path = col.path
            val toAdd = records.filter { n ->
                existing.none { e -> e.date == n.date && e.timeLabel == n.timeLabel && e.systolic == n.systolic && e.diastolic == n.diastolic }
            }
            var count = 0
            toAdd.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { r ->
                    val payload = mapOf(
                        "userId" to uid,
                        "date" to r.date,
                        "timeLabel" to r.timeLabel.take(20),
                        "systolic" to r.systolic,
                        "diastolic" to r.diastolic,
                        "pulse" to r.pulse?.takeIf { it in 20..260 },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ).filterValues { it != null }
                    batch.set(col.document(), payload)
                    count++
                }
                batch.commit().await()
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBp(docId: String): Result<Unit> = deleteSubDoc("bp_records", docId)

    suspend fun saveLab(
        dateIso: String,
        name: String,
        rawValue: String,
        unit: String,
        refRange: String,
        groupName: String,
    ): Result<SaveOutcome> {
        var path = "lab_records"
        return try {
            val uid = requireUserId()
            val canon = HealthAnalytics.canonicalLabName(name).take(120)
            require(canon.isNotBlank()) { "Tên xét nghiệm không được trống." }
            val trimmedVal = rawValue.trim().take(120)
            require(trimmedVal.isNotBlank()) { "Giá trị xét nghiệm không được trống." }
            val numeric = if (Regex("^[\\d.,]+\\s*\\*?$").matches(trimmedVal)) {
                HealthAnalytics.parseNumber(trimmedVal)
            } else null
            val refDefault = HealthAnalytics.STANDARD_LAB_REFS[canon]
            val finalUnit = unit.trim().ifBlank { refDefault?.unit.orEmpty() }.take(40)
            val finalRef = HealthAnalytics.vietnameseOnly(refRange.trim().ifBlank { refDefault?.refRange.orEmpty() }).take(120)
            val finalGroup = HealthAnalytics.inferLabGroup(canon, groupName)
            val formattedText = HealthAnalytics.formatLabValue(canon, numeric, trimmedVal).take(120)
            val normalizedSlug = HealthAnalytics.normalizeDuplicateKey(canon)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifEmpty { "lab_${Integer.toHexString(canon.hashCode())}" }
            val safeId = "${dateIso}_$normalizedSlug".take(120)
            val docRef = userDoc(uid).collection("lab_records").document(safeId)
            path = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                val oldNum = existing.getDouble("numericValue")
                val oldTxt = existing.getString("textValue").orEmpty()
                if (HealthAnalytics.isSameLabValue(oldNum, oldTxt, canon, numeric, formattedText)) {
                    return Result.success(SaveOutcome.DUPLICATE)
                }
            }
            val base = mapOf(
                "date" to dateIso,
                "name" to canon,
                "numericValue" to numeric,
                "textValue" to formattedText,
                "unit" to finalUnit,
                "refRange" to finalRef,
                "groupName" to finalGroup,
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            if (existing.exists()) {
                val updatePayload = if (numeric == null) base + ("numericValue" to FieldValue.delete()) else base
                docRef.update(updatePayload).await()
                Result.success(SaveOutcome.UPDATED)
            } else {
                docRef.set(base + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                Result.success(SaveOutcome.SAVED)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLab(docId: String): Result<Unit> = deleteSubDoc("lab_records", docId)

    enum class RxSaveStatus { SAVED, MERGED, DUPLICATE }

    data class RxSaveResult(
        val id: String?,
        val status: RxSaveStatus,
        val addedCount: Int = 0,
        val mergedCount: Int = 0,
    )

    suspend fun addPrescription(
        dateIso: String,
        text: String,
        durationDays: Int?,
        followUpDate: String? = null,
        reminderEnabled: Boolean = false,
    ): Result<RxSaveResult> {
        var path = "prescriptions"
        return try {
            val uid = requireUserId()
            val trimmed = text.trim().take(15000)
            require(trimmed.isNotBlank()) { "Nội dung đơn thuốc không được trống." }
            val normText = HealthAnalytics.normalizeDuplicateKey(trimmed)
            val validFollowUp = followUpDate?.let { HealthAnalytics.parseToIsoDate(it) }
            val col = userDoc(uid).collection("prescriptions")
            val sameDay = col.whereEqualTo("date", dateIso).get().await().documents
            val isExactDup = sameDay.any { doc ->
                HealthAnalytics.normalizeDuplicateKey(doc.getString("text").orEmpty()) == normText
            }
            if (isExactDup) {
                return Result.success(RxSaveResult(sameDay.firstOrNull()?.id, RxSaveStatus.DUPLICATE))
            }

            // If a prescription already exists on the same date (e.g. BHYT + bought-out),
            // merge drugs into the same single document and sum quantities for matching drugs.
            val existingDoc = sameDay.firstOrNull()
            if (existingDoc != null) {
                path = existingDoc.reference.path
                val oldText = existingDoc.getString("text").orEmpty()
                val merge = HealthAnalytics.mergePrescriptionTexts(oldText, trimmed)
                val oldDays = existingDoc.getLong("durationDays")?.toInt()
                val newDays = listOfNotNull(oldDays, durationDays?.takeIf { it in 1..365 }).maxOrNull()
                val oldFu = existingDoc.getString("followUpDate")
                val finalFu = validFollowUp ?: oldFu
                val oldRem = existingDoc.getBoolean("reminderEnabled") ?: false
                val updatePayload = mutableMapOf<String, Any>(
                    "text" to merge.mergedText.take(15000),
                    "reminderEnabled" to if (validFollowUp != null && validFollowUp != oldFu) false else oldRem,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (newDays != null) updatePayload["durationDays"] = newDays
                if (finalFu != null) updatePayload["followUpDate"] = finalFu
                existingDoc.reference.update(updatePayload).await()
                return Result.success(
                    RxSaveResult(
                        id = existingDoc.id,
                        status = RxSaveStatus.MERGED,
                        addedCount = merge.addedCount,
                        mergedCount = merge.mergedCount,
                    )
                )
            }

            val ref = col.document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "date" to dateIso,
                "text" to trimmed,
                "durationDays" to durationDays?.takeIf { it in 1..365 },
                "followUpDate" to validFollowUp,
                "reminderEnabled" to reminderEnabled,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(RxSaveResult(ref.id, RxSaveStatus.SAVED))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrescriptionDays(docId: String, days: Int?): Result<Unit> {
        var path = "prescriptions/$docId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("prescriptions").document(docId)
            path = ref.path
            val payload = if (days != null && days in 1..365) {
                mapOf("durationDays" to days, "updatedAt" to FieldValue.serverTimestamp())
            } else {
                mapOf("durationDays" to FieldValue.delete(), "updatedAt" to FieldValue.serverTimestamp())
            }
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrescriptionFollowUp(
        docId: String,
        followUpDate: String?,
        reminderEnabled: Boolean,
    ): Result<Unit> {
        var path = "prescriptions/$docId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("prescriptions").document(docId)
            path = ref.path
            val validFollowUp = followUpDate?.let { HealthAnalytics.parseToIsoDate(it) }
            val payload = mapOf(
                "followUpDate" to (validFollowUp ?: FieldValue.delete()),
                "reminderEnabled" to reminderEnabled,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePrescription(docId: String): Result<Unit> = deleteSubDoc("prescriptions", docId)

    suspend fun saveCostLine(
        visitDate: String,
        categoryIndex: Int,
        name: String,
        selfPay: Long,
        bhyt: Long,
        sourceKey: String? = null,
    ): Result<SaveOutcome> {
        var path = "cost_lines"
        return try {
            val uid = requireUserId()
            require(selfPay >= 0 && bhyt >= 0)
            require(selfPay + bhyt > 0) { "Nhập ít nhất một số tiền lớn hơn 0." }
            val safeCat = categoryIndex.coerceIn(0, 4)
            val safeName = name.trim().ifBlank { HealthAnalytics.COST_CATEGORIES[safeCat] }.take(240)
            val normName = HealthAnalytics.normalizeDuplicateKey(safeName)
            val col = userDoc(uid).collection("cost_lines")
            val sameVisit = col.whereEqualTo("visitDate", visitDate).get().await()
            val isDup = sameVisit.documents.any { doc ->
                val oldCat = doc.getLong("categoryIndex")?.toInt() ?: -1
                val oldName = HealthAnalytics.normalizeDuplicateKey(doc.getString("name").orEmpty())
                val oldSelf = doc.getLong("selfPay") ?: 0L
                val oldBhyt = doc.getLong("bhyt") ?: 0L
                oldCat == safeCat && oldName == normName && oldSelf == selfPay && oldBhyt == bhyt
            }
            if (isDup) return Result.success(SaveOutcome.DUPLICATE)
            val docRef = col.document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "visitDate" to visitDate,
                "categoryIndex" to safeCat,
                "name" to safeName,
                "selfPay" to selfPay,
                "bhyt" to bhyt,
                "sourceKey" to sourceKey?.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(SaveOutcome.SAVED)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCostVisit(visitDate: String): Result<Int> {
        var path = "cost_lines"
        return try {
            val uid = requireUserId()
            require(Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(visitDate)) { "Ngày không hợp lệ." }
            val col = userDoc(uid).collection("cost_lines")
            path = col.path
            val docs = col.whereEqualTo("visitDate", visitDate).get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            userDoc(uid).collection("cost_visits").document(visitDate).delete().await()
            Result.success(docs.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveVisitDays(visitDate: String, days: Int): Result<Unit> {
        var path = "cost_visits"
        return try {
            val uid = requireUserId()
            require(days in 1..365) { "Số ngày phải từ 1–365." }
            val ref = userDoc(uid).collection("cost_visits").document(visitDate)
            path = ref.path
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(mapOf("visitDate" to visitDate, "days" to days, "updatedAt" to FieldValue.serverTimestamp())).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "visitDate" to visitDate,
                        "days" to days,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Restore full JSON backup compatible with HTML hssk1 ---
    suspend fun restoreFromHtmlJson(jsonString: String): Result<String> {
        return try {
            val uid = requireUserId()
            val root = JSONObject(jsonString.trim())
            var count = 0
            var duplicates = 0
            root.optJSONObject("p")?.let { p ->
                val name = p.optString("name", "")
                val gender = p.optString("gender", "Nam").ifBlank { "Nam" }
                val cond = p.optString("cond", "Bệnh thận mạn").ifBlank { "Bệnh thận mạn" }
                val by = if (p.has("y") && !p.isNull("y")) p.optDouble("y").roundToInt().takeIf { it in 1900..2100 } else null
                val h = if (p.has("h") && !p.isNull("h")) p.optDouble("h").takeIf { it in 30.0..260.0 } else null
                val w = if (p.has("w") && !p.isNull("w")) p.optDouble("w").takeIf { it in 1.0..400.0 } else null
                saveProfile(name, by, gender, cond, h, w).getOrThrow()
            }
            root.optJSONArray("wt")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val d = HealthAnalytics.parseToIsoDate(o.optString("d")) ?: continue
                    val w = o.optDouble("w", -1.0)
                    if (w in 1.0..400.0) {
                        val out = saveWeight(d, w).getOrNull()
                        if (out == SaveOutcome.DUPLICATE) duplicates++ else if (out != null) count++
                    }
                }
            }
            root.optJSONArray("bp")?.let { arr ->
                val existingBps = userDoc(uid).collection("bp_records").get().await()
                    .toObjects(BpRecord::class.java)
                val bps = mutableListOf<BpRecord>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val d = HealthAnalytics.parseToIsoDate(o.optString("d")) ?: continue
                    val s = o.optDouble("s", -1.0).roundToInt()
                    val t = o.optDouble("t", -1.0).roundToInt()
                    val u = if (o.has("u") && !o.isNull("u")) o.optDouble("u", -1.0).roundToInt().takeIf { it in 20..260 } else null
                    if (s in 40..300 && t in 20..200) {
                        bps += BpRecord(date = d, timeLabel = o.optString("h", "Sáng").ifBlank { "Sáng" }, systolic = s, diastolic = t, pulse = u)
                    }
                }
                val added = addBpBatch(bps, existingBps).getOrDefault(0)
                count += added
                duplicates += (bps.size - added).coerceAtLeast(0)
            }
            val refMap = root.optJSONObject("ref")
            root.optJSONArray("lab")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val d = HealthAnalytics.parseToIsoDate(o.optString("d")) ?: continue
                    val n = o.optString("n")
                    val v = o.opt("v")?.toString().orEmpty()
                    val rArr = refMap?.optJSONArray(n)
                    val unit = rArr?.optString(0).orEmpty()
                    val rr = rArr?.optString(1).orEmpty()
                    val grp = rArr?.optString(2).orEmpty()
                    if (n.isNotBlank() && v.isNotBlank()) {
                        val out = saveLab(d, n, v, unit, rr, grp).getOrNull()
                        if (out == SaveOutcome.DUPLICATE) duplicates++ else if (out != null) count++
                    }
                }
            }
            root.optJSONArray("rx")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val d = HealthAnalytics.parseToIsoDate(o.optString("d")) ?: continue
                    val x = o.optString("x")
                    val days = o.optString("n").toIntOrNull()?.takeIf { it in 1..365 }
                    val fu = o.optString("fu", "").takeIf { it.isNotBlank() }?.let { HealthAnalytics.parseToIsoDate(it) }
                    if (x.isNotBlank()) {
                        val res = addPrescription(d, x, days, fu, false).getOrNull()
                        if (res == null || res.status == RxSaveStatus.DUPLICATE) duplicates++ else count++
                    }
                }
            }
            root.optJSONArray("cost")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val v = arr.optJSONObject(i) ?: continue
                    val d = HealthAnalytics.parseToIsoDate(v.optString("d")) ?: continue
                    val days = v.optInt("days", 0)
                    if (days in 1..365) saveVisitDays(d, days)
                    val lines = v.optJSONArray("lines") ?: continue
                    for (j in 0 until lines.length()) {
                        val l = lines.optJSONObject(j) ?: continue
                        val s = l.optLong("s", 0L).coerceAtLeast(0L)
                        val bhRaw = l.optLong("bh", 0L).coerceAtLeast(0L)
                        val tt = l.optLong("tt", 0L).coerceAtLeast(0L)
                        val bh = if (tt > 0L) tt else bhRaw
                        if (s + bh > 0L) {
                            val out = saveCostLine(d, l.optInt("g", 4), l.optString("n"), s, bh, l.optString("src").takeIf { it.isNotBlank() }).getOrNull()
                            if (out == SaveOutcome.DUPLICATE) duplicates++ else if (out != null) count++
                        }
                    }
                }
            }
            val msg = when {
                count == 0 && duplicates > 0 -> "Dữ liệu này đã có trên hệ thống ($duplicates mục trùng lặp đã bỏ qua)."
                duplicates > 0 -> "Đã khôi phục $count mục mới ($duplicates mục trùng lặp đã bỏ qua)."
                else -> "Đã khôi phục $count mục dữ liệu từ bản sao lưu."
            }
            Result.success(msg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Bản sao lưu JSON không hợp lệ: ${e.localizedMessage}"))
        }
    }

    private suspend fun deleteSubDoc(collection: String, docId: String): Result<Unit> {
        var path = "$collection/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank())
            val ref = userDoc(uid).collection(collection).document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
