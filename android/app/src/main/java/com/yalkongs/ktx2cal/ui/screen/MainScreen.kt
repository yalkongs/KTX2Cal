package com.yalkongs.ktx2cal.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yalkongs.ktx2cal.service.CalendarService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

/**
 * 메인 화면 (iOS ContentView 포팅)
 * 등록된 KTX 일정 목록, 월별 그룹, 다음 열차 자동 스크롤, 삭제 기능
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(onRequestCalendarPermission: () -> Unit) {
    val context = LocalContext.current
    val calendarService = remember { CalendarService(context) }
    val scope = rememberCoroutineScope()

    var hasPermission by remember { mutableStateOf(calendarService.hasCalendarPermission()) }
    var events by remember { mutableStateOf<List<CalendarService.KTXEventInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var eventToDelete by remember { mutableStateOf<CalendarService.KTXEventInfo?>(null) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    suspend fun loadEvents() {
        isLoading = true
        events = withContext(Dispatchers.IO) { calendarService.fetchKTXEvents() }
        isLoading = false
    }

    // 권한이 있으면 최초 로드
    LaunchedEffect(hasPermission) {
        if (hasPermission) loadEvents()
    }

    // 다음 예정 열차 인덱스
    val listState = rememberLazyListState()
    val firstUpcomingIndex = remember(events) {
        val now = System.currentTimeMillis()
        events.indexOfFirst { it.startTime >= now }.takeIf { it >= 0 }
    }
    LaunchedEffect(firstUpcomingIndex, events.size) {
        firstUpcomingIndex?.let { idx ->
            delay(150)
            listState.animateScrollToItem(idx)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🚄 KTX 일정", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = {
                        if (hasPermission) scope.launch { loadEvents() }
                        else hasPermission = calendarService.hasCalendarPermission()
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "새로고침")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                !hasPermission -> PermissionView(
                    onRequest = {
                        onRequestCalendarPermission()
                        // 요청 후 상태 업데이트 (launcher callback에서도 처리)
                        hasPermission = calendarService.hasCalendarPermission()
                    }
                )
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                events.isEmpty() -> EmptyView()
                else -> EventList(
                    events = events,
                    listState = listState,
                    onDeleteRequest = { eventToDelete = it }
                )
            }
        }
    }

    // 삭제 확인 다이얼로그
    eventToDelete?.let { event ->
        AlertDialog(
            onDismissRequest = { eventToDelete = null },
            title = { Text("일정 취소") },
            text = { Text("\"${event.title}\"\n일정을 캘린더에서 삭제합니다.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { calendarService.deleteEvent(event.id) }
                            .onFailure { deleteError = it.message }
                        eventToDelete = null
                        loadEvents()
                    }
                }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { eventToDelete = null }) { Text("취소") }
            }
        )
    }

    deleteError?.let { error ->
        AlertDialog(
            onDismissRequest = { deleteError = null },
            title = { Text("삭제 오류") },
            text = { Text(error) },
            confirmButton = { TextButton(onClick = { deleteError = null }) { Text("확인") } }
        )
    }
}

// ── 권한 요청 화면 ────────────────────────────────────────────

@Composable
private fun PermissionView(onRequest: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.CalendarToday, contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        Text("캘린더 접근 권한 필요", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "KTX 일정을 저장하고 조회하려면\n캘린더 접근 권한이 필요합니다.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest) { Text("권한 허용") }
    }
}

// ── 빈 상태 화면 ─────────────────────────────────────────────

@Composable
private fun EmptyView() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.Train, contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "등록된 KTX 일정이 없습니다",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "코레일 앱에서 승차권 화면을 공유하면\n자동으로 캘린더에 등록됩니다.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(20.dp))
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "코레일 앱에서 승차권 선택",
                    "공유 버튼 탭",
                    "'KTX2Cal' 선택",
                    "캘린더에 자동 추가!"
                ).forEachIndexed { i, label ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${i + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ── 이벤트 목록 (월별 그룹) ──────────────────────────────────

private fun groupByMonth(events: List<CalendarService.KTXEventInfo>): List<Pair<String, List<CalendarService.KTXEventInfo>>> {
    val fmt = SimpleDateFormat("yyyy년 M월", Locale.KOREA)
    val map = linkedMapOf<String, MutableList<CalendarService.KTXEventInfo>>()
    for (event in events.sortedBy { it.startTime }) {
        map.getOrPut(fmt.format(Date(event.startTime))) { mutableListOf() }.add(event)
    }
    return map.entries.map { Pair(it.key, it.value.toList()) }
}

@Composable
private fun EventList(
    events: List<CalendarService.KTXEventInfo>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onDeleteRequest: (CalendarService.KTXEventInfo) -> Unit
) {
    val grouped = remember(events) { groupByMonth(events) }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        grouped.forEach { (month, monthEvents) ->
            item(key = "header_$month") {
                Text(
                    month,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
            }
            items(monthEvents, key = { it.id }) { event ->
                KTXEventRow(event = event, onDelete = { onDeleteRequest(event) })
            }
        }
    }
}

// ── KTX 이벤트 행 ─────────────────────────────────────────────

@Composable
private fun KTXEventRow(
    event: CalendarService.KTXEventInfo,
    onDelete: () -> Unit
) {
    val isPast = event.startTime < System.currentTimeMillis()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.KOREA) }
    val dateFmt = remember { SimpleDateFormat("d일 (E)", Locale.KOREA) }

    // 제목 파싱: "KTX-산천 195 | 행신→동대구"
    val titleParts = remember(event.title) {
        val parts = event.title.split(" | ")
        Pair(parts.firstOrNull() ?: event.title, parts.getOrNull(1) ?: "")
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isPast) MaterialTheme.colorScheme.surfaceVariant
                            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(if (isPast) 0.dp else 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 날짜 배지
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp)) {
                Text(
                    dateFmt.format(Date(event.startTime)),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = if (isPast) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                            else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        if (isPast) "완료" else "예정",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            // 구분선
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(44.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            // 열차 정보
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    titleParts.first,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    buildString {
                        if (titleParts.second.isNotEmpty()) append("${titleParts.second} · ")
                        append("${timeFmt.format(Date(event.startTime))} 출발")
                        if (event.endTime > 0) append(" → ${timeFmt.format(Date(event.endTime))}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 삭제 버튼
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "삭제",
                    tint = if (isPast) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                           else MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                )
            }
        }
    }
}
