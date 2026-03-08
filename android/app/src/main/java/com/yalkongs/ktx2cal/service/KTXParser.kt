package com.yalkongs.ktx2cal.service

import com.yalkongs.ktx2cal.model.KTXTicket
import java.util.Calendar

/**
 * KTX 앱 공유 텍스트 파서 (iOS KTXParser.swift 포팅)
 *
 * 지원 형식:
 *   승차일자 2026년 3월 11일 (수)
 *   KTX-산천 195
 *   행신(21:10)출발 → 동대구(23:21)도착
 */
class KTXParser {

    // ── 공개 인터페이스 ───────────────────────────────────────

    /** Share 인텐트에서 받은 텍스트 파싱 */
    fun parseSharedText(text: String): KTXTicket? {
        val normalized = text
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        val lines = normalized.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return parse(lines, text)
    }

    /** OCR 결과 파싱 (이미지 공유 fallback) */
    fun parse(lines: List<String>, rawText: String = ""): KTXTicket? {
        val text = lines.joinToString("\n")
        android.util.Log.d("KTXParser", "=== 입력 ===\n$text\n==========")

        var trainNumber = ""
        var trainType = ""
        var departureStation = ""
        var arrivalStation = ""
        var departureTime: Long? = null
        var arrivalTime: Long? = null
        var carNumber = ""
        var seatNumber = ""
        var passengerName = ""
        var ticketClass = ""
        var price = ""
        var travelDateStr = ""

        // ── 1. 날짜 파싱 ────────────────────────────────────
        val datePatterns = listOf(
            Pair("""(\d{4})년\s*(\d{1,2})월\s*(\d{1,2})일""", false),
            Pair("""(\d{4})[./\-](\d{1,2})[./\-](\d{1,2})""", false),
            Pair("""(\d{2})[./](\d{1,2})[./](\d{1,2})""", true)
        )
        for ((pattern, twoDigit) in datePatterns) {
            val m = regexMatch(pattern, text) ?: continue
            var y = m[1].toIntOrNull() ?: 0
            if (twoDigit) y += 2000
            val mo = m[2].toIntOrNull() ?: 0
            val d = m[3].toIntOrNull() ?: 0
            travelDateStr = "%04d-%02d-%02d".format(y, mo, d)
            break
        }

        // ── 2. 열차 종류 + 번호 ─────────────────────────────
        val trainM = regexMatch(
            """(KTX-청룡|KTX-산천|KTX|SRT|ITX-새마을|ITX-마음|무궁화|누리로)\s*(\d{1,4})""", text
        )
        if (trainM != null) {
            trainType = trainM[1]
            trainNumber = trainM[2]
        }
        if (trainType.isEmpty()) trainType = "KTX"

        // ── 3. 구간 + 시간 (핵심 패턴) ──────────────────────
        // "행신(21:10)출발 → 동대구(23:21)도착"
        val routeM = regexMatch(
            """([가-힣A-Za-z·\s]{2,6})\((\d{1,2}:\d{2})\)출발\s*[→▶>]\s*([가-힣A-Za-z·\s]{2,6})\((\d{1,2}:\d{2})\)도착""",
            text
        )
        if (routeM != null) {
            departureStation = cleanStation(routeM[1])
            arrivalStation = cleanStation(routeM[3])
            departureTime = makeTime(travelDateStr, routeM[2])
            arrivalTime = makeTime(travelDateStr, routeM[4])
            // 심야 열차: 도착이 출발보다 이르면 다음날
            if (departureTime != null && arrivalTime != null && arrivalTime!! < departureTime!!) {
                arrivalTime = arrivalTime!! + 24L * 60 * 60 * 1000
            }
        } else {
            // Fallback: "서울 → 부산"
            val stationM = regexMatch("""([가-힣]{2,5})\s*[→▶>]\s*([가-힣]{2,5})""", text)
            if (stationM != null) {
                departureStation = cleanStation(stationM[1])
                arrivalStation = cleanStation(stationM[2])
            }
            val timePattern = """(\d{1,2})[:시]\s*(\d{2})분?"""
            val times = allRegexMatches(timePattern, text).mapNotNull { m ->
                val h = m[1].toIntOrNull() ?: return@mapNotNull null
                val mn = m[2].toIntOrNull() ?: return@mapNotNull null
                if (h < 0 || h >= 24 || mn < 0 || mn >= 60) return@mapNotNull null
                Pair(h, mn)
            }
            if (times.size >= 2) {
                departureTime = makeTime(travelDateStr, times[0].first, times[0].second)
                arrivalTime = makeTime(travelDateStr, times[1].first, times[1].second)
                if (departureTime != null && arrivalTime != null && arrivalTime!! < departureTime!!) {
                    arrivalTime = arrivalTime!! + 24L * 60 * 60 * 1000
                }
            } else if (times.size == 1) {
                departureTime = makeTime(travelDateStr, times[0].first, times[0].second)
                arrivalTime = departureTime?.plus(2L * 60 * 60 * 1000)
            }
        }

        // ── 4. 좌석 정보 ─────────────────────────────────────
        val seatM = regexMatch("""(\d+)\s*호차\s*(\d+[A-Za-z가-힣]?)번?""", text)
        if (seatM != null) {
            carNumber = seatM[1]
            seatNumber = seatM[2]
        } else {
            regexMatch("""(\d+)호차""", text)?.let { carNumber = it[1] }
            regexMatch("""(\d+[A-Za-z])번?\s*(?:좌석)?""", text)?.let { seatNumber = it[1] }
        }

        // ── 5. 등급 ──────────────────────────────────────────
        for (kw in listOf("특실", "우등실", "일반실")) {
            if (text.contains(kw)) { ticketClass = kw; break }
        }

        // ── 6. 운임 ──────────────────────────────────────────
        regexMatch("""(\d{1,3}(?:,\d{3})+|\d{4,6})\s*원""", text)?.let { price = it[1] }

        // ── 7. 성명 ──────────────────────────────────────────
        for (pattern in listOf("""(?:성명|이름|승객)\s*:?\s*([가-힣]{2,5})""", """([가-힣]{2,4})님""")) {
            val m = regexMatch(pattern, text) ?: continue
            passengerName = m[1]; break
        }

        // ── 유효성 검사 ───────────────────────────────────────
        val depTime = departureTime ?: run {
            android.util.Log.w("KTXParser", "파싱 실패: 출발 시간을 찾지 못했습니다.")
            return null
        }

        return KTXTicket(
            trainNumber = trainNumber.ifEmpty { "미확인" },
            trainType = trainType,
            departureStation = departureStation.ifEmpty { "미확인" },
            arrivalStation = arrivalStation.ifEmpty { "미확인" },
            departureTime = depTime,
            arrivalTime = arrivalTime ?: (depTime + 2L * 60 * 60 * 1000),
            carNumber = carNumber,
            seatNumber = seatNumber,
            passengerName = passengerName,
            ticketClass = ticketClass,
            price = price,
            rawSharedText = rawText
        )
    }

    // ── 헬퍼 ──────────────────────────────────────────────────

    private fun cleanStation(s: String) = s.trim().replace("역", "")

    private fun makeTime(dateStr: String, timeStr: String): Long? {
        val parts = timeStr.split(":").mapNotNull { it.toIntOrNull() }
        if (parts.size < 2) return null
        return makeTime(dateStr, parts[0], parts[1])
    }

    private fun makeTime(dateStr: String, h: Int, m: Int): Long {
        val cal = Calendar.getInstance()
        val dateParts = dateStr.split("-").mapNotNull { it.toIntOrNull() }
        if (dateParts.size == 3) {
            cal.set(dateParts[0], dateParts[1] - 1, dateParts[2], h, m, 0)
        } else {
            cal.set(Calendar.HOUR_OF_DAY, h)
            cal.set(Calendar.MINUTE, m)
            cal.set(Calendar.SECOND, 0)
        }
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun regexMatch(pattern: String, text: String): List<String>? {
        val regex = Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val result = regex.find(text) ?: return null
        return result.groupValues
    }

    private fun allRegexMatches(pattern: String, text: String): List<List<String>> {
        val regex = Regex(pattern)
        return regex.findAll(text).map { it.groupValues }.toList()
    }
}
