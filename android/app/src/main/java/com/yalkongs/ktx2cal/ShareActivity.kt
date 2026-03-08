package com.yalkongs.ktx2cal

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.yalkongs.ktx2cal.service.CalendarService
import com.yalkongs.ktx2cal.service.KTXParser
import com.yalkongs.ktx2cal.service.OCRService
import com.yalkongs.ktx2cal.service.TicketStore
import com.yalkongs.ktx2cal.ui.screen.ShareScreen
import com.yalkongs.ktx2cal.ui.theme.KTX2CalTheme

/**
 * 공유 수신 Activity (iOS Share Extension 역할)
 * 코레일 앱에서 공유 → 이 Activity가 실행됨
 */
class ShareActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // 권한 변경 후 ShareScreen이 자체적으로 상태 갱신
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedText: String? = intent?.getStringExtra(Intent.EXTRA_TEXT)
        @Suppress("DEPRECATION")
        val sharedImageUri: Uri? = intent?.getParcelableExtra(Intent.EXTRA_STREAM)

        setContent {
            KTX2CalTheme {
                ShareScreen(
                    sharedText = sharedText,
                    sharedImageUri = sharedImageUri,
                    parser = KTXParser(),
                    ocrService = OCRService(),
                    calendarService = CalendarService(applicationContext),
                    ticketStore = TicketStore.getInstance(applicationContext),
                    onRequestCalendarPermission = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_CALENDAR,
                                Manifest.permission.WRITE_CALENDAR
                            )
                        )
                    },
                    onComplete = { finish() },
                    onCancel = { finish() }
                )
            }
        }
    }
}
