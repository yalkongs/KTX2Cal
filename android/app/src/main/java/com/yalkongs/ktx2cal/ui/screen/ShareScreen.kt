package com.yalkongs.ktx2cal.ui.screen

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yalkongs.ktx2cal.model.KTXTicket
import com.yalkongs.ktx2cal.service.CalendarService
import com.yalkongs.ktx2cal.service.KTXParser
import com.yalkongs.ktx2cal.service.OCRService
import com.yalkongs.ktx2cal.service.TicketStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

private sealed class ShareState {
    object Loading : ShareState()
    data class Parsed(val ticket: KTXTicket) : ShareState()
    data class Error(val message: String) : ShareState()
}

private sealed class AddResult {
    object Success : AddResult()
    data class Failure(val message: String) : AddResult()
    object Duplicate : AddResult()
}

/**
 * 공유 수신 화면 (iOS ShareViewController + ShareTicketView 포팅)
 * 텍스트 파싱 → 실패 시 이미지 OCR → 승차권 확인 UI → 캘린더 등록
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareScreen(
    sharedText: String?,
    sharedImageUri: Uri?,
    parser: KTXParser,
    ocrService: OCRService,
    calendarService: CalendarService,
    ticketStore: TicketStore,
    onRequestCalendarPermission: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf<ShareState>(ShareState.Loading) }

    // 최초 파싱
    LaunchedEffect(sharedText, sharedImageUri) {
        state = ShareState.Loading
        withContext(Dispatchers.Default) {
            // ① 텍스트 우선
            if (!sharedText.isNullOrBlank()) {
                val ticket = parser.parseSharedText(sharedText)
                if (ticket != null) {
                    state = ShareState.Parsed(ticket)
                    return@withContext
                }
            }
            // ② 이미지 OCR fallback
            if (sharedImageUri != null) {
                val ocrResult = ocrService.recognizeTextFromUri(context, sharedImageUri)
                ocrResult.fold(
                    onSuccess = { lines ->
                        val ticket = parser.parse(lines, lines.joinToString("\n"))
                        state = if (ticket != null) ShareState.Parsed(ticket)
                                else ShareState.Error("이미지에서 승차권 정보를 인식하지 못했습니다.\n이미지가 명확한지 확인해 주세요.")
                    },
                    onFailure = { e ->
                        state = ShareState.Error("텍스트 인식 오류: ${e.message}")
                    }
                )
                return@withContext
            }
            state = ShareState.Error("코레일 앱에서 승차권 정보를 공유해 주세요.")
        }
    }

    when (val s = state) {
        is ShareState.Loading -> LoadingView()
        is ShareState.Error -> ErrorView(message = s.message, onDismiss = onCancel)
        is ShareState.Parsed -> TicketConfirmView(
            initialTicket = s.ticket,
            calendarService = calendarService,
            ticketStore = ticketStore,
            onRequestCalendarPermission = onRequestCalendarPermission,
            onComplete = onComplete,
            onCancel = onCancel
        )
    }
}

// ── 로딩 화면 ─────────────────────────────────────────────────

@Composable
private fun LoadingView() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator()
            Text("승차권 정보 인식 중...", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ── 오류 화면 ─────────────────────────────────────────────────

@Composable
private fun ErrorView(message: String, onDismiss: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(Icons.Default.Warning, contentDescription = null,
                modifier = Modifier.size(52.dp),
                tint = MaterialTheme.colorScheme.error)
            Text("인식 실패", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onDismiss) { Text("닫기") }
        }
    }
}

// ── 승차권 확인 + 캘린더 추가 UI ─────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TicketConfirmView(
    initialTicket: KTXTicket,
    calendarService: CalendarService,
    ticketStore: TicketStore,
    onRequestCalendarPermission: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit
) {
    var ticket by remember { mutableStateOf(initialTicket) }
    val calendars = remember { calendarService.getAvailableCalendars() }
    var selectedCalendarId by remember {
        mutableStateOf(calendarService.getDefaultCalendarId())
    }
    var isAdding by remember { mutableStateOf(false) }
    var addResult by remember { mutableStateOf<AddResult?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.KOREA) }
    val dateFmt = remember { SimpleDateFormat("yyyy년 M월 d일 (E)", Locale.KOREA) }

    fun showDatePicker(currentMs: Long, onPick: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMs }
        DatePickerDialog(context, { _, y, m, d ->
            val updated = Calendar.getInstance().apply {
                timeInMillis = currentMs
                set(y, m, d)
            }
            onPick(updated.timeInMillis)
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    fun showTimePicker(currentMs: Long, onPick: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMs }
        TimePickerDialog(context, { _, h, m ->
            val updated = Calendar.getInstance().apply {
                timeInMillis = currentMs
                set(Calendar.HOUR_OF_DAY, h)
                set(Calendar.MINUTE, m)
                set(Calendar.SECOND, 0)
            }
            onPick(updated.timeInMillis)
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("캘린더에 추가") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, contentDescription = "취소")
                    }
                },
                actions = {
                    if (!isAdding) {
                        TextButton(onClick = {
                            if (!calendarService.hasCalendarPermission()) {
                                onRequestCalendarPermission()
                                return@TextButton
                            }
                            scope.launch {
                                isAdding = true
                                if (withContext(Dispatchers.IO) { calendarService.isDuplicate(ticket) }) {
                                    isAdding = false
                                    addResult = AddResult.Duplicate
                                    return@launch
                                }
                                val result = withContext(Dispatchers.IO) {
                                    calendarService.addEvent(ticket, selectedCalendarId)
                                }
                                isAdding = false
                                result.fold(
                                    onSuccess = {
                                        ticketStore.save(ticket)
                                        addResult = AddResult.Success
                                    },
                                    onFailure = { addResult = AddResult.Failure(it.message ?: "알 수 없는 오류") }
                                )
                            }
                        }) {
                            Text("추가", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp).padding(end = 8.dp))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            // ── 승차권 요약 카드 ──────────────────────────────
            TicketSummaryCard(ticket = ticket, timeFmt = timeFmt, dateFmt = dateFmt)

            // ── 좌석 정보 ─────────────────────────────────────
            if (ticket.carNumber.isNotEmpty() || ticket.seatNumber.isNotEmpty()) {
                SectionCard(title = "좌석") {
                    InfoRow("호차") {
                        OutlinedTextField(
                            value = ticket.carNumber,
                            onValueChange = { ticket = ticket.copy(carNumber = it) },
                            modifier = Modifier.width(80.dp),
                            singleLine = true
                        )
                    }
                    InfoRow("좌석번호") {
                        OutlinedTextField(
                            value = ticket.seatNumber,
                            onValueChange = { ticket = ticket.copy(seatNumber = it) },
                            modifier = Modifier.width(80.dp),
                            singleLine = true
                        )
                    }
                }
            }

            // ── 날짜/시간 수정 ────────────────────────────────
            SectionCard(title = "시간 확인/수정") {
                InfoRow("출발") {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { showDatePicker(ticket.departureTime) { ticket = ticket.copy(departureTime = it) } }) {
                            Text(dateFmt.format(Date(ticket.departureTime)).take(12))
                        }
                        TextButton(onClick = { showTimePicker(ticket.departureTime) { ticket = ticket.copy(departureTime = it) } }) {
                            Text(timeFmt.format(Date(ticket.departureTime)), fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                InfoRow("도착") {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { showDatePicker(ticket.arrivalTime) { ticket = ticket.copy(arrivalTime = it) } }) {
                            Text(dateFmt.format(Date(ticket.arrivalTime)).take(12))
                        }
                        TextButton(onClick = { showTimePicker(ticket.arrivalTime) { ticket = ticket.copy(arrivalTime = it) } }) {
                            Text(timeFmt.format(Date(ticket.arrivalTime)), fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // ── 캘린더 선택 ───────────────────────────────────
            if (calendars.isNotEmpty()) {
                SectionCard(title = "캘린더") {
                    calendars.forEach { cal ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedCalendarId = cal.id }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .background(
                                        color = Color(cal.color),
                                        shape = MaterialTheme.shapes.extraSmall
                                    )
                            )
                            Text(cal.name, modifier = Modifier.weight(1f))
                            if (selectedCalendarId == cal.id) {
                                Icon(Icons.Default.Check, contentDescription = "선택됨",
                                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // ── 원본 공유 텍스트 ──────────────────────────────
            if (ticket.rawSharedText.isNotEmpty()) {
                var expanded by remember { mutableStateOf(false) }
                SectionCard(title = "원본 공유 텍스트", onClick = { expanded = !expanded }) {
                    if (expanded) {
                        Text(
                            ticket.rawSharedText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    // ── 결과 오버레이 ─────────────────────────────────────────
    AnimatedVisibility(
        visible = addResult != null,
        enter = fadeIn(), exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.padding(horizontal = 28.dp)
            ) {
                Column(
                    modifier = Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (val r = addResult) {
                        is AddResult.Success -> {
                            Icon(Icons.Default.Check, contentDescription = null,
                                modifier = Modifier.size(52.dp), tint = Color(0xFF34C759))
                            Text("캘린더에 추가됐습니다!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "${ticket.departureStation} → ${ticket.arrivalStation}\n${ticket.trainType} ${ticket.trainNumber} · ${timeFmt.format(Date(ticket.departureTime))} 출발",
                                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onComplete) { Text("완료") }
                        }
                        is AddResult.Failure -> {
                            Icon(Icons.Default.Close, contentDescription = null,
                                modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.error)
                            Text("추가 실패", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(r.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = { addResult = null }) { Text("닫기") }
                        }
                        is AddResult.Duplicate -> {
                            Icon(Icons.Default.Warning, contentDescription = null,
                                modifier = Modifier.size(52.dp), tint = Color(0xFFFF9500))
                            Text("이미 등록된 일정", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("동일한 일정이 이미 존재합니다.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedButton(onClick = { addResult = null }) { Text("취소") }
                                Button(onClick = {
                                    addResult = null
                                    scope.launch {
                                        isAdding = true
                                        val result = withContext(Dispatchers.IO) {
                                            calendarService.addEvent(ticket, selectedCalendarId)
                                        }
                                        isAdding = false
                                        result.fold(
                                            onSuccess = { ticketStore.save(ticket); addResult = AddResult.Success },
                                            onFailure = { addResult = AddResult.Failure(it.message ?: "") }
                                        )
                                    }
                                }) { Text("그래도 추가") }
                            }
                        }
                        null -> {}
                    }
                }
            }
        }
    }
}

// ── 승차권 요약 카드 ──────────────────────────────────────────

@Composable
private fun TicketSummaryCard(ticket: KTXTicket, timeFmt: SimpleDateFormat, dateFmt: SimpleDateFormat) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 열차 타입 배지 + 번호
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        ticket.trainType,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text("${ticket.trainNumber}호", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if (ticket.ticketClass.isNotEmpty()) {
                    Text(ticket.ticketClass, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // 출발 → 도착
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(ticket.departureStation, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(timeFmt.format(Date(ticket.departureTime)),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold)
                }
                Text("→", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(ticket.arrivalStation, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(timeFmt.format(Date(ticket.arrivalTime)),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold)
                }
            }

            // 날짜
            Text(
                dateFmt.format(Date(ticket.departureTime)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

// ── 공통 섹션 카드 ────────────────────────────────────────────

@Composable
private fun SectionCard(
    title: String,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        content()
    }
}
