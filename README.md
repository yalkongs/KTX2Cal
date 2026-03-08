<p align="center">
  <img src="Sources/KTXCalendar/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png" width="180" alt="KTX2Cal 아이콘">
</p>

<h1 align="center">KTX2Cal</h1>

<p align="center">
  KTX 열차 예약 정보를 iPhone 캘린더에 자동으로 등록하는 iOS 앱
</p>

---

## 개요

**KTX2Cal**은 코레일 KTX 앱에서 예약 정보를 공유하면, 출발/도착 정보를 파싱하여 iPhone 기본 캘린더에 일정을 자동으로 생성해주는 iOS 앱입니다.

더 이상 KTX 승차권 정보를 직접 캘린더에 입력할 필요가 없습니다.

---

## 주요 기능

### 🚄 KTX 앱에서 1초 만에 일정 등록
- 코레일 KTX 앱의 승차권 화면에서 **공유 버튼 → KTX2Cal** 선택
- Share Extension이 예약 정보를 자동 파싱
- 출발역, 도착역, 탑승 시간, 도착 시간을 캘린더 일정으로 생성

### 📅 등록된 KTX 일정 한눈에 확인
- 앱을 열면 iPhone 캘린더에 등록된 모든 KTX 일정 목록 표시
- **지난 열차는 자동으로 흑백 dimming** 처리되어 쉽게 구분
- 앱 실행 시 **다음 예정 열차로 자동 스크롤**

### 🗑 일정 삭제
- 목록에서 **× 버튼** 클릭 시 캘린더에서 일정 삭제
- 삭제 전 확인 팝업으로 실수 방지

---

## 사용 방법

1. **앱 설치**: Xcode로 빌드 후 iPhone에 설치
2. **권한 허용**: 최초 실행 시 캘린더 접근 권한 허용
3. **공유하기**:
   - 코레일 KTX 앱에서 승차권 화면 열기
   - 공유 버튼 탭
   - 공유 메뉴에서 **KTX2Cal 공유** 선택
4. **확인**: KTX2Cal 앱을 열어 등록된 일정 확인

---

## 스크린샷

> 코레일 KTX 앱 → 공유 → KTX2Cal 공유 선택 → 자동 캘린더 등록

---

## 요구 사항

| 항목 | 버전 |
|------|------|
| iOS | 16.0 이상 |
| Xcode | 15.0 이상 |
| Swift | 5.9 이상 |

---

## 빌드 및 설치

```bash
# xcodegen으로 xcodeproj 생성
xcodegen generate

# Xcode로 열기
open KTXCalendar.xcodeproj
```

Xcode에서 iPhone 선택 후 **⌘R** 로 빌드 & 설치

> **Personal Team 서명**: Xcode → Signing & Capabilities에서 자신의 Apple ID 팀으로 설정

---

## 기술 스택

- **Swift / SwiftUI** — UI 구성
- **EventKit** — 캘린더 이벤트 생성/삭제
- **App Extension (Share Extension)** — KTX 앱에서 데이터 수신
- **xcodegen** — `project.yml` 기반 xcodeproj 생성

---

## 라이선스

MIT License
