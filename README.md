# ekadr-android

eKadr xodim ilovasi — `ekadr-ios` (SwiftUI) ilovasining Kotlin / Jetpack Compose'dagi nusxasi.
Ekranlar, oqimlar, ranglar va lokalizatsiya (uz / ru / en) iOS bilan bir xil.

## Talablar

- Android Studio (JBR 17+), Android SDK 36
- minSdk 26, paket: `uz.ekadr.employee`

## Build

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> Ba'zi tarmoqlarda `dl.google.com` HTTP/1.1 so'rovlarda osilib qoladi (HTTP/2 ishlaydi).
> Gradle "Read timed out" bersa — boshqa tarmoq / VPN orqali build qiling yoki
> Google Maven uchun HTTP/2 proksi (init-script) ishlating.

## Demo rejim

Backend boshqa jamoa tomonidan yozilmoqda — hozircha ilova **DEMO** ma'lumotlar bilan ishlaydi.

- Login: `EK-001245` / `demo1234`
- Sozlamalar → Test sozlamalari: siyosatlar (yuz, joylashuv), tarmoq xatolarini simulyatsiya, ma'lumotlarni qayta tiklash
- Ilova interfeysida "DEMO" belgisi va demo eslatmalari ko'rsatilmaydi (2026-12-17 qarori); ma'lumotlar esa demo bo'lib qoladi

## Arxitektura

```
app/                AppContainer (DI), RootView, MainTabView, MainActivity
core/               config, l10n, network, security, location, navigation (Router/RouteView), components (dizayn tizimi)
data/               modellar, repozitoriylar (Mock*), DTO'lar
feature/            auth, home, attendance, requests, leave, schedule, payroll, documents,
                    tasks, announcements, notifications, profile/settings, face
```

## Debug deep-linklar

```bash
adb shell am start -a android.intent.action.VIEW -d "ekadr://debug/payroll" uz.ekadr.employee
```

Ekranlar: `history, schedule, leave, leaveForm, payroll, documents, tasks, announcements,
notifications, personal, work, contact, hr, settings, language, notificationSettings,
appearance, security, password, privacy, about, face, reset, tab-<nom>, form-<tur>`.

## Hali qilinmagan

- Push (FCM) — backend tayyor bo'lgach
- Yuz kamerasi (CameraX + ML Kit) real qurilmada sinovdan o'tkazilishi kerak
- Avtomatlashtirilgan UI testlar
