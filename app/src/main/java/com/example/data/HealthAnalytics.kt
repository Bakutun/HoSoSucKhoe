package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object HealthAnalytics {

    val COST_CATEGORIES = listOf(
        "Tiền khám",
        "Tiền xét nghiệm",
        "Tiền CLS khác",
        "Tiền thuốc",
        "Chi phí khác"
    )

    val LAB_GROUPS = listOf("Sinh hóa", "Công thức máu", "Nước tiểu")

    val CHRONIC_CONDITIONS = listOf(
        "Bệnh thận mạn",
        "Tiểu đường",
        "Tăng huyết áp",
        "Tim mạch",
        "Gan mật",
        "Gout / Xương khớp",
        "Bệnh mạn tính khác",
    )

    data class LabRef(val unit: String, val refRange: String, val defaultGroup: String = "Sinh hóa")

    val STANDARD_LAB_REFS: Map<String, LabRef> = linkedMapOf(
        "eGFR" to LabRef("mL/ph/1,73m²", ">=90", "Sinh hóa"),
        "Creatinine" to LabRef("µmol/L", "Nam: 62-106; Nữ: 44-80", "Sinh hóa"),
        "Urea" to LabRef("mmol/L", "1.7-8.3", "Sinh hóa"),
        "Kali" to LabRef("mmol/L", "3.4-4.5", "Sinh hóa"),
        "Natri" to LabRef("mmol/L", "136-146", "Sinh hóa"),
        "Acid uric" to LabRef("µmol/L", "Nam: 202-416; Nữ: 142-339", "Sinh hóa"),
        "Glucose" to LabRef("mmol/L", "3.9-5.6", "Sinh hóa"),
        "HbA1c" to LabRef("%", "<5.7", "Sinh hóa"),
        "LDL" to LabRef("mmol/L", "<3.4", "Sinh hóa"),
        "GGT" to LabRef("U/L", "Nam: <60; Nữ: <40", "Sinh hóa"),
        "AST" to LabRef("U/L", "Nam: <40; Nữ: <32", "Sinh hóa"),
        "ALT" to LabRef("U/L", "Nam: <41; Nữ: <33", "Sinh hóa"),
        "Hb" to LabRef("g/L", "Nam: 130-170; Nữ: 120-160", "Công thức máu"),
        "HCT" to LabRef("%", "Nam: 40-50; Nữ: 36-44", "Công thức máu"),
        "ACR niệu" to LabRef("mg/mmol", "<2.5", "Nước tiểu"),
        "SG" to LabRef("", "1.005-1.030", "Nước tiểu"),
    )

    private val isoFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun todayIso(): String = LocalDate.now().format(isoFmt)

    fun formatVnDate(iso: String): String {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(iso.trim()) ?: return iso
        return "${m.groupValues[3]}/${m.groupValues[2]}/${m.groupValues[1]}"
    }

    fun formatShortVnDate(iso: String): String {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(iso.trim()) ?: return iso
        return "${m.groupValues[3]}/${m.groupValues[2]}"
    }

    fun parseToIsoDate(input: String): String? {
        val trimmed = input.trim()
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed)) {
            return runCatching { LocalDate.parse(trimmed, isoFmt).format(isoFmt) }.getOrNull()
        }
        val m = Regex("^(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})$").find(trimmed) ?: return null
        val d = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        val y = m.groupValues[3].toIntOrNull() ?: return null
        return runCatching { LocalDate.of(y, mo, d).format(isoFmt) }.getOrNull()
    }

    fun parseNumber(raw: String): Double? {
        val cleaned = raw.trim().replace("*", "").replace(",", ".")
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun formatMoney(amount: Long): String {
        val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))
        return "${nf.format(amount)} đ"
    }

    fun formatDecimal(v: Double, maxDecimals: Int = 1): String {
        val formatted = if (v == v.toLong().toDouble()) {
            v.toLong().toString()
        } else {
            String.format(Locale.US, "%.${maxDecimals}f", v).trimEnd('0').trimEnd('.')
        }
        return formatted
    }

    // --- Lab normalization & status ---
    private val cbcRegex = Regex("^(WBC|NEU|LYM|MONO|EOS|BASO|LUC|IG|RBC|Hb|HCT|MCV|MCH|MCHC|CHCM|RDW|HDW|CH|MDW|NRBC|PLT|MPV|PDW)\\b", RegexOption.IGNORE_CASE)
    private val uriRegex = Regex("niệu|^(COLOR|CLARITY|GLU|BIL|KET|SG|pH|Alb/Cre|PRO|URO|NIT|LEU|BLOOD)\\b", RegexOption.IGNORE_CASE)

    fun isSgMetric(name: String): Boolean =
        Regex("^SG\\b|tỷ trọng", RegexOption.IGNORE_CASE).containsMatchIn(name.trim())

    /**
     * Format a lab result value cleanly:
     * - Urine SG (Specific Gravity) ALWAYS keeps exactly 3 decimal places (e.g. 1.000, 1.015).
     * - Bilingual qualitative text keeps only Vietnamese (e.g. "Âm tính/Negative" -> "Âm tính").
     */
    fun formatLabValue(name: String, numeric: Double?, rawText: String): String {
        val cleaned = vietnameseOnly(rawText)
        if (numeric != null) {
            return if (isSgMetric(name)) {
                String.format(Locale.US, "%.3f", numeric)
            } else {
                formatDecimal(numeric, 2)
            }
        }
        return cleaned
    }

    /**
     * Keep only the Vietnamese portion when a lab slip prints bilingual values
     * such as "Âm tính/Negative", "Negative / Âm tính", "Vàng nhạt/Light yellow".
     */
    fun vietnameseOnly(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed

        // Direct English qualitative fallback dictionary if only English appears
        val enOnlyMap = mapOf(
            "negative" to "Âm tính",
            "positive" to "Dương tính",
            "normal" to "Bình thường",
            "trace" to "Vết",
            "clear" to "Trong",
            "cloudy" to "Đục",
            "turbid" to "Đục",
            "yellow" to "Vàng",
            "light yellow" to "Vàng nhạt",
            "pale yellow" to "Vàng nhạt",
            "straw" to "Vàng rơm",
            "amber" to "Vàng sẫm",
            "red" to "Đỏ",
        )
        enOnlyMap[trimmed.lowercase()]?.let { return it }

        if (trimmed.contains("/")) {
            val parts = trimmed.split("/").map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size == 2) {
                val hasVn: (String) -> Boolean = { s ->
                    Regex("[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴÈÉẸẺẼÊỀẾỆỂỄÌÍỊỈĨÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠÙÚỤỦŨƯỪỨỰỬỮỲÝỴỶỸĐ]|tính|bình thường|trong|đục|vàng|đỏ|vết|nhạt|sẫm", RegexOption.IGNORE_CASE)
                        .containsMatchIn(s)
                }
                val vn0 = hasVn(parts[0])
                val vn1 = hasVn(parts[1])
                if (vn0 && !vn1) return parts[0]
                if (vn1 && !vn0) return parts[1]
                // If one is a known English word and the other is not
                val en0 = parts[0].lowercase() in enOnlyMap
                val en1 = parts[1].lowercase() in enOnlyMap
                if (en0 && !en1) return parts[1]
                if (en1 && !en0) return parts[0]
            }
        }
        return trimmed
    }

    /**
     * Extract only the reference range corresponding to the patient's gender ("Nam" or "Nữ")
     * when a reference string includes both (e.g. "Nam: 62-106; Nữ: 44-80" or "Nam <40 / Nữ <32").
     */
    fun resolveGenderRefRange(refRange: String, gender: String): String {
        val raw = vietnameseOnly(refRange).trim()
        if (raw.isEmpty()) return ""
        val isFemale = gender.equals("Nữ", ignoreCase = true)

        // Match patterns like "Nam: 62-106; Nữ: 44-80" or "Nam <40 / Nữ <32" or "Male: ... Female: ..."
        val maleMatch = Regex("(?:^|[;,/\\s])(?:Nam|Male|M)\\s*[:=]?\\s*([<>≤≥]?\\s*[\\d.,]+(?:\\s*[-–]\\s*[\\d.,]+)?)", RegexOption.IGNORE_CASE).find(raw)
        val femaleMatch = Regex("(?:^|[;,/\\s])(?:Nữ|Female|F)\\s*[:=]?\\s*([<>≤≥]?\\s*[\\d.,]+(?:\\s*[-–]\\s*[\\d.,]+)?)", RegexOption.IGNORE_CASE).find(raw)

        if (maleMatch != null && femaleMatch != null) {
            val chosen = if (isFemale) femaleMatch.groupValues[1] else maleMatch.groupValues[1]
            return chosen.trim()
        }
        if (isFemale && femaleMatch != null) return femaleMatch.groupValues[1].trim()
        if (!isFemale && maleMatch != null) return maleMatch.groupValues[1].trim()

        // Strip trailing/leading gender label if only one exists
        return raw.replace(Regex("^(?:Nam|Nữ|Male|Female)\\s*[:=]\\s*", RegexOption.IGNORE_CASE), "").trim()
    }

    /**
     * Format a reference range for concise Vietnamese display (e.g. "63.3-166.2" -> "63.3 - 166.2").
     */
    fun formatRefRangeForDisplay(refRange: String): String {
        val trimmed = refRange.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .replace(Regex("\\s*[-–]\\s*"), " - ")
            .replace(Regex("^<=\\s*"), "≤ ")
            .replace(Regex("^>=\\s*"), "≥ ")
            .replace(Regex("^<\\s*"), "< ")
            .replace(Regex("^>\\s*"), "> ")
            .trim()
    }

    /**
     * Normalize free text (accents, casing, repeated whitespace) for duplicate detection.
     */
    fun normalizeDuplicateKey(raw: String): String {
        return java.text.Normalizer.normalize(raw.trim(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun isSameLabValue(
        existingNumeric: Double?,
        existingText: String,
        newName: String,
        newNumeric: Double?,
        newFormattedText: String,
    ): Boolean {
        if (existingNumeric != null && newNumeric != null) {
            return abs(existingNumeric - newNumeric) < 1e-9
        }
        val oldNorm = formatLabValue(newName, existingNumeric, existingText).lowercase(Locale.ROOT).trim()
        val newNorm = newFormattedText.lowercase(Locale.ROOT).trim()
        return oldNorm == newNorm
    }

    fun canonicalLabName(raw: String): String {
        val n = raw.replace(" [Máu]", "")
            .replace(" (Micro Albumin Urine)", "")
            .replace(Regex("^[.\\-\\s]+"), "")
            .replace(Regex("^(Định lượng|Đo hoạt độ|Tổng phân tích)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val mapping = listOf(
            Regex("^e\\s*GFR", RegexOption.IGNORE_CASE) to "eGFR",
            Regex("^Ur[eê]a?\\b", RegexOption.IGNORE_CASE) to "Urea",
            Regex("^Creatinine?(\\s*\\(máu\\))?$", RegexOption.IGNORE_CASE) to "Creatinine",
            Regex("^(AST|SGOT)\\b", RegexOption.IGNORE_CASE) to "AST",
            Regex("^(ALT|SGPT)\\b", RegexOption.IGNORE_CASE) to "ALT",
            Regex("^GGT\\b", RegexOption.IGNORE_CASE) to "GGT",
            Regex("^Kali", RegexOption.IGNORE_CASE) to "Kali",
            Regex("^Natri", RegexOption.IGNORE_CASE) to "Natri",
            Regex("uric", RegexOption.IGNORE_CASE) to "Acid uric",
            Regex("hba1c", RegexOption.IGNORE_CASE) to "HbA1c",
            Regex("^glucose|đường huyết", RegexOption.IGNORE_CASE) to "Glucose",
            Regex("LDL", RegexOption.IGNORE_CASE) to "LDL",
            Regex("A/C|\\bACR\\b", RegexOption.IGNORE_CASE) to "ACR niệu",
            Regex("^SG\\b|tỷ trọng", RegexOption.IGNORE_CASE) to "SG",
        )
        return mapping.firstOrNull { it.first.containsMatchIn(n) }?.second ?: n
    }

    fun inferLabGroup(name: String, explicit: String? = null): String {
        if (explicit in LAB_GROUPS) return explicit!!
        STANDARD_LAB_REFS[name]?.defaultGroup?.let { return it }
        return when {
            cbcRegex.containsMatchIn(name) -> "Công thức máu"
            uriRegex.containsMatchIn(name) -> "Nước tiểu"
            else -> "Sinh hóa"
        }
    }

    fun labStatus(
        numericValue: Double?,
        textValue: String,
        refRange: String,
        gender: String = "Nam",
    ): String {
        val resolvedRef = resolveGenderRefRange(refRange, gender)
        if (resolvedRef.isBlank()) return ""
        val normalizedRef = resolvedRef.replace(",", ".")
            .replace("≤", "<=")
            .replace("≥", ">=")
            .replace(Regex("^(Bình thường|Âm tính)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        val vnText = vietnameseOnly(textValue)
        if (numericValue == null) {
            return if (Regex("^Âm tính", RegexOption.IGNORE_CASE).containsMatchIn(resolvedRef) &&
                !Regex("^Âm tính", RegexOption.IGNORE_CASE).containsMatchIn(vnText)
            ) "cao" else ""
        }
        Regex("([\\d.]+)\\s*[-–]\\s*([\\d.]+)").find(normalizedRef)?.let { m ->
            val lo = m.groupValues[1].toDoubleOrNull() ?: return@let
            val hi = m.groupValues[2].toDoubleOrNull() ?: return@let
            return when {
                numericValue < lo -> "thấp"
                numericValue > hi -> "cao"
                else -> ""
            }
        }
        Regex("^\\s*<=?\\s*([\\d.]+)").find(normalizedRef)?.let { m ->
            val hi = m.groupValues[1].toDoubleOrNull() ?: return@let
            return if (numericValue > hi) "cao" else ""
        }
        Regex("^\\s*>=?\\s*([\\d.]+)").find(normalizedRef)?.let { m ->
            val lo = m.groupValues[1].toDoubleOrNull() ?: return@let
            return if (numericValue < lo) "thấp" else ""
        }
        return ""
    }

    fun ckdStageFromEgfr(egfr: Double?): String? {
        if (egfr == null) return null
        return when {
            egfr >= 90 -> "G1"
            egfr >= 60 -> "G2"
            egfr >= 45 -> "G3a"
            egfr >= 30 -> "G3b"
            egfr >= 15 -> "G4"
            else -> "G5"
        }
    }

    fun latestLab(labs: List<LabRecord>, name: String): LabRecord? =
        labs.filter { it.name.equals(name, ignoreCase = true) }
            .maxByOrNull { it.date }

    // --- Blood Pressure Analytics ---
    data class BpStat(
        val count: Int,
        val avgSys: Int,
        val avgDia: Int,
        val avgPulse: Int?,
        val fromDate: String,
        val toDate: String,
    )

    data class BpPeriodStat(
        val label: String,
        val stat: BpStat?,
        val level: String,
        val deltaSys: Int?,
        val deltaDia: Int?,
    )

    data class BpReport(
        val last30Days: BpStat?,
        val last7Days: BpStat?,
        val betweenLastTwoRx: BpStat?,
        val perRxPeriods: List<BpPeriodStat>,
        val bullets: List<String>,
        val highCount30: Int,
        val lowCount30: Int,
        val fastPulseCount30: Int,
    )

    fun bpStat(list: List<BpRecord>): BpStat? {
        if (list.isEmpty()) return null
        val sorted = list.sortedBy { it.date + it.timeLabel }
        val pulses = sorted.mapNotNull { it.pulse }
        return BpStat(
            count = sorted.size,
            avgSys = sorted.map { it.systolic }.average().roundToInt(),
            avgDia = sorted.map { it.diastolic }.average().roundToInt(),
            avgPulse = if (pulses.isNotEmpty()) pulses.average().roundToInt() else null,
            fromDate = sorted.first().date,
            toDate = sorted.last().date,
        )
    }

    fun bpLevel(stat: BpStat): String = when {
        stat.avgSys >= 135 || stat.avgDia >= 85 -> "cao hơn ngưỡng tăng huyết áp tại nhà (135/85)"
        stat.avgSys < 95 || stat.avgDia < 60 -> "thấp"
        stat.avgSys >= 120 || stat.avgDia >= 80 -> "dưới 135/85 nhưng chưa đạt tối ưu (<120/80)"
        else -> "trong vùng tối ưu (<120/80)"
    }

    fun bpStatText(stat: BpStat?): String {
        if (stat == null) return "Chưa có số đo"
        val pulse = stat.avgPulse?.toString() ?: "–"
        return "${stat.avgSys}/${stat.avgDia} mmHg • nhịp $pulse (${stat.count} lần, ${formatShortVnDate(stat.fromDate)}–${formatShortVnDate(stat.toDate)})"
    }

    private fun isMorning(r: BpRecord): Boolean {
        if (r.timeLabel.equals("Sáng", ignoreCase = true)) return true
        val hour = Regex("^(\\d{1,2})").find(r.timeLabel)?.groupValues?.get(1)?.toIntOrNull()
        return hour != null && hour < 12
    }

    fun computeBpReport(bpRecords: List<BpRecord>, prescriptions: List<PrescriptionRecord>): BpReport {
        val sortedBp = bpRecords.sortedBy { it.date + it.timeLabel }
        if (sortedBp.isEmpty()) {
            return BpReport(null, null, null, emptyList(), emptyList(), 0, 0, 0)
        }
        val lastDate = runCatching { LocalDate.parse(sortedBp.last().date, isoFmt) }.getOrNull() ?: LocalDate.now()
        val start30 = lastDate.minusDays(29).format(isoFmt)
        val start7 = lastDate.minusDays(6).format(isoFmt)
        val m30 = sortedBp.filter { it.date >= start30 }
        val w7 = sortedBp.filter { it.date >= start7 }
        val stat30 = bpStat(m30)
        val stat7 = bpStat(w7)

        val sortedRx = prescriptions.sortedBy { it.date }
        val between = if (sortedRx.size >= 2) {
            val a = sortedRx[sortedRx.size - 2].date
            val b = sortedRx[sortedRx.size - 1].date
            bpStat(sortedBp.filter { it.date >= a && it.date < b })
        } else null

        var prev: BpStat? = null
        val periods = sortedRx.mapIndexed { idx, rx ->
            val next = sortedRx.getOrNull(idx + 1)
            val subset = sortedBp.filter { it.date >= rx.date && (next == null || it.date < next.date) }
            val s = bpStat(subset)
            val dSys = if (s != null && prev != null) s.avgSys - prev!!.avgSys else null
            val dDia = if (s != null && prev != null) s.avgDia - prev!!.avgDia else null
            if (s != null) prev = s
            val lbl = "Đơn ${formatVnDate(rx.date)}${if (next != null) " – ${formatVnDate(next.date)}" else " – nay"}"
            BpPeriodStat(lbl, s, s?.let { bpLevel(it) } ?: "", dSys, dDia)
        }

        val high = m30.count { it.systolic >= 135 || it.diastolic >= 85 }
        val low = m30.count { it.systolic < 95 || it.diastolic < 60 }
        val fast = m30.count { (it.pulse ?: 0) > 100 }
        val bullets = mutableListOf<String>()
        if (stat7 != null) {
            bullets += "7 ngày cuối có số đo: ${stat7.avgSys}/${stat7.avgDia} mmHg, ${bpLevel(stat7)}."
        }
        if (stat30 != null) {
            bullets += "30 ngày: $high/${stat30.count} lần ≥135/85, $low lần thấp (<95/60), $fast lần nhịp >100."
        }
        val amStat = bpStat(m30.filter { isMorning(it) })
        val pmStat = bpStat(m30.filter { !isMorning(it) })
        if (amStat != null && pmStat != null) {
            val extra = if (amStat.avgSys - pmStat.avgSys >= 10) " Buổi sáng cao hơn rõ, nên trao đổi với bác sĩ về giờ uống thuốc." else ""
            bullets += "Sáng ${amStat.avgSys}/${amStat.avgDia}, chiều/tối ${pmStat.avgSys}/${pmStat.avgDia}.$extra"
        }
        if ((stat30?.avgDia ?: 0) >= 80) {
            bullets += "Tâm trương TB ≥80 mmHg: nên hỏi bác sĩ về mục tiêu huyết áp bảo vệ thận."
        }
        if (low > 0) {
            bullets += "Nếu lúc huyết áp thấp có chóng mặt, choáng váng, hãy báo bác sĩ sớm. Không tự giảm thuốc."
        }
        return BpReport(stat30, stat7, between, periods, bullets, high, low, fast)
    }

    // --- Prescription Drug Parser & Diff Engine (exact DR classes from HTML) ---
    private data class DrugRule(val pattern: Regex, val key: String, val drugClass: String)

    private val drugRules = listOf(
        DrugRule(Regex("irbesartan|aprovel", RegexOption.IGNORE_CASE), "irbesartan", "arb"),
        DrugRule(Regex("losartan|valsartan|telmisartan|candesartan", RegexOption.IGNORE_CASE), "", "arb"),
        DrugRule(Regex("carvedilol", RegexOption.IGNORE_CASE), "carvedilol", "beta"),
        DrugRule(Regex("bisoprolol|metoprolol|nebivolol", RegexOption.IGNORE_CASE), "", "beta"),
        DrugRule(Regex("atorvastatin", RegexOption.IGNORE_CASE), "atorvastatin", "statin"),
        DrugRule(Regex("rosuvastatin|simvastatin", RegexOption.IGNORE_CASE), "", "statin"),
        DrugRule(Regex("dapagliflozin|forxiga", RegexOption.IGNORE_CASE), "dapagliflozin", "sglt"),
        DrugRule(Regex("empagliflozin|jardiance", RegexOption.IGNORE_CASE), "empagliflozin", "sglt"),
        DrugRule(Regex("silymarin|livosil", RegexOption.IGNORE_CASE), "silymarin", "gan"),
        DrugRule(Regex("phospholipid|livolin", RegexOption.IGNORE_CASE), "phospholipid", "gan"),
        DrugRule(Regex("amlodipin|norvasc|nifedipin|lercanidipin", RegexOption.IGNORE_CASE), "", "ccb"),
        DrugRule(Regex("metformin|glucophage", RegexOption.IGNORE_CASE), "metformin", "dm"),
        DrugRule(Regex("omeprazol|losec", RegexOption.IGNORE_CASE), "omeprazol", "ppi"),
        DrugRule(Regex("esomeprazol|nexium", RegexOption.IGNORE_CASE), "esomeprazol", "ppi"),
        DrugRule(Regex("pantoprazol|controloc", RegexOption.IGNORE_CASE), "pantoprazol", "ppi"),
        DrugRule(Regex("furosemid|lasix", RegexOption.IGNORE_CASE), "furosemid", "diuretic"),
        DrugRule(Regex("allopurinol|zyloric", RegexOption.IGNORE_CASE), "allopurinol", "gout"),
        DrugRule(Regex("febuxostat|uloric", RegexOption.IGNORE_CASE), "febuxostat", "gout"),
        DrugRule(Regex("paracetamol|acetaminophen|efferalgan|hapacol", RegexOption.IGNORE_CASE), "paracetamol", "pain"),
    )

    data class ParsedMed(
        val name: String,
        val key: String,
        val drugClass: String,
        val mg: Double?,
        val dailyMg: Double?,
        val shortHow: String,
    )

    enum class MedChangeKind { NONE, NEW, REMOVED, SWAP_CLASS, DOSE_UP, DOSE_DOWN, VARIANT, HOW_CHANGED }

    data class MedDiffRow(
        val displayName: String,
        val subtitle: String,
        val tag: String,
        val reason: String,
        val kind: MedChangeKind,
    )

    fun parseMeds(rawText: String): List<ParsedMed> {
        data class MutableMed(val name: String, val key: String, val cls: String, val mg: Double?, var how: String = "")
        val list = mutableListOf<MutableMed>()
        for (line in rawText.lines()) {
            val m = Regex("^\\s*\\d{1,2}\\s*[.)]\\s*(.+)").find(line)
            if (m != null) {
                val cleaned = stripQuantitySuffix(m.groupValues[1])
                val rule = drugRules.firstOrNull { it.pattern.containsMatchIn(cleaned) }
                val stMatch = Regex("([\\d.,]+)\\s*(mcg|mg|g)\\b", RegexOption.IGNORE_CASE).find(cleaned)
                val mg = stMatch?.let {
                    val base = parseNumber(it.groupValues[1]) ?: return@let null
                    when (it.groupValues[2].lowercase()) {
                        "g" -> base * 1000.0
                        "mcg" -> base * 0.001
                        else -> base
                    }
                }
                val key = rule?.key?.takeIf { it.isNotEmpty() }
                    ?: (Regex("^\\S+").find(cleaned)?.value ?: cleaned).lowercase()
                list += MutableMed(cleaned, key, rule?.drugClass.orEmpty(), mg)
            } else if (list.isNotEmpty() && line.isNotBlank()) {
                list.last().how += " " + line.trim()
            }
        }
        return list.map { med ->
            val nMatch = Regex("(\\d+)\\s*lần", RegexOption.IGNORE_CASE).find(med.how)
            val qMatch = Regex("mỗi lần\\s*([\\d/.,½]+)\\s*(\\S+?)(?=[,\\s]|$)", RegexOption.IGNORE_CASE).find(med.how)
            val wMatch = Regex("(sau|trước|trong)\\s+(ăn|khi)[^.]*", RegexOption.IGNORE_CASE).find(med.how)
            val dose = qMatch?.groupValues?.get(1)?.let { qStr ->
                when {
                    qStr == "½" -> 0.5
                    qStr.contains("/") -> {
                        val parts = qStr.split("/")
                        val a = parts.getOrNull(0)?.toDoubleOrNull()
                        val b = parts.getOrNull(1)?.toDoubleOrNull()
                        if (a != null && b != null && b != 0.0) a / b else null
                    }
                    else -> parseNumber(qStr)
                }
            }
            val times = nMatch?.groupValues?.get(1)?.toIntOrNull()
            val daily = if (med.mg != null && dose != null && times != null) med.mg * dose * times else null
            val shortHow = if (qMatch != null && times != null) {
                val qty = if (qMatch.groupValues[1] == "1/2") "½" else qMatch.groupValues[1]
                "$qty ${qMatch.groupValues[2]} × $times lần" + (wMatch?.let { ", ${it.value}" } ?: "")
            } else med.how.trim()
            ParsedMed(med.name, med.key, med.cls, med.mg, daily, shortHow)
        }
    }

    private val qtySuffixRegex = Regex(
        "(?:\\s*[—–\\-,]\\s*(?:SL|số lượng)\\s*[:=]?\\s*|\\s*[—–\\-,]\\s*|\\s*\\(\\s*|\\s+)([\\d.,]+)\\s*(viên|gói|ống|chai|hộp|vỉ|v)\\s*\\)?\\s*$",
        RegexOption.IGNORE_CASE,
    )
    private val qtyInlineRegex = Regex(
        "(?:số lượng|SL)\\s*[:=]?\\s*([\\d.,]+)\\s*(viên|gói|ống|chai|hộp|vỉ|v)\\b",
        RegexOption.IGNORE_CASE,
    )

    private fun stripQuantitySuffix(rawHeader: String): String =
        rawHeader.replace(qtySuffixRegex, "").trim().trimEnd('-', '–', '—', ',')

    private fun normalizeUnit(u: String): String = when (u.lowercase(Locale.ROOT)) {
        "v", "vien", "viên" -> "viên"
        "goi", "gói" -> "gói"
        "ong", "ống" -> "ống"
        "chai" -> "chai"
        "hop", "hộp" -> "hộp"
        "vi", "vỉ" -> "vỉ"
        else -> u.trim().lowercase(Locale.ROOT)
    }

    private fun extractMedMatchKey(displayName: String): String {
        val rule = drugRules.firstOrNull { it.pattern.containsMatchIn(displayName) }
        if (rule != null && rule.key.isNotEmpty()) return rule.key
        val stripped = displayName
            .replace(Regex("[\\d.,]+\\s*(mcg|mg|g|ml|iu)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\b(stada|traphaco|dhm|tvp|agimexpharm|hataphar|imexpharm|pymepharco|dhg|tablet|cap|capsule)\\b", RegexOption.IGNORE_CASE), " ")
            .trim()
        return normalizeDuplicateKey(stripped)
            .split(" ")
            .firstOrNull { it.length >= 3 }
            ?: normalizeDuplicateKey(displayName)
    }

    data class RxMergeEntry(
        val name: String,
        val matchKey: String,
        var qty: Double?,
        var qtyUnit: String,
        val howLines: MutableList<String>,
    )

    data class RxMergeResult(
        val mergedText: String,
        val addedCount: Int,
        val mergedCount: Int,
    )

    private fun parseMergeEntries(rawText: String): List<RxMergeEntry> {
        val entries = mutableListOf<RxMergeEntry>()
        for (rawLine in rawText.lines()) {
            val line = rawLine.trimEnd()
            if (line.isBlank()) continue
            val m = Regex("^\\s*\\d{1,2}\\s*[.)]\\s*(.+)").find(line)
            if (m != null) {
                val body = m.groupValues[1].trim()
                val qMatch = qtySuffixRegex.find(body)
                val qty = qMatch?.groupValues?.get(1)?.let { parseNumber(it) }
                val unit = qMatch?.groupValues?.get(2)?.let { normalizeUnit(it) }.orEmpty()
                val cleanName = stripQuantitySuffix(body)
                entries += RxMergeEntry(
                    name = cleanName,
                    matchKey = extractMedMatchKey(cleanName),
                    qty = qty,
                    qtyUnit = unit,
                    howLines = mutableListOf(),
                )
            } else if (entries.isNotEmpty()) {
                val last = entries.last()
                val qSub = qtyInlineRegex.find(line)
                if (qSub != null && last.qty == null) {
                    last.qty = parseNumber(qSub.groupValues[1])
                    last.qtyUnit = normalizeUnit(qSub.groupValues[2])
                } else {
                    last.howLines += line.trim()
                }
            }
        }
        return entries
    }

    /**
     * Merge an additional prescription (e.g. bought-out pharmacy slip) into an existing
     * prescription on the same date:
     * - If an active ingredient / brand name already exists, sum its quantity.
     * - Otherwise append it to the same numbered list (never creating a duplicate same-day card).
     */
    fun mergePrescriptionTexts(existingText: String, newText: String): RxMergeResult {
        val base = parseMergeEntries(existingText).toMutableList()
        val incoming = parseMergeEntries(newText)
        if (base.isEmpty() || incoming.isEmpty()) {
            val combined = listOf(existingText.trim(), newText.trim()).filter { it.isNotBlank() }.joinToString("\n")
            return RxMergeResult(combined, addedCount = incoming.size.coerceAtLeast(1), mergedCount = 0)
        }
        var added = 0
        var merged = 0
        for (item in incoming) {
            val existing = base.firstOrNull { it.matchKey == item.matchKey }
            if (existing != null) {
                val oldQty = existing.qty
                val newQty = item.qty
                if (oldQty != null && newQty != null) {
                    existing.qty = oldQty + newQty
                    if (existing.qtyUnit.isBlank()) existing.qtyUnit = item.qtyUnit
                } else if (oldQty == null && newQty != null) {
                    existing.qty = newQty
                    existing.qtyUnit = item.qtyUnit
                }
                if (existing.howLines.isEmpty() && item.howLines.isNotEmpty()) {
                    existing.howLines.addAll(item.howLines)
                }
                merged++
            } else {
                base += item
                added++
            }
        }
        val rendered = base.mapIndexed { idx, entry ->
            val qtySuffix = entry.qty?.let { q ->
                val u = entry.qtyUnit.ifBlank { "viên" }
                " — ${formatDecimal(q)} $u"
            }.orEmpty()
            val header = "${idx + 1}. ${entry.name}$qtySuffix"
            if (entry.howLines.isEmpty()) header
            else buildString {
                append(header)
                entry.howLines.forEach { append("\n   ").append(it) }
            }
        }.joinToString("\n")
        return RxMergeResult(rendered, addedCount = added, mergedCount = merged)
    }

    private fun reasonForClass(
        drugClass: String,
        rxDate: String,
        labs: List<LabRecord>,
        bpRecords: List<BpRecord>,
    ): String {
        fun trend(metric: String, suffix: String = ""): String {
            val vals = labs.filter { it.name.equals(metric, ignoreCase = true) && it.date <= rxDate }
                .sortedBy { it.date }
                .takeLast(2)
            return if (vals.isNotEmpty()) "$metric ${vals.joinToString(" → ") { it.textValue }}$suffix" else ""
        }
        val recentBp = bpRecords.filter { it.date <= rxDate }.sortedBy { it.date }.takeLast(14)
        val bpText = if (recentBp.isNotEmpty()) {
            val s = recentBp.map { it.systolic }.average().roundToInt()
            val d = recentBp.map { it.diastolic }.average().roundToInt()
            "huyết áp TB $s/$d"
        } else ""
        val (parts, base) = when (drugClass) {
            "arb" -> listOf(bpText, trend("Kali"), trend("ACR niệu")) to
                "Nhóm này chỉnh theo huyết áp, đạm niệu, kali và chức năng thận."
            "beta" -> listOf(bpText) to
                "Nhóm này chỉnh theo huyết áp và nhịp tim."
            "statin" -> listOf(trend("LDL"), trend("GGT")) to
                "Nhóm này chỉnh theo mỡ máu và men gan."
            "sglt" -> listOf(trend("eGFR"), trend("ACR niệu")) to
                "Thuốc giúp bảo vệ thận. Hồ sơ chưa cho thấy lý do thay đổi rõ ràng, nên hỏi bác sĩ."
            "gan" -> listOf(trend("GGT", " U/L")) to
                "Có thể liên quan đến men gan."
            "ccb" -> listOf(bpText) to
                "Nhóm này chỉnh theo huyết áp."
            else -> listOf(trend("eGFR")) to
                "Chưa đủ dữ liệu để phỏng đoán."
        }
        val detail = parts.filter { it.isNotBlank() }.joinToString("; ")
        return if (detail.isNotBlank()) "$base $detail" else base
    }

    fun diffPrescription(
        current: PrescriptionRecord,
        previous: PrescriptionRecord?,
        labs: List<LabRecord>,
        bpRecords: List<BpRecord>,
    ): List<MedDiffRow> {
        val nowMeds = parseMeds(current.text)
        if (nowMeds.isEmpty()) return emptyList()
        val oldMeds = previous?.let { parseMeds(it.text) }.orEmpty()
        val usedOld = mutableSetOf<ParsedMed>()
        val rows = mutableListOf<MedDiffRow>()

        for (m in nowMeds) {
            if (previous == null) {
                rows += MedDiffRow(m.name, m.shortHow, "", "", MedChangeKind.NONE)
                continue
            }
            var old = oldMeds.firstOrNull { it.key == m.key }
            var swapped = false
            if (old == null && m.drugClass.isNotEmpty()) {
                old = oldMeds.firstOrNull {
                    it.drugClass == m.drugClass && it !in usedOld && nowMeds.none { z -> z.key == it.key }
                }
                swapped = old != null
            }
            if (old == null) {
                rows += MedDiffRow(
                    m.name, m.shortHow, "Thuốc mới",
                    reasonForClass(m.drugClass, current.date, labs, bpRecords),
                    MedChangeKind.NEW
                )
                continue
            }
            usedOld += old
            when {
                swapped -> rows += MedDiffRow(
                    m.name, m.shortHow, "Đổi thuốc cùng mục đích (thay ${old.name})",
                    reasonForClass(m.drugClass, current.date, labs, bpRecords),
                    MedChangeKind.SWAP_CLASS
                )
                m.dailyMg != null && old.dailyMg != null && m.dailyMg != old.dailyMg -> {
                    val up = m.dailyMg > old.dailyMg
                    rows += MedDiffRow(
                        m.name, m.shortHow,
                        "${if (up) "Tăng" else "Giảm"} liều: ${formatDecimal(old.dailyMg)} → ${formatDecimal(m.dailyMg)} mg/ngày",
                        reasonForClass(m.drugClass, current.date, labs, bpRecords),
                        if (up) MedChangeKind.DOSE_UP else MedChangeKind.DOSE_DOWN
                    )
                }
                m.name != old.name -> rows += MedDiffRow(
                    m.name, m.shortHow, "Đổi loại/hàm lượng (thay ${old.name})",
                    reasonForClass(m.drugClass, current.date, labs, bpRecords),
                    MedChangeKind.VARIANT
                )
                m.shortHow != old.shortHow -> rows += MedDiffRow(
                    m.name, m.shortHow, "Đổi cách uống",
                    reasonForClass(m.drugClass, current.date, labs, bpRecords),
                    MedChangeKind.HOW_CHANGED
                )
                else -> rows += MedDiffRow(m.name, m.shortHow, "", "", MedChangeKind.NONE)
            }
        }
        if (previous != null) {
            for (o in oldMeds) {
                if (o !in usedOld && nowMeds.none { it.key == o.key }) {
                    rows += MedDiffRow(
                        o.name, "Không còn trong đơn này",
                        "Bỏ thuốc (hỏi bác sĩ để xác nhận)",
                        reasonForClass(o.drugClass, current.date, labs, bpRecords),
                        MedChangeKind.REMOVED
                    )
                }
            }
        }
        return rows
    }

    // --- Lab Comparison Report & Advice Engine ---
    data class LabDiffItem(
        val name: String,
        val prevValue: String,
        val prevDate: String,
        val currValue: String,
        val note: String,
        val trend: Int, // >0 better, <0 worse, 0 neutral
    )

    data class AlertItem(
        val prefix: String,
        val highlightValue: String,
        val suffix: String,
        val isAbnormal: Boolean = false,
    )

    data class OverviewReport(
        val bmi: Double?,
        val bmiLabel: String,
        val egfrLatest: LabRecord?,
        val ckdStage: String?,
        val bp7Stat: BpStat?,
        val bpAdvice: String,
        val latestDateCompared: String?,
        val latestLabDate: String?,
        val labDiffsByGroup: Map<String, List<LabDiffItem>>,
        val rxCorrelations: List<String>,
        val generalAlerts: List<AlertItem>,
        val nutritionTitle: String,
        val nutritionTips: List<String>,
        val abnormalCount: Int,
    )

    private fun refDistance(value: Double?, textVal: String, refRange: String, gender: String): Double {
        if (labStatus(value, textVal, refRange, gender).isEmpty()) return 0.0
        if (value == null) return 1.0
        val resolved = resolveGenderRefRange(refRange, gender)
        val nums = Regex("\\d+(?:\\.\\d+)?")
            .findAll(resolved.replace(",", ".").replace(Regex("^[^\\d<>]*:"), ""))
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()
        return nums.minOfOrNull { abs(value - it) } ?: 1.0
    }

    fun buildOverviewReport(snapshot: HealthSnapshot): OverviewReport {
        val p = snapshot.profile
        val gender = p.gender.ifBlank { "Nam" }
        val condition = p.condition.ifBlank { "Bệnh thận mạn" }
        val latestWeight = snapshot.weights.maxByOrNull { it.date }?.weightKg ?: p.currentWeightKg
        val height = p.heightCm
        val bmi = if (latestWeight != null && height != null && height > 0) {
            latestWeight / ((height / 100.0) * (height / 100.0))
        } else null
        val bmiLabel = when {
            bmi == null -> "Chưa đủ dữ liệu"
            bmi < 18.5 -> "Thiếu cân"
            bmi >= 23.0 -> "Trên chuẩn châu Á"
            else -> "Bình thường"
        }

        val sortedLabs = snapshot.labRecords.sortedBy { it.date }
        val dates = sortedLabs.map { it.date }.distinct()
        val trends = mutableMapOf<String, Int>()
        val groupedDiffs = linkedMapOf<String, MutableList<LabDiffItem>>()
        var latestCompared: String? = null

        if (dates.size >= 2) {
            val prevDefaultDate = dates[dates.size - 2]
            val currDate = dates.last()
            latestCompared = currDate
            for (curr in sortedLabs.filter { it.date == currDate }) {
                val prev = sortedLabs.lastOrNull { it.name == curr.name && it.date < currDate } ?: continue
                val isUrineCr = Regex("^Creatinin.*niệu", RegexOption.IGNORE_CASE).containsMatchIn(curr.name)
                val rawRef = curr.refRange.ifBlank { STANDARD_LAB_REFS[curr.name]?.refRange.orEmpty() }
                val prevDisplay = formatLabValue(prev.name, prev.numericValue, prev.textValue)
                val currDisplay = formatLabValue(curr.name, curr.numericValue, curr.textValue)
                val prevSt = labStatus(prev.numericValue, prevDisplay, rawRef, gender)
                val currSt = labStatus(curr.numericValue, currDisplay, rawRef, gender)

                var k = 0
                if (prevDisplay != currDisplay && !isUrineCr) {
                    // If BOTH previous and current values are inside the normal reference range,
                    // do NOT mark as worse/better (fixes false red AST/ALT changes inside normal range).
                    if (prevSt.isEmpty() && currSt.isEmpty()) {
                        k = 0
                    } else {
                        k = when {
                            curr.name == "eGFR" && curr.numericValue != null && prev.numericValue != null ->
                                if (curr.numericValue > prev.numericValue) 1 else -1
                            Regex("^(Creatinine|Urea|GGT|AST|ALT|ACR niệu|Acid uric|LDL|Glucose|HbA1c)$|^MAU", RegexOption.IGNORE_CASE)
                                .containsMatchIn(curr.name) && curr.numericValue != null && prev.numericValue != null ->
                                if (curr.numericValue < prev.numericValue) 1 else -1
                            else -> {
                                val dPrev = refDistance(prev.numericValue, prevDisplay, rawRef, gender)
                                val dCurr = refDistance(curr.numericValue, currDisplay, rawRef, gender)
                                when {
                                    dCurr < dPrev -> 1
                                    dCurr > dPrev -> -1
                                    else -> 0
                                }
                            }
                        }
                    }
                }
                trends[curr.name] = k
                val grp = inferLabGroup(curr.name, curr.groupName)
                if (grp != "Sinh hóa" && prevDisplay == currDisplay) continue
                val note = when {
                    k > 0 -> "tốt hơn"
                    k < 0 -> "xấu hơn"
                    prevDisplay == currDisplay -> "không đổi"
                    isUrineCr -> "không dùng đánh giá tốt/xấu"
                    currSt.isNotEmpty() -> "tương đương"
                    else -> "trong ngưỡng"
                }
                val item = LabDiffItem(
                    name = curr.name,
                    prevValue = prevDisplay,
                    prevDate = if (prev.date != prevDefaultDate) prev.date else "",
                    currValue = currDisplay,
                    note = note,
                    trend = k,
                )
                groupedDiffs.getOrPut(grp) { mutableListOf() }.add(item)
            }
        }

        val sortedRx = snapshot.prescriptions.sortedBy { it.date }
        val rxCorr = mutableListOf<String>()
        if (sortedRx.size < 2) {
            rxCorr += "Cần ít nhất 2 đơn thuốc để kết hợp phân tích thay đổi thuốc."
        } else {
            val oldM = parseMeds(sortedRx[sortedRx.size - 2].text)
            val newM = parseMeds(sortedRx[sortedRx.size - 1].text)
            val gone = oldM.filter { o -> newM.none { it.key == o.key } }
            val added = newM.filter { n -> oldM.none { it.key == n.key } }
            if (added.isNotEmpty()) rxCorr += "Thuốc mới: ${added.joinToString(", ") { it.name }}."
            if (gone.isNotEmpty()) rxCorr += "Không còn: ${gone.joinToString(", ") { it.name }}."
            for (b in newM) {
                val a = oldM.firstOrNull { it.key == b.key }
                if (a != null && a.dailyMg != null && b.dailyMg != null && a.dailyMg != b.dailyMg) {
                    rxCorr += "${b.name}: liều ${formatDecimal(a.dailyMg)} → ${formatDecimal(b.dailyMg)} mg/ngày."
                }
            }
            if (((trends["eGFR"] ?: 0) < 0 || (trends["Creatinine"] ?: 0) < 0) && gone.any { it.drugClass == "sglt" }) {
                rxCorr += "Chức năng thận xấu đi, đồng thời đơn không còn thuốc bảo vệ thận nhóm SGLT2. Nên hỏi bác sĩ sớm."
            }
            if ((trends["GGT"] ?: 0) < 0) {
                val extra = if (added.any { it.drugClass == "gan" }) ", bác sĩ có đổi thuốc hỗ trợ gan; cần xét nghiệm lại để theo dõi hiệu quả." else "."
                rxCorr += "GGT tăng$extra"
            }
            if ((trends["ACR niệu"] ?: 0) > 0 && newM.any { it.drugClass == "arb" }) {
                rxCorr += "Đạm niệu giảm và đơn vẫn duy trì thuốc nhóm ức chế thụ thể angiotensin (ARB)."
            }
            val kaliLatest = latestLab(sortedLabs, "Kali")
            if (kaliLatest != null && labStatus(kaliLatest.numericValue, kaliLatest.textValue, kaliLatest.refRange, gender) == "cao" &&
                newM.any { it.drugClass == "arb" }
            ) {
                rxCorr += "Kali cao hơn ngưỡng khi đang dùng nhóm thuốc có thể làm tăng kali: cần theo dõi sát."
            }
            if (rxCorr.isEmpty()) rxCorr += "Hai đơn gần nhất không đổi thuốc hay liều."
        }

        val from7 = LocalDate.now().minusDays(7).format(isoFmt)
        val bp7 = bpStat(snapshot.bpRecords.filter { it.date >= from7 })
        val bpAdvice = when {
            bp7 == null -> "Chưa có số đo huyết áp trong 7 ngày gần nhất."
            bp7.avgSys >= 135 || bp7.avgDia >= 85 -> "Cao hơn ngưỡng tại nhà (135/85), nên báo bác sĩ."
            bp7.avgSys < 95 -> "Khá thấp, nếu chóng mặt hoặc choáng cần báo bác sĩ sớm."
            bp7.avgSys >= 120 -> "Dưới ngưỡng cao tại nhà; mục tiêu bảo vệ tim mạch & thận thường <120/80."
            else -> "Huyết áp đang kiểm soát tốt."
        }

        val egfrLatest = latestLab(sortedLabs, "eGFR")
        val ckdStage = ckdStageFromEgfr(egfrLatest?.numericValue)

        val alerts = mutableListOf<AlertItem>()
        val egfrHistory = sortedLabs.filter { it.name == "eGFR" }
        if (egfrHistory.size >= 2 && condition.contains("thận", ignoreCase = true)) {
            val a = egfrHistory[egfrHistory.size - 2]
            val b = egfrHistory.last()
            alerts += AlertItem(
                prefix = "eGFR thay đổi ",
                highlightValue = "${formatLabValue(a.name, a.numericValue, a.textValue)} → ${formatLabValue(b.name, b.numericValue, b.textValue)}",
                suffix = " (${formatVnDate(a.date)} → ${formatVnDate(b.date)}).",
                isAbnormal = (b.numericValue ?: 99.0) < 60.0,
            )
        }
        val wtSorted = snapshot.weights.sortedBy { it.date }
        if (wtSorted.size >= 2) {
            val a = wtSorted.first()
            val b = wtSorted.last()
            val pct = (b.weightKg - a.weightKg) / a.weightKg
            val msg = when {
                pct <= -0.05 -> "sụt ký nhiều, nên báo bác sĩ"
                pct <= -0.02 -> "sụt ký nhẹ, cần theo dõi"
                pct >= 0.02 -> "tăng cân"
                else -> "duy trì ổn định"
            }
            alerts += AlertItem(
                prefix = "Cân nặng ",
                highlightValue = "${formatDecimal(a.weightKg)} → ${formatDecimal(b.weightKg)} kg",
                suffix = ": $msg.",
                isAbnormal = pct <= -0.05,
            )
        }
        val latestLabDate = dates.lastOrNull()
        var abnormalCount = 0
        for (name in sortedLabs.map { it.name }.distinct()) {
            val x = latestLab(sortedLabs, name) ?: continue
            val displayVal = formatLabValue(x.name, x.numericValue, x.textValue)
            val rawRef = x.refRange.ifBlank { STANDARD_LAB_REFS[x.name]?.refRange.orEmpty() }
            val resolvedRef = resolveGenderRefRange(rawRef, gender)
            val displayRef = formatRefRangeForDisplay(resolvedRef)
            val st = labStatus(x.numericValue, displayVal, rawRef, gender)
            if (st.isNotEmpty()) {
                abnormalCount++
                if (name == "eGFR" && condition.contains("thận", ignoreCase = true)) continue
                val dateNote = if (latestLabDate != null && x.date != latestLabDate) " (${formatVnDate(x.date)})" else ""
                val suffix = when {
                    x.numericValue == null && Regex("^Âm tính", RegexOption.IGNORE_CASE).containsMatchIn(resolvedRef) ->
                        " (bình thường: $displayRef)$dateNote"
                    displayRef.isNotBlank() -> " $st hơn ngưỡng $displayRef$dateNote"
                    else -> " $st$dateNote"
                }
                alerts += AlertItem(
                    prefix = "$name: ",
                    highlightValue = displayVal,
                    suffix = suffix,
                    isAbnormal = true,
                )
            }
        }

        val (foodTitle, food) = when {
            condition.contains("tiểu đường", ignoreCase = true) -> {
                "Gợi ý dinh dưỡng tiểu đường" to buildList {
                    add("Ưu tiên tinh bột hấp thu chậm (gạo lứt, yến mạch, khoai lang), giảm nước ngọt, bánh kẹo và tinh bột tinh chế.")
                    add("Tăng rau xanh giàu chất xơ trước bữa ăn để hạn chế tăng đường huyết sau ăn.")
                    add("Theo dõi đường huyết đói và sau ăn 2 giờ định kỳ; hỏi bác sĩ về mục tiêu HbA1c cá nhân hóa.")
                }
            }
            condition.contains("gan", ignoreCase = true) -> {
                "Gợi ý chăm sóc gan" to buildList {
                    add("Kiêng hoàn toàn rượu bia, nước ngọt có gas và hạn chế thực phẩm chiên rán nhiều dầu mỡ.")
                    add("Không tự ý dùng thực phẩm chức năng, thuốc nam/thuốc bắc hoặc giảm đau liều cao khi chưa hỏi bác sĩ.")
                    add("Duy trì cân nặng hợp lý và vận động nhẹ 30 phút/ngày.")
                }
            }
            condition.contains("gout", ignoreCase = true) -> {
                "Gợi ý dinh dưỡng Gout" to buildList {
                    add("Hạn chế nội tạng động vật, hải sản có vỏ, thịt đỏ, nước hầm xương và rượu bia.")
                    add("Uống đủ nước (2–2,5 lít/ngày nếu không có chỉ định hạn chế nước từ bác sĩ).")
                    add("Ưu tiên rau xanh, sữa ít béo và trái cây ít đường fructose.")
                }
            }
            condition.contains("huyết áp", ignoreCase = true) || condition.contains("tim", ignoreCase = true) -> {
                "Gợi ý dinh dưỡng tim mạch & huyết áp" to buildList {
                    add("Ăn nhạt dưới 5 g muối/ngày; hạn chế nước chấm, dưa cà muối, thực phẩm chế biến sẵn.")
                    add("Ưu tiên cá, dầu thực vật, rau xanh, ngũ cốc nguyên hạt; hạn chế mỡ động vật và đồ chiên.")
                    add("Đo huyết áp sáng/tối đều đặn, uống thuốc đúng giờ và không tự ý ngưng thuốc.")
                }
            }
            else -> {
                "Gợi ý dinh dưỡng thận" to buildList {
                    val ggt = latestLab(sortedLabs, "GGT")?.numericValue
                    if (ggt != null && ggt > 40) {
                        add("Gan (GGT > 40): tránh rượu bia và đồ uống có cồn.")
                    }
                    val stageNum = ckdStage?.removePrefix("G")?.take(1)?.toIntOrNull() ?: 0
                    if (stageNum >= 3) {
                        val proteinText = if (latestWeight != null) {
                            val gDay = (latestWeight * 0.8).roundToInt()
                            val gMeal = (latestWeight * 0.8 / 3.0).roundToInt()
                            "khoảng $gDay g/ngày (~$gMeal g mỗi bữa chính)"
                        } else "0,8 g/kg/ngày (nhập cân nặng để tính chính xác)"
                        add("Đạm: $proteinText. Giai đoạn 4–5 cần bác sĩ chỉ định riêng (không áp dụng nếu đang lọc máu).")
                    } else {
                        val proteinText = if (latestWeight != null) {
                            "khoảng ${(latestWeight * 0.8).roundToInt()}–${latestWeight.roundToInt()} g/ngày"
                        } else "0,8–1 g/kg/ngày"
                        add("Đạm: $proteinText, tránh ăn quá dư đạm. Ăn đủ tinh bột, dầu thực vật để giữ cân.")
                    }
                    add("Muối: dưới 5 g/ngày. Hạn chế nước lèo, nước chấm, đồ kho, thực phẩm chế biến sẵn. Không dùng muối thay thế chứa kali.")
                    val kali = latestLab(sortedLabs, "Kali")?.numericValue
                    add(
                        when {
                            kali == null -> "Kali: chưa có kết quả, hỏi bác sĩ trước khi tự ý ăn kiêng."
                            kali > 5.0 -> "Kali ${formatDecimal(kali)} CAO: liên hệ bác sĩ sớm; tạm hạn chế chuối, cam, bơ, khoai, rau đậm màu."
                            kali > 4.5 -> "Kali ${formatDecimal(kali)} hơi cao: bớt chuối, cam, nước dừa, rau củ đậm đặc; kiểm tra lại theo lịch."
                            kali < 3.5 -> "Kali ${formatDecimal(kali)} thấp: báo bác sĩ, không tự uống viên bổ sung."
                            else -> "Kali ${formatDecimal(kali)} ổn định: chưa cần kiêng gắt trái cây và rau xanh, theo dõi định kỳ."
                        }
                    )
                }
            }
        }

        return OverviewReport(
            bmi = bmi,
            bmiLabel = bmiLabel,
            egfrLatest = egfrLatest,
            ckdStage = ckdStage,
            bp7Stat = bp7,
            bpAdvice = bpAdvice,
            latestDateCompared = latestCompared,
            latestLabDate = latestLabDate,
            labDiffsByGroup = groupedDiffs,
            rxCorrelations = rxCorr,
            generalAlerts = alerts,
            nutritionTitle = foodTitle,
            nutritionTips = food,
            abnormalCount = abnormalCount,
        )
    }

    // --- Omron CSV Parser ---
    fun parseOmronCsv(csvText: String): List<BpRecord> {
        val lines = csvText.removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
        if (lines.size < 2) return emptyList()
        val splitCsv: (String) -> List<String> = { line ->
            val out = mutableListOf<String>()
            val sb = StringBuilder()
            var inQ = false
            for (ch in line) {
                when {
                    ch == '"' -> inQ = !inQ
                    (ch == ',' || ch == ';') && !inQ -> {
                        out += sb.toString().trim()
                        sb.setLength(0)
                    }
                    else -> sb.append(ch)
                }
            }
            out += sb.toString().trim()
            out
        }
        val rows = lines.map(splitCsv)
        val headerIdx = rows.indexOfFirst { r ->
            r.any { Regex("sys|tâm thu|hatt\\(", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        }
        if (headerIdx < 0) return emptyList()
        val header = rows[headerIdx]
        val col: (Regex) -> Int = { re -> header.indexOfFirst { re.containsMatchIn(it) } }
        val dCol = col(Regex("date|ngày", RegexOption.IGNORE_CASE))
        val hCol = col(Regex("^time|^giờ|thời gian", RegexOption.IGNORE_CASE))
        val sCol = col(Regex("sys|tâm thu|hatt\\(", RegexOption.IGNORE_CASE))
        val tCol = col(Regex("dia|tâm trương|hattr", RegexOption.IGNORE_CASE))
        val uCol = col(Regex("pulse|nhịp", RegexOption.IGNORE_CASE))
        if (dCol < 0 || sCol < 0 || tCol < 0) return emptyList()

        val result = mutableListOf<BpRecord>()
        for (r in rows.drop(headerIdx + 1)) {
            val rawDate = r.getOrNull(dCol).orEmpty()
            val rawTime = if (hCol >= 0 && hCol != dCol) r.getOrNull(hCol).orEmpty() else ""
            val combined = "$rawDate $rawTime".trim()
            val dateIso = Regex("(\\d{4})\\D(\\d{1,2})\\D(\\d{1,2})").find(combined)?.let { m ->
                runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()).format(isoFmt) }.getOrNull()
            } ?: Regex("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})").find(combined)?.let { m ->
                runCatching { LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()).format(isoFmt) }.getOrNull()
            } ?: continue
            val timeLbl = Regex("\\d{1,2}:\\d{2}").find(combined)?.value ?: "Sáng"
            val sys = r.getOrNull(sCol)?.let { parseNumber(it)?.roundToInt() } ?: continue
            val dia = r.getOrNull(tCol)?.let { parseNumber(it)?.roundToInt() } ?: continue
            val pulse = if (uCol >= 0) r.getOrNull(uCol)?.let { parseNumber(it)?.roundToInt() } else null
            if (sys !in 40..300 || dia !in 20..200) continue
            result += BpRecord(
                date = dateIso,
                timeLabel = timeLbl.take(20),
                systolic = sys,
                diastolic = dia,
                pulse = pulse?.takeIf { it in 20..260 },
            )
        }
        return result
    }

    // --- HTML hssk1 compatible JSON backup export ---
    fun exportBackupJson(snapshot: HealthSnapshot): String {
        val root = JSONObject()
        val p = JSONObject().apply {
            put("name", snapshot.profile.name)
            put("gender", snapshot.profile.gender)
            put("cond", snapshot.profile.condition)
            snapshot.profile.birthYear?.let { put("y", it) }
            snapshot.profile.heightCm?.let { put("h", it) }
            snapshot.profile.currentWeightKg?.let { put("w", it) }
        }
        root.put("p", p)
        root.put("wt", JSONArray().apply {
            snapshot.weights.sortedBy { it.date }.forEach {
                put(JSONObject().put("d", it.date).put("w", it.weightKg))
            }
        })
        root.put("bp", JSONArray().apply {
            snapshot.bpRecords.sortedBy { it.date + it.timeLabel }.forEach { r ->
                put(JSONObject().put("d", r.date).put("h", r.timeLabel).put("s", r.systolic).put("t", r.diastolic).apply {
                    r.pulse?.let { put("u", it) }
                })
            }
        })
        val refs = JSONObject()
        root.put("lab", JSONArray().apply {
            snapshot.labRecords.sortedBy { it.date }.forEach { r ->
                put(JSONObject().put("d", r.date).put("n", r.name).put("v", r.numericValue ?: r.textValue))
                refs.put(r.name, JSONArray().put(r.unit).put(r.refRange).put(r.groupName))
            }
        })
        root.put("ref", refs)
        root.put("rx", JSONArray().apply {
            snapshot.prescriptions.sortedBy { it.date }.forEach { r ->
                put(
                    JSONObject()
                        .put("d", r.date)
                        .put("x", r.text)
                        .put("n", r.durationDays ?: "")
                        .apply { r.followUpDate?.let { put("fu", it) } }
                )
            }
        })
        val visitsByDate = snapshot.costLines.groupBy { it.visitDate }
        val metaMap = snapshot.costVisits.associateBy { it.visitDate }
        root.put("cost", JSONArray().apply {
            visitsByDate.toSortedMap().forEach { (d, lines) ->
                val vObj = JSONObject().put("d", d).put("m", "")
                metaMap[d]?.days?.let { vObj.put("days", it) }
                vObj.put("lines", JSONArray().apply {
                    lines.forEach { l ->
                        put(JSONObject().put("g", l.categoryIndex).put("n", l.name).put("s", l.selfPay).put("bh", l.bhyt).apply {
                            l.sourceKey?.let { put("src", it) }
                        })
                    }
                })
                put(vObj)
            }
        })
        return root.toString(2)
    }

    fun formatBpTsv(records: List<BpRecord>): String =
        records.sortedBy { it.date + it.timeLabel }
            .joinToString("\n") { r ->
                "${formatVnDate(r.date)}\t${r.timeLabel}\t${r.systolic}\t${r.diastolic}\t${r.pulse ?: ""}"
            }
}
