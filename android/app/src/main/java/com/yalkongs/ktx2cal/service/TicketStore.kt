package com.yalkongs.ktx2cal.service

import android.content.Context
import android.content.SharedPreferences
import com.yalkongs.ktx2cal.model.KTXTicket
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 승차권 히스토리 로컬 저장소 (iOS TicketStore 포팅)
 * SharedPreferences 기반, 최대 50건 유지
 */
class TicketStore private constructor(context: Context) {

    companion object {
        private const val PREFS_NAME = "ktx2cal_tickets"
        private const val KEY_TICKETS = "savedTickets"

        @Volatile
        private var instance: TicketStore? = null

        fun getInstance(context: Context): TicketStore =
            instance ?: synchronized(this) {
                instance ?: TicketStore(context.applicationContext).also { instance = it }
            }
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json { ignoreUnknownKeys = true }

    fun save(ticket: KTXTicket) {
        val tickets = loadAll().toMutableList()
        tickets.add(0, ticket)
        val limited = tickets.take(50)
        prefs.edit().putString(KEY_TICKETS, json.encodeToString(limited)).apply()
    }

    fun loadAll(): List<KTXTicket> {
        val raw = prefs.getString(KEY_TICKETS, null) ?: return emptyList()
        return try {
            json.decodeFromString(raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun deleteAll() {
        prefs.edit().remove(KEY_TICKETS).apply()
    }
}
