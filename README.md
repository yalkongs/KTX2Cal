<p align="center">
  <img src="Sources/KTXCalendar/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png" width="180" alt="KTX2Cal 아이콘">
</p>

<h1 align="center">KTX2Cal</h1>

<p align="center">
  KTX 열차 예약 정보를 캘린더에 자동으로 등록하는 앱 (iOS · Android)
</p>

<p align="center">
  <img src="https://img.shields.io/badge/iOS-16.0+-blue?logo=apple" />
  <img src="https://img.shields.io/badge/Android-8.0+-green?logo=android" />
  <img src="https://img.shields.io/badge/Swift-5.9-orange?logo=swift" />
  <img src="https://img.shields.io/badge/Kotlin-1.9-purple?logo=kotlin" />
</p>

---

## 개요

**KTX2Cal**은 코레일 KTX 앱에서 예약 정보를 공유하면, 출발/도착 정보를 파싱하여 기기의 캘린더에 일정을 자동으로 생성해주는 앱입니다.

더 이상 KTX 승차권 정보를 직접 캘린더에 입력할 필요가 없습니다.

---

## 주요 기능

### 🚄 KTX 앱에서 1초 만에 일정 등록
- 코레일 KTX 앱의 승차권 화면에서 **공유 버튼 → KTX2Cal** 선택
- 공유된 텍스트를 자동 파싱 (텍스트 인식 실패 시 이미지 OCR 자동 시도)
- 출발역, 도착역, 탑승 시간, 도착 시간을 캘린더 일정으로 생성
- 출발 **30분 전 알림** 자동 설정

### 📅 등록된 KTX 일정 한눈에 확인
- 앱을 열면 캘린더에 등록된 모든 KTX 일정을 월별로 표시
- **지난 열차는 자동으로 흑백 dimming** 처리되어 쉽게 구분
- 앱 실행 시 **다음 예정 열차로 자동 스크롤**

### 🗑 일정 삭제
- 목록에서 **× 버튼** 클릭 시 캘린더에서 일정 삭제
- 삭제 전 확인 팝업으로 실수 방지

---

## 사용 방법

1. **앱 설치**: 아래 플랫폼별 빌드 방법 참고
2. **권한 허용**: 최초 실행 시 캘린더 접근 권한 허용
3. **공유하기**:
   - 코레일 KTX 앱에서 승차권 화면 열기
   - 공유 버튼 탭
   - 공유 메뉴에서 **KTX2Cal** 선택
4. **확인**: KTX2Cal 앱을 열어 등록된 일정 확인

---

## 플랫폼별 정보

### 🍎 iOS

| 항목 | 버전 |
|------|------|
| iOS | 17.0 이상 |
| Xcode | 15.0 이상 |
| Swift | 5.9 이상 |

**소스 위치**: 프로젝트 루트 (`Sources/`, `Shared/`, `Resources/`)

**빌드 방법:**
```bash
# xcodegen으로 xcodeproj 생성
xcodegen generate

# Xcode로 열기
open KTXCalendar.xcodeproj
```

Xcode에서 iPhone 선택 후 **⌘R** 로 빌드 & 설치

> **Personal Team 서명**: Xcode → Signing & Capabilities에서 자신의 Apple ID 팀으로 설정

**기술 스택:**
- **Swift / SwiftUI** — UI 구성
- **EventKit** — 캘린더 이벤트 생성/삭제
- **Vision** — 이미지 OCR (이미지 공유 시 fallback)
- **App Extension (Share Extension)** — KTX 앱에서 데이터 수신
- **xcodegen** — `project.yml` 기반 xcodeproj 생성

---

### 🤖 Android

| 항목 | 버전 |
|------|------|
| Android | 8.0 (API 26) 이상 |
| Android Studio | Hedgehog 이상 |
| Kotlin | 1.9 이상 |

**소스 위치**: `android/`

**빌드 방법:**
```bash
cd android

# Android Studio로 열기 (권장)
# android/ 폴더를 Android Studio에서 Open

# 또는 CLI (Gradle 설치 필요)
gradle wrapper --gradle-version 8.6
./gradlew assembleDebug
```

> Android Studio에서 `android/` 폴더를 열면 Gradle Wrapper가 자동 구성됩니다.

**기술 스택:**
- **Kotlin / Jetpack Compose** — UI 구성
- **CalendarProvider** — 캘린더 이벤트 생성/삭제 (EventKit 대응)
- **ML Kit Text Recognition (Korean)** — 이미지 OCR (Vision 대응)
- **ShareActivity + intent-filter** — KTX 앱에서 데이터 수신 (Share Extension 대응)
- **SharedPreferences** — 티켓 히스토리 저장 (UserDefaults 대응)

---

## 프로젝트 구조

```
KTX2Cal/
├── Sources/                    # iOS 앱 소스
│   ├── KTXCalendar/            # 메인 앱
│   └── ShareExtension/         # 공유 익스텐션
├── Shared/                     # iOS 공통 코드 (모델, 서비스)
│   ├── Models/KTXTicket.swift
│   └── Services/
│       ├── KTXParser.swift     # 승차권 텍스트 파싱
│       ├── CalendarService.swift
│       ├── OCRService.swift
│       └── TicketStore.swift
├── Resources/                  # iOS 리소스
├── project.yml                 # iOS xcodegen 설정
│
└── android/                    # Android 앱
    ├── app/src/main/
    │   ├── AndroidManifest.xml
    │   └── java/com/yalkongs/ktx2cal/
    │       ├── MainActivity.kt
    │       ├── ShareActivity.kt        # 공유 수신 (Share Extension 대응)
    │       ├── model/KTXTicket.kt
    │       └── service/
    │           ├── KTXParser.kt        # iOS KTXParser 포팅
    │           ├── CalendarService.kt  # CalendarProvider 기반
    │           ├── OCRService.kt       # ML Kit 기반
    │           └── TicketStore.kt
    ├── build.gradle.kts
    └── settings.gradle.kts
```

---

## 파싱 지원 형식

```
승차일자 2026년 3월 11일 (수)
KTX-산천 195
행신(21:10)출발 → 동대구(23:21)도착
3호차 15A번
```

텍스트 파싱 실패 시 이미지를 OCR로 자동 처리합니다.

---

## 라이선스

MIT License
