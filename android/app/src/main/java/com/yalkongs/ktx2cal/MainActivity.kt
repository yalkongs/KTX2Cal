package com.yalkongs.ktx2cal

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.yalkongs.ktx2cal.ui.screen.MainScreen
import com.yalkongs.ktx2cal.ui.theme.KTX2CalTheme

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // 권한 결과는 MainScreen 내부에서 재확인
        setMainContent()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setMainContent()
    }

    override fun onResume() {
        super.onResume()
        // Share에서 돌아올 때 목록 새로고침을 위해 content 재설정
        setMainContent()
    }

    private fun setMainContent() {
        setContent {
            KTX2CalTheme {
                MainScreen(
                    onRequestCalendarPermission = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_CALENDAR,
                                Manifest.permission.WRITE_CALENDAR
                            )
                        )
                    }
                )
            }
        }
    }
}
