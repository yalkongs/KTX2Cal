package com.yalkongs.ktx2cal.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class KTXTicket(
    val id: String = UUID.randomUUID().toString(),
    val trainNumber: String,        // 열차번호
    val trainType: String,          // 열차종류 (KTX, KTX-산천, SRT 등)
    val departureStation: String,   // 출발역
    val arrivalStation: String,     // 도착역
    val departureTime: Long,        // 출발 epoch ms
    val arrivalTime: Long,          // 도착 epoch ms
    val carNumber: String = "",     // 호차
    val seatNumber: String = "",    // 좌석번호
    val passengerName: String = "", // 승객명
    val ticketClass: String = "",   // 등급 (특실/일반실)
    val price: String = "",         // 운임
    val rawSharedText: String = ""  // 원본 공유 텍스트
) {
    val eventTitle: String
        get() = "$trainType $trainNumber | $departureStation→$arrivalStation"

    val eventNotes: String
        get() = buildString {
            appendLine("🚄 $trainType $trainNumber")
            appendLine("📍 $departureStation → $arrivalStation")
            if (carNumber.isNotEmpty()) appendLine("🚃 ${carNumber}호차 ${seatNumber}번")
            if (passengerName.isNotEmpty()) appendLine("👤 $passengerName")
            if (ticketClass.isNotEmpty()) appendLine("💺 $ticketClass")
            if (price.isNotEmpty()) appendLine("💰 ${price}원")
            appendLine()
            append("📱 KTX2Cal 앱으로 자동 등록됨")
        }
}
