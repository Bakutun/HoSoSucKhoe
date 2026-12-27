package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.max

private const val TAG = "AiDocumentScanner"
private const val FAST_OCR_MODEL = "gemini-3.5-flash-lite"
private const val REASONING_MODEL = "gemini-4-hydrogen"
private const val OCR_PRIMARY_TIMEOUT_MS = 18_000L
private const val OCR_FALLBACK_TIMEOUT_MS = 35_000L
private const val SUMMARY_PRIMARY_TIMEOUT_MS = 25_000L
private const val SUMMARY_FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_BYTES = 18 * 1024 * 1024
private const val OCR_IMAGE_MAX_DIM = 1280

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiDocumentScanner {

    private val labSchema = Schema.obj(
        properties = mapOf(
            "sampleDate" to Schema.string(description = "Ngày lấy mẫu yyyy-MM-dd, để trống nếu không thấy"),
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Tên xét nghiệm ngắn gọn"),
                        "value" to Schema.string(description = "Kết quả: số (SG giữ đủ 3 số thập phân vd 1.000) hoặc CHỈ tiếng Việt (vd Âm tính, KHÔNG ghi Negative)"),
                        "unit" to Schema.string(description = "Đơn vị đo"),
                        "refRange" to Schema.string(description = "Khoảng tham chiếu bình thường; giữ rõ Nam:/Nữ: nếu phiếu phân biệt giới tính"),
                        "groupName" to Schema.enumeration(
                            values = listOf("Sinh hóa", "Công thức máu", "Nước tiểu"),
                            description = "Nhóm xét nghiệm"
                        )
                    )
                ),
                description = "Danh sách tất cả chỉ số xét nghiệm đọc rõ"
            )
        ),
        optionalProperties = listOf("sampleDate")
    )

    private val costSchema = Schema.obj(
        properties = mapOf(
            "visitDate" to Schema.string(description = "Ngày khám/kết thúc điều trị yyyy-MM-dd"),
            "totalCost" to Schema.integer(description = "Tổng chi phí lần khám bệnh/ cả đợt điều trị (VND)"),
            "totalBhyt" to Schema.integer(description = "Quỹ BHYT thanh toán ở phần tổng kết cuối bảng kê (VND)"),
            "totalSelfPay" to Schema.integer(description = "Người bệnh trả ở phần tổng kết cuối bảng kê = cùng trả + khoản khác (VND)"),
            "isPharmacyReceipt" to Schema.boolean(description = "true nếu là hóa đơn nhà thuốc tự trả"),
            "categories" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "categoryIndex" to Schema.integer(description = "0=Tiền khám, 1=Tiền xét nghiệm, 2=Tiền CLS khác (chẩn đoán hình ảnh/thăm dò/thủ thuật), 3=Tiền thuốc (thuốc/dịch truyền), 4=Chi phí khác"),
                        "bhyt" to Schema.integer(description = "Tổng cột Quỹ BHYT của nhóm này (VND, làm tròn số nguyên)"),
                        "selfPay" to Schema.integer(description = "Tổng Người bệnh trả của nhóm này = cột Người bệnh cùng chi trả + cột Người bệnh tự trả (VND, làm tròn số nguyên)")
                    )
                ),
                description = "Tổng hợp theo từng đầu mục lớn (KHÔNG liệt kê từng dòng thuốc hay từng xét nghiệm lẻ)"
            )
        ),
        optionalProperties = listOf("visitDate", "totalCost", "totalBhyt", "totalSelfPay")
    )

    private val rxSchema = Schema.obj(
        properties = mapOf(
            "date" to Schema.string(description = "Ngày bác sĩ ký đơn yyyy-MM-dd"),
            "durationDays" to Schema.integer(description = "Số ngày uống thuốc của toa"),
            "followUpDate" to Schema.string(description = "Ngày hẹn tái khám yyyy-MM-dd nếu có ghi trên đơn"),
            "text" to Schema.string(description = "Danh sách thuốc đánh số (1. Tên hàm lượng\\n   Cách dùng...)")
        ),
        optionalProperties = listOf("date", "durationDays", "followUpDate")
    )

    private fun jsonModel(modelName: String, level: ThinkingLevel, schema: Schema, maxTokens: Int): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun textModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    // Fast primary OCR model (gemini-3.5-flash-lite + MINIMAL thinking) dramatically reduces scan wait time.
    private val fastLabModel by lazy { jsonModel(FAST_OCR_MODEL, ThinkingLevel.MINIMAL, labSchema, 4096) }
    private val fallbackLabModel by lazy { jsonModel(REASONING_MODEL, ThinkingLevel.LOW, labSchema, 8192) }
    private val fastCostModel by lazy { jsonModel(FAST_OCR_MODEL, ThinkingLevel.MINIMAL, costSchema, 4096) }
    private val fallbackCostModel by lazy { jsonModel(REASONING_MODEL, ThinkingLevel.LOW, costSchema, 8192) }
    private val fastRxModel by lazy { jsonModel(FAST_OCR_MODEL, ThinkingLevel.MINIMAL, rxSchema, 2048) }
    private val fallbackRxModel by lazy { jsonModel(REASONING_MODEL, ThinkingLevel.LOW, rxSchema, 4096) }

    // Complex reasoning summary uses gemini-4-hydrogen with fast fallback.
    private val primaryTextModel by lazy { textModel(REASONING_MODEL, ThinkingLevel.LOW) }
    private val fallbackTextModel by lazy { textModel(FAST_OCR_MODEL, ThinkingLevel.MINIMAL) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    private suspend fun buildMediaContent(context: Context, uri: Uri, promptText: String): Content =
        withContext(Dispatchers.IO) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalArgumentException("Không thể đọc tệp đã chọn.")
            if (rawBytes.size > MAX_INLINE_BYTES) {
                throw IllegalArgumentException("Tệp quá lớn (>18MB). Vui lòng chọn ảnh hoặc PDF nhỏ hơn.")
            }
            val isPdf = mime.contains("pdf", ignoreCase = true)
            if (!isPdf) {
                // Single-pass downscale + JPEG compress directly into inlineData (no double bitmap decode!).
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
                if (opts.outWidth > 0 && opts.outHeight > 0) {
                    var sample = 1
                    while (max(opts.outWidth, opts.outHeight) / sample > OCR_IMAGE_MAX_DIM) {
                        sample *= 2
                    }
                    val bmp = BitmapFactory.decodeByteArray(
                        rawBytes,
                        0,
                        rawBytes.size,
                        BitmapFactory.Options().apply { inSampleSize = sample },
                    )
                    if (bmp != null) {
                        val out = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
                        bmp.recycle()
                        val jpegBytes = out.toByteArray()
                        return@withContext content {
                            inlineData(jpegBytes, "image/jpeg")
                            text(promptText)
                        }
                    }
                }
            }
            content {
                inlineData(rawBytes, if (mime.isNotBlank()) mime else "application/pdf")
                text(promptText)
            }
        }

    private suspend fun fetchJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content,
    ): JSONObject {
        val raw = runWithFallback(
            primary = primary,
            fallback = fallback,
            primaryTimeoutMs = OCR_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = OCR_FALLBACK_TIMEOUT_MS,
        ) { model ->
            model.generateContent(prompt).text.orEmpty()
        }
        if (raw.isBlank()) throw IllegalStateException("AI không trả về dữ liệu. Vui lòng thử lại.")
        return JSONObject(raw)
    }

    suspend fun scanLabDocument(context: Context, uri: Uri): ScannedLabBatch {
        val prompt = buildMediaContent(
            context, uri,
            "Trích xuất ngày lấy mẫu (yyyy-MM-dd) và TẤT CẢ chỉ số từ phiếu xét nghiệm y khoa tiếng Việt. " +
                "Quy tắc bắt buộc:\n" +
                "- Nếu kết quả song ngữ Việt/Anh (vd 'Âm tính/Negative', 'Dương tính/Positive', 'Vàng nhạt/Light yellow'), CHỈ lấy tiếng Việt (vd 'Âm tính').\n" +
                "- Chỉ số SG (tỷ trọng nước tiểu) giữ ĐỦ 3 số sau dấu thập phân (vd '1.000', '1.015', '1.020').\n" +
                "- Ure/Creatinine ưu tiên đơn vị mmol/L hoặc µmol/L (bỏ dòng mg/dL trùng).\n" +
                "- Phân biệt đúng AST (SGOT) và ALT (SGPT).\n" +
                "- Nếu khoảng tham chiếu có cả Nam và Nữ, giữ nguyên dạng 'Nam: ...; Nữ: ...'.\n" +
                "- Nhóm: 'Sinh hóa', 'Công thức máu', hoặc 'Nước tiểu'. Không bịa số mờ."
        )
        val json = fetchJson(fastLabModel, fallbackLabModel, prompt)
        val dateRaw = json.optString("sampleDate", "")
        val date = HealthAnalytics.parseToIsoDate(dateRaw) ?: HealthAnalytics.todayIso()
        val arr = json.optJSONArray("items")
        val items = mutableListOf<ScannedLabItem>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val n = HealthAnalytics.canonicalLabName(o.optString("name"))
                val rawV = o.optString("value").trim()
                if (n.isBlank() || rawV.isBlank()) continue
                val num = if (Regex("^[\\d.,]+\\s*\\*?$").matches(rawV)) HealthAnalytics.parseNumber(rawV) else null
                val cleanV = HealthAnalytics.formatLabValue(n, num, rawV)
                items += ScannedLabItem(
                    name = n,
                    valueText = cleanV,
                    unit = o.optString("unit").trim(),
                    refRange = HealthAnalytics.vietnameseOnly(o.optString("refRange").trim()),
                    groupName = HealthAnalytics.inferLabGroup(n, o.optString("groupName")),
                )
            }
        }
        if (items.isEmpty()) throw IllegalStateException("Không đọc được chỉ số xét nghiệm nào từ tệp này.")
        return ScannedLabBatch(date, items)
    }

    suspend fun scanCostDocument(context: Context, uri: Uri): ScannedCostBatch {
        val prompt = buildMediaContent(
            context, uri,
            "Trích xuất bảng kê chi phí KCB (01/KBCB) hoặc hóa đơn mua thuốc tiếng Việt. KHÔNG liệt kê từng thuốc/xét nghiệm lẻ.\n" +
                "- visitDate: yyyy-MM-dd (ngày kết thúc khám/điều trị hoặc ngày mua thuốc).\n" +
                "- Đọc 3 số tổng kết cuối bảng kê (VND nguyên, làm tròn nếu có lẻ thập phân):\n" +
                "  * totalCost = 'Tổng chi phí lần khám bệnh/ cả đợt điều trị'\n" +
                "  * totalBhyt = 'Quỹ BHYT thanh toán'\n" +
                "  * totalSelfPay = 'Người bệnh trả' (tổng của cùng chi trả + các khoản phải trả khác)\n" +
                "- categories: chỉ cộng tổng theo 5 đầu mục lớn (0=Khám bệnh, 1=Xét nghiệm, 2=Chẩn đoán hình ảnh/CLS/thủ thuật, 3=Thuốc/dịch truyền, 4=Chi phí khác):\n" +
                "  * bhyt = tổng cột 'Quỹ BHYT' của đầu mục đó\n" +
                "  * selfPay = tổng ('Người bệnh cùng chi trả' + 'Người bệnh tự trả') của đầu mục đó\n" +
                "- Nếu là hóa đơn nhà thuốc tự trả: isPharmacyReceipt=true, categories chỉ có 1 mục categoryIndex=3, bhyt=0, selfPay=tổng tiền.\n" +
                "Không đoán số mờ."
        )
        val json = fetchJson(fastCostModel, fallbackCostModel, prompt)
        val date = HealthAnalytics.parseToIsoDate(json.optString("visitDate")) ?: HealthAnalytics.todayIso()
        val totalCost = if (json.has("totalCost") && !json.isNull("totalCost")) json.optLong("totalCost").takeIf { it > 0 } else null
        val totalBhyt = if (json.has("totalBhyt") && !json.isNull("totalBhyt")) json.optLong("totalBhyt").takeIf { it >= 0 } else null
        val totalSelfPay = if (json.has("totalSelfPay") && !json.isNull("totalSelfPay")) json.optLong("totalSelfPay").takeIf { it >= 0 } else null
        val isRx = json.optBoolean("isPharmacyReceipt", false)

        val merged = linkedMapOf<Int, Pair<Long, Long>>() // categoryIndex -> (selfPay, bhyt)
        val arr = json.optJSONArray("categories")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val catIdx = o.optInt("categoryIndex", if (isRx) 3 else 4).coerceIn(0, 4)
                val selfPay = o.optLong("selfPay", 0L).coerceAtLeast(0L)
                val bhyt = o.optLong("bhyt", 0L).coerceAtLeast(0L)
                if (selfPay + bhyt <= 0L) continue
                val prev = merged[catIdx] ?: (0L to 0L)
                merged[catIdx] = (prev.first + selfPay) to (prev.second + bhyt)
            }
        }
        // Fallback: if footer totals exist but categories array came back empty, create one summary row.
        if (merged.isEmpty() && ((totalSelfPay ?: 0L) + (totalBhyt ?: 0L) > 0L || (totalCost ?: 0L) > 0L)) {
            val fBhyt = totalBhyt ?: 0L
            val fSelf = totalSelfPay ?: ((totalCost ?: 0L) - fBhyt).coerceAtLeast(0L)
            merged[if (isRx) 3 else 4] = fSelf to fBhyt
        }
        val items = merged.entries.sortedBy { it.key }.map { (catIdx, pair) ->
            ScannedCostItem(categoryIndex = catIdx, selfPay = pair.first, bhyt = pair.second)
        }
        if (items.isEmpty()) throw IllegalStateException("Không đọc được chi phí KCB nào từ tệp này.")
        return ScannedCostBatch(
            visitDate = date,
            totalCost = totalCost ?: items.sumOf { it.total },
            totalBhyt = totalBhyt ?: items.sumOf { it.bhyt },
            totalSelfPay = totalSelfPay ?: items.sumOf { it.selfPay },
            isPharmacyReceipt = isRx,
            items = items,
        )
    }

    suspend fun scanPrescriptionDocument(context: Context, uri: Uri): ScannedPrescription {
        val prompt = buildMediaContent(
            context, uri,
            "Trích xuất từ ảnh/PDF đơn thuốc tiếng Việt:\n" +
                "1) date: ngày bác sĩ ký đơn yyyy-MM-dd (để trống nếu không thấy).\n" +
                "2) durationDays: số ngày uống thuốc của toa (số nguyên, nếu có).\n" +
                "3) followUpDate: ngày hẹn tái khám / hẹn khám lại yyyy-MM-dd (nếu ghi trên đơn).\n" +
                "4) text: danh sách thuốc đánh số theo mẫu (kèm tổng số lượng nếu đơn có ghi):\n" +
                "1. Tên thuốc hàm lượng — 42 viên\n   Ngày X lần, mỗi lần Y viên, sau/trước ăn...\n" +
                "Không thêm lời dặn ngoài danh sách thuốc."
        )
        val json = fetchJson(fastRxModel, fallbackRxModel, prompt)
        val date = HealthAnalytics.parseToIsoDate(json.optString("date")) ?: HealthAnalytics.todayIso()
        val days = if (json.has("durationDays") && !json.isNull("durationDays")) {
            json.optInt("durationDays").takeIf { it in 1..365 }
        } else null
        val followUp = json.optString("followUpDate", "").let {
            if (it.isBlank()) null else HealthAnalytics.parseToIsoDate(it)
        }
        val text = json.optString("text").trim()
        if (text.isBlank()) throw IllegalStateException("Không đọc được danh sách thuốc từ tệp này.")
        return ScannedPrescription(date, days, followUp, text)
    }

    suspend fun streamHealthSummary(
        snapshot: HealthSnapshot,
        report: HealthAnalytics.OverviewReport,
        bpReport: HealthAnalytics.BpReport,
        onChunk: (String) -> Unit,
    ): String {
        val condition = snapshot.profile.condition.ifBlank { "Bệnh thận mạn" }
        val gender = snapshot.profile.gender.ifBlank { "Nam" }
        val summaryInput = buildString {
            appendLine("Bệnh lý theo dõi: $condition")
            appendLine("Giới tính: $gender")
            appendLine("Tuổi: ${snapshot.profile.birthYear?.let { java.time.LocalDate.now().year - it } ?: "chưa nhập"}")
            report.bmi?.let { appendLine("BMI: ${HealthAnalytics.formatDecimal(it)} (${report.bmiLabel})") }
            report.egfrLatest?.let { appendLine("eGFR mới nhất: ${it.textValue} ${it.unit} (${report.ckdStage ?: ""}) ngày ${it.date}") }
            bpReport.last30Days?.let { appendLine("Huyết áp TB 30 ngày: ${it.avgSys}/${it.avgDia} mmHg, nhịp ${it.avgPulse ?: "-"} (${it.count} lần đo)") }
            bpReport.last7Days?.let { appendLine("Huyết áp TB 7 ngày: ${it.avgSys}/${it.avgDia} mmHg") }
            val latestLabs = snapshot.labRecords.groupBy { it.name }.values.mapNotNull { list -> list.maxByOrNull { it.date } }
                .take(12)
            if (latestLabs.isNotEmpty()) {
                appendLine("Các chỉ số xét nghiệm mới nhất:")
                latestLabs.forEach {
                    val v = HealthAnalytics.formatLabValue(it.name, it.numericValue, it.textValue)
                    val ref = HealthAnalytics.resolveGenderRefRange(it.refRange, gender)
                    appendLine("- ${it.name}: $v ${it.unit} (BT $gender: $ref)")
                }
            }
            snapshot.prescriptions.maxByOrNull { it.date }?.let {
                appendLine("Đơn thuốc gần nhất (${it.date}):")
                appendLine(it.text.take(1000))
            }
        }
        val promptText = "Bạn là trợ lý phân tích dữ liệu sức khỏe $condition (KHÔNG thay thế bác sĩ). " +
            "Dựa trên dữ liệu theo dõi dưới đây, hãy viết một nhận định ngắn gọn bằng tiếng Việt (tối đa 5 ý gạch đầu dòng, súc tích, dễ hiểu) gồm: " +
            "1) Điểm tích cực, 2) Điểm cần lưu ý khi tái khám, 3) 2-3 câu hỏi cụ thể nên hỏi bác sĩ, " +
            "4) Nhắc nhở chế độ ăn uống/sinh hoạt sát với chỉ số hiện tại. Không tự đề xuất đổi liều thuốc.\n\n$summaryInput"
        return runWithFallback(
            primary = primaryTextModel,
            fallback = fallbackTextModel,
            primaryTimeoutMs = SUMMARY_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = SUMMARY_FALLBACK_TIMEOUT_MS,
        ) { model ->
            val sb = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onChunk(sb.toString())
                }
            }
            sb.toString()
        }
    }
}
