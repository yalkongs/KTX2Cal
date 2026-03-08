package com.yalkongs.ktx2cal.service

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.yalkongs.ktx2cal.model.KTXTicket
import java.util.TimeZone

/**
 * Android CalendarProvider 기반 캘린더 연동
 * iOS CalendarService (EventKit) 포팅
 */
class CalendarService(private val context: Context) {

    companion object {
        const val KTX_MARKER = "#KTXCalendar"
    }

    // ── 권한 ─────────────────────────────────────────────────

    fun hasCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    // ── 캘린더 목록 ───────────────────────────────────────────

    fun getAvailableCalendars(): List<CalendarInfo> {
        if (!hasCalendarPermission()) return emptyList()

        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        )
        val selection =
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR}"

        val calendars = mutableListOf<CalendarInfo>()
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI, projection, selection, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val name = cursor.getString(1) ?: continue
                val account = cursor.getString(2) ?: ""
                val color = cursor.getInt(3)
                calendars.add(CalendarInfo(id, name, account, color))
            }
        }
        return calendars
    }

    fun getDefaultCalendarId(): Long? {
        val calendars = getAvailableCalendars()
        // Google Calendar 우선
        return calendars.firstOrNull {
            it.accountName.contains("gmail", ignoreCase = true) ||
            it.accountName.contains("google", ignoreCase = true)
        }?.id ?: calendars.firstOrNull()?.id
    }

    // ── KTX 이벤트 조회 ──────────────────────────────────────

    /** 이 앱이 등록한 KTX 일정 조회 (과거 6개월 ~ 미래 1년) */
    fun fetchKTXEvents(): List<KTXEventInfo> {
        if (!hasCalendarPermission()) return emptyList()

        val now = System.currentTimeMillis()
        val past = now - 6L * 30 * 24 * 60 * 60 * 1000
        val future = now + 365L * 24 * 60 * 60 * 1000

        val projection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND
        )
        val selection =
            "${CalendarContract.Events.DTSTART} >= ? AND " +
            "${CalendarContract.Events.DTSTART} <= ? AND " +
            "${CalendarContract.Events.DESCRIPTION} LIKE ? AND " +
            "${CalendarContract.Events.DELETED} = 0"
        val selectionArgs = arrayOf(past.toString(), future.toString(), "%$KTX_MARKER%")

        val events = mutableListOf<KTXEventInfo>()
        context.contentResolver.query(
            CalendarContract.Events.CONTENT_URI,
            projection, selection, selectionArgs,
            "${CalendarContract.Events.DTSTART} ASC"
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val title = cursor.getString(1) ?: continue
                val description = cursor.getString(2) ?: ""
                val startTime = cursor.getLong(3)
                val endTime = cursor.getLong(4)
                events.add(KTXEventInfo(id, title, description, startTime, endTime))
            }
        }
        return events
    }

    // ── 이벤트 추가 ───────────────────────────────────────────

    fun addEvent(ticket: KTXTicket, calendarId: Long? = null): Result<Long> {
        if (!hasCalendarPermission()) return Result.failure(Exception("캘린더 접근 권한이 없습니다."))

        val targetCalendarId = calendarId ?: getDefaultCalendarId()
            ?: return Result.failure(Exception("사용 가능한 캘린더가 없습니다."))

        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, targetCalendarId)
            put(CalendarContract.Events.TITLE, ticket.eventTitle)
            put(CalendarContract.Events.DESCRIPTION, ticket.eventNotes + "\n\n" + KTX_MARKER)
            put(CalendarContract.Events.DTSTART, ticket.departureTime)
            put(CalendarContract.Events.DTEND, ticket.arrivalTime)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            put(CalendarContract.Events.EVENT_LOCATION, "${ticket.departureStation}역")
            put(CalendarContract.Events.HAS_ALARM, 1)
        }

        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            ?: return Result.failure(Exception("이벤트 저장에 실패했습니다."))

        val eventId = ContentUris.parseId(uri)

        // 출발 30분 전 알림
        val reminderValues = ContentValues().apply {
            put(CalendarContract.Reminders.EVENT_ID, eventId)
            put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
            put(CalendarContract.Reminders.MINUTES, 30)
        }
        context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, reminderValues)

        return Result.success(eventId)
    }

    // ── 이벤트 삭제 ───────────────────────────────────────────

    fun deleteEvent(eventId: Long): Result<Unit> {
        if (!hasCalendarPermission()) return Result.failure(Exception("캘린더 접근 권한이 없습니다."))

        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        val deleted = context.contentResolver.delete(uri, null, null)
        return if (deleted > 0) Result.success(Unit)
        else Result.failure(Exception("일정을 찾을 수 없습니다."))
    }

    // ── 중복 체크 ─────────────────────────────────────────────

    fun isDuplicate(ticket: KTXTicket): Boolean {
        if (!hasCalendarPermission()) return false
        val margin = 60_000L
        val projection = arrayOf(CalendarContract.Events._ID)
        val selection =
            "${CalendarContract.Events.DTSTART} >= ? AND " +
            "${CalendarContract.Events.DTSTART} <= ? AND " +
            "${CalendarContract.Events.TITLE} = ?"
        val selectionArgs = arrayOf(
            (ticket.departureTime - margin).toString(),
            (ticket.departureTime + margin).toString(),
            ticket.eventTitle
        )
        context.contentResolver.query(
            CalendarContract.Events.CONTENT_URI, projection, selection, selectionArgs, null
        )?.use { return it.count > 0 }
        return false
    }

    // ── 데이터 클래스 ─────────────────────────────────────────

    data class CalendarInfo(val id: Long, val name: String, val accountName: String, val color: Int)

    data class KTXEventInfo(
        val id: Long,
        val title: String,
        val description: String,
        val startTime: Long,
        val endTime: Long
    )
}
