<p align="center">
  <img src="docs/icon.png" width="256" height="256" alt="Alarm Clock icon: a cream alarm clock with gold bells whose dial shows a sunrise">
</p>

# Alarm Clock

A full-featured Android alarm clock for Samsung Galaxy phones, built for the **Galaxy S24 Ultra on
Android 17 / One UI 9**, with a companion app for the **Galaxy Watch5** (Wear OS). It is a personal
app that you build yourself and install by sideloading; it is not on the Play Store and needs no
server of its own.

[ภาษาไทย: เริ่มต้นใช้งานอย่างย่อ](#ภาษาไทย-เริ่มต้นใช้งานอย่างย่อ)

**Contents:** [Features](#features) · [Requirements](#requirements) · [Build](#build) ·
[Install on the phone](#install-on-the-galaxy-s24-ultra) · [First-run setup](#first-run-setup) ·
[Galaxy Watch5 app](#galaxy-watch5-app) · [SmartThings](#smartthings) ·
[Automation](#automation) · [Backups and updates](#backups-and-updates) ·
[Troubleshooting](#troubleshooting) · [ภาษาไทย](#ภาษาไทย-เริ่มต้นใช้งานอย่างย่อ)

## Features

- **Alarms**: 12- or 24-hour time, labels, weekly repeats (weekdays, weekends, every day or your
  own days), one-off dates, shift rotations (for example 4 days on, 2 off), Skip next, alarm
  groups, alarms that delete themselves after ringing, quick naps and "alarm in N minutes".
  Thai public holidays can be skipped automatically (built-in dates or your holiday calendar).
- **Smart alarms**: calendar alarms (a set time before your first event), location alarms (ring
  as you approach a stop or station) and weather-aware alarms (earlier when rain or storms are
  forecast).
- **Sound and vibration**: 18 built-in tones, system ringtones, your own music files or a shuffled
  playlist (up to 100 songs), per-alarm volume, fade-in, vibration patterns. Alarms play on the
  alarm stream (they ring through silent mode and Do Not Disturb) and fall back to a built-in tone
  if your sound cannot play. Experimental Spotify alarms (the alarm's own sound comes back if
  Spotify stops); open Spotify or YouTube Music after dismissing. A spoken briefing reads the
  time, weather and today's events.
- **Snooze and dismiss**: snooze length and limit, shorter snoozes each time, snooze only after a
  mission, automatic snooze or dismiss after ringing too long, flip to snooze, volume / power /
  S Pen buttons.
- **S Pen hover**: hover the S Pen (or a mouse in DeX) over an alarm in the list or the "Next
  alarm" line above it to see its details — when it rings next, repeat, sound and vibration,
  snooze, missions and the extras that are on — without touching the screen.
- **Wake-up missions**: math (four levels), shake, scan a registered QR code or barcode, photograph
  a registered object (recognised on the phone), walk a number of steps, type a sentence, memory
  game and S Pen handwriting (Thai or English). An "Are you awake?" check after dismissing and an
  anti-cheat mode.
- **Ring screen**: full screen over the lock screen, big buttons, time, date, label and weather,
  animated backgrounds that match the theme; a morning screen afterwards with your routine
  checklist, a quote and news headlines. Left with Home while it rings, it is one tap away: the
  *Ringing* banner at the bottom of the app (or the ring notification) brings it back.
- **Clock tools**: world clock, several timers at once with presets, stopwatch with laps, bedside
  night clock.
- **Sleep**: bedtime reminder (with Do Not Disturb and a low-battery warning), wake-up times from
  90-minute sleep cycles, sleep sounds with a timer, sleep and snooze statistics (also from Samsung
  Health through Health Connect), sunrise alarm that brightens the screen.
- **Quick access**: home-screen widgets (next alarm, clock, alarm switches, nap, timer presets) in
  every theme, Quick Settings tiles, app shortcuts, "set an alarm" requests from voice assistants
  and other apps, automation intents ([docs/AUTOMATION.md](docs/AUTOMATION.md)), your next alarm
  on the Always On Display and lock screen, theme-coloured notifications for Edge lighting.
- **Galaxy Watch5**: alarms vibrate on your wrist, snooze or dismiss on the watch, watch-only
  alarms that don't wake the person next to you, smart wake during light sleep, missions on the
  watch, a tile and a complication, and the watch's own naps, timers and stopwatch. The watch rings
  on its own when the phone is out of reach. A ring notification swiped away on the watch comes
  back while the alarm rings, and *Ringing – open* at the top of the watch app leads back to the
  ring screen. Timers and the stopwatch are synced: each device
  shows the other's timers ("On phone" / "On watch") and can pause, resume, add a minute to, stop
  or delete them (the phone can also reset the watch's); a timer that is up rings on the device
  that started it and the other shows it (the watch buzzes once). The stopwatch is one for both:
  start it on the watch, lap on the phone. Switching off *Sync with the watch* (Settings ›
  Integrations › Galaxy Watch) stops all of it; a nap you start on the watch then rings only on
  the watch.
- **SmartThings**: lights that brighten slowly before an alarm, scenes when an alarm rings or is
  dismissed, dimming at bedtime. Your alarm always rings, even when SmartThings cannot be reached.
- **Look and language**: 12 themes (Minimal, Brutal, Retro LCD, Flip Clock, Glass, Material You,
  Terminal, Neon, Paper, Pixel, Analog, AMOLED Black), each with several light and dark palettes
  and a live preview, plus palettes you make yourself (a few colours, the theme works out the rest,
  checked for readability; alarms that use one follow it when you edit or delete it); separate
  fonts for the clock and for text (or your own .ttf / .otf, with Thai text in the theme's Thai
  font); four app icons; English and Thai, Thai numerals and Buddhist-era years; large buttons,
  high contrast, reduced motion and text up to 200 %.
- **Reliability**: exact alarms that survive restarts, updates and time-zone changes, ringing even
  before the first unlock after a restart, a watchdog that repairs the schedule and reports missed
  alarms, an optional alarm guard, a health check with a Samsung setup guide and a real test
  alarm.
- **Settings**: defaults for new alarms, backups to a file or a folder (for example on Google
  Drive), What's new after each update, the full changelog and an About screen (version, build
  date, AI disclaimer, open-source licences).

The complete requirements are in [docs/SPEC.md](docs/SPEC.md); how the code is organised is in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Requirements

- **Phone**: Android 14 or newer (made for the Galaxy S24 Ultra, Android 17, One UI 9).
- **Watch**: Wear OS 4 or newer (Galaxy Watch5), paired with the phone in the Galaxy Wearable app.
- **Computer** to build and install: JDK 21, the Android SDK with *Android SDK Platform 37*
  (minor version 2, `platforms;android-37.2`) and *Platform-Tools* (`adb`). The Gradle wrapper
  downloads everything else.

## Build

Tell Gradle where the SDK is, either with `ANDROID_HOME` or with `sdk.dir` in `local.properties`
in the project root. `local.properties` is never committed; it can also hold `aiModelName`, the
name of the AI model shown in the About screen's AI disclaimer ("not specified" when missing).

```properties
# local.properties (not committed)
sdk.dir=/path/to/android-sdk
aiModelName=<model name for the About screen>
```

### Debug build

```bash
./gradlew :app:assembleDebug :wear:assembleDebug
```

APKs: `app/build/outputs/apk/debug/app-debug.apk` (phone) and
`wear/build/outputs/apk/debug/wear-debug.apk` (watch), signed with your computer's debug key.

### Signed release build

The release build is minified and shrunk (R8). To sign it, create a key once and keep it safe:
**without the same key you cannot update the installed app** (you would have to uninstall it and
lose its data unless you have a backup).

```bash
keytool -genkeypair -v -keystore alarmclock-release.jks -alias alarmclock \
  -keyalg RSA -keysize 4096 -validity 10000
```

Then create `keystore.properties` in the project root (ignored by git, like `*.jks`):

```properties
storeFile=alarmclock-release.jks
storePassword=your-store-password
keyAlias=alarmclock
keyPassword=your-key-password
```

`storeFile` is relative to the project root (an absolute path works too). Build both apps:

```bash
./gradlew :app:assembleRelease :wear:assembleRelease
```

APKs: `app/build/outputs/apk/release/app-release.apk` and
`wear/build/outputs/apk/release/wear-release.apk`. Without `keystore.properties` the files are
called `…-release-unsigned.apk` and cannot be installed.

The phone and the watch app have the same application ID and **must be signed with the same key**
(always install both from the same kind of build, debug with debug or release with release),
otherwise they cannot talk to each other. To check:

```bash
$ANDROID_HOME/build-tools/<version>/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
$ANDROID_HOME/build-tools/<version>/apksigner verify --print-certs wear/build/outputs/apk/release/wear-release.apk
```

Both must show the same SHA-256 certificate digest.

## Install on the Galaxy S24 Ultra

1. **Turn off Auto Blocker** for the install: Settings › Security and privacy › Auto Blocker ›
   off. (It blocks apps from outside the Galaxy Store and the Play Store.)
2. Install the phone APK, either way:
   - **adb**: turn on Developer options (Settings › About phone › Software information › tap
     *Build number* 7 times), then Settings › Developer options › *USB debugging*. Connect the
     phone by USB, accept the prompt on the phone and run
     `adb install -r app/build/outputs/apk/release/app-release.apk`.
   - **Open the APK on the phone**: copy it to the phone (USB, Quick Share, cloud drive), open it
     in *My Files* and allow *Install unknown apps* for My Files when asked.
3. **Turn Auto Blocker back on.**
4. Open **Alarm Clock** and follow the first-run setup below.

## First-run setup

The onboarding walks you through language, theme, permissions, Samsung protection and the watch.
Afterwards, **Settings › Reliability** (the health check) shows anything that is still missing,
with a button that opens the right system screen, and **Settings › Samsung setup** explains each
Samsung step with pictures. On One UI menus move between versions; the app's buttons open the
right screen where it can.

| What | Where | Why |
|---|---|---|
| Notifications | Allow when asked, or Settings › Apps › Alarm Clock › Notifications | The ring notification, timers, reminders |
| Exact alarms | Granted at install (sideloaded alarm clock); the health check warns if not | Alarms ring on the minute |
| Full-screen notifications | Allow when the app asks (Settings › Apps › Alarm Clock › Notifications); keep the *Ringing alarms* category allowed to pop up | The ring screen appears over the lock screen |
| Battery: **Unrestricted** | Settings › Apps › Alarm Clock › Battery › Unrestricted | Android must not stop the app |
| **Never auto sleeping apps** | Settings › Battery › Background usage limits › Never auto sleeping apps (*Never sleeping apps* on some versions) › + › Alarm Clock › Add; remove it from Sleeping / Deep sleeping apps | Samsung Device care must never put the app to sleep |
| Put unused apps to sleep: off | Settings › Battery › Background usage limits | Same |
| Pause app activity if unused: off | Settings › Apps › Alarm Clock | Android must not revoke permissions |
| Auto restart at set times | Settings › Device care › ⋮ › Automation: a time when no alarm rings, or off | A restart in the middle of an alarm |
| Keep open in Recents (optional) | Recents › tap the app icon › Keep open | Extra protection |
| Do Not Disturb access (optional) | Asked by the bedtime setting *Turn on Do Not Disturb* | Lets the app turn Do Not Disturb on at bedtime |
| Location: precise, **Allow all the time** (optional) | Asked when you create a location alarm; Settings › Apps › Alarm Clock › Permissions › Location | Location alarms work with the screen off; weather needs only approximate location |
| Health Connect (optional) | Settings › Integrations › Health Connect in the app › Allow sleep; in Samsung Health ⋮ › Settings › Health Connect, allow Samsung Health to write Sleep | Sleep statistics from your watch |
| Camera, physical activity, calendar (optional) | Asked when you add a QR / photo / steps mission or a calendar alarm | Missions and calendar features |

Finish with **Settings › Reliability › Test alarm**: lock the phone, wait about 10 seconds and
check that the alarm rings and the ring screen appears.

Never use **Force stop** on Alarm Clock: Android then cancels all of its alarms until you open the
app again (the app sets them again and tells you when it starts).

## Galaxy Watch5 app

The watch app is installed once from a computer over Wi-Fi. Use the watch APK from the **same
build** as the phone app (same signing key).

1. On the watch: Settings › About watch › Software information › tap *Software version* 5 times to
   turn on Developer options.
2. Settings › Developer options › turn on *ADB debugging* and *Wireless debugging*. The watch and
   the computer must be on the same Wi-Fi network.
3. Wireless debugging › *Pair new device*: note the pairing code, IP address and port.
4. On the computer (use the addresses your watch shows):

   ```bash
   adb pair 192.168.1.50:37123          # the pairing address; enter the pairing code
   adb connect 192.168.1.50:41235       # the address on the Wireless debugging screen
   adb -s 192.168.1.50:41235 install -r wear/build/outputs/apk/release/wear-release.apk
   ```

5. Open **Alarm Clock** on the watch once and allow what it asks for (notifications; physical
   activity and heart rate for smart wake). On the phone, open Settings › Integrations › Galaxy
   Watch: the watch should show as connected; tap *Sync now* if needed.
6. Turn ADB debugging off again on the watch.

Each alarm can ring on both devices, only on the watch (quiet wake-up on the wrist; the phone
still rings if the watch does not answer) or only on the phone. Add the *Alarm Clock* tile and the
next-alarm complication from the watch face settings.

## SmartThings

Open **Settings › Integrations › SmartThings** in the app and connect in one of two ways:

- **Personal access token** (quick): open the token page from the app
  (https://account.smartthings.com/tokens), sign in with your Samsung account and create a token
  with access to Devices (list, see, control), Scenes (list, run) and Locations (see). Paste it and
  tap *Save and test*. Newly created personal tokens may expire after **24 hours**; the screen
  shows when, and the lights stop working after that.
- **OAuth** (recommended for daily use; the app renews access itself): install the
  [SmartThings CLI](https://github.com/SmartThingsCommunity/smartthings-cli) on a computer, run
  `smartthings apps:create`, choose *OAuth-In App*, select the scopes
  `r:devices:* x:devices:* r:scenes:* x:scenes:* r:locations:*` and add the redirect URI
  `io.github.tweeter042.alarmclock://smartthings-oauth`. Enter the client ID and client secret in
  the app and tap *Sign in with SmartThings*.

Then choose lights for the sunrise and scenes per alarm in the alarm editor, and lights to dim in
the bedtime settings. Tokens and the client secret are stored encrypted on the phone and are never
part of a backup. If SmartThings fails, the alarm rings as usual and a notification says what did
not work. Settings › Integrations shows whether SmartThings is connected, paused or needs a new
sign-in.

## Automation

Tasker, MacroDroid, Automate, app shortcuts and `adb` can turn alarm groups or all alarms on and
off, start a nap and skip the next alarm; voice assistants and other apps can use Android's
standard "set an alarm / timer" requests. Samsung Modes & Routines cannot send intents itself:
see [docs/AUTOMATION.md](docs/AUTOMATION.md) for the actions, extras, examples and a reliable
"Vacation" set-up.

## Backups and updates

- **Settings › Backup & restore**: export to a file and import it again (merge or replace), and
  automatic backups to a folder you choose. Pick a Google Drive folder in the folder picker to keep
  backups off the phone. Secrets (SmartThings tokens) are never included.
- **A new phone** (a backup file, Smart Switch or Google's backup): calendar alarms and holiday
  calendars find their calendars again by account and name once calendar access is allowed. A
  calendar that is not there makes the calendar alarm use every calendar (so it still rings) and
  ask you to *Choose calendars again*; the holiday import waits until you have.
- **Update**: build the new version with the same key, turn Auto Blocker off, install the new APK
  over the old one (`adb install -r …` or open it), turn Auto Blocker on again. Alarms and settings
  stay; *What's new* appears once. Update the watch app the same way.

## Troubleshooting

| Problem | What to do |
|---|---|
| An alarm did not ring | Open Settings › Reliability and fix every red item; check Battery *Unrestricted*, *Never auto sleeping apps* and Auto restart; run the test alarm. A notification tells you about alarms that could not ring (for example the phone was off). Don't force-stop the app. |
| Only a notification, no ring screen | Allow full-screen notifications and keep the *Ringing alarms* notification category allowed to pop up. |
| The ring screen went away while the alarm still rings | You probably pressed Home: tap the *Ringing* banner at the bottom of the app, or the ring notification. On the watch, open the app: *Ringing – open* is at the top. |
| "App not installed" or the install is blocked | Turn Auto Blocker off. If Android reports a conflict with the installed app, that one was signed with another key: export a backup, uninstall, install, import the backup. |
| The watch is not found | Install the phone and watch APKs from the same build (same key), keep the watch connected in Galaxy Wearable with Bluetooth on, open the watch app once, then check Settings › Integrations › Galaxy Watch. |
| Location alarms don't trigger | Location must be on, with *Precise* and *Allow all the time* for Alarm Clock, and the battery set to Unrestricted. |
| SmartThings lights stopped working | A personal token has probably expired (Settings › Integrations then says *New sign-in needed*): create a new one or switch to OAuth. The SmartThings screen shows the last problem. |
| No sleep statistics | Samsung Health must write Sleep to Health Connect and the app must be allowed to read it; data appears after Samsung Health syncs in the morning. |
| No weather | Needs internet and either approximate location or a place chosen in the weather settings. |
| Handwriting mission unavailable | The handwriting model is downloaded once (internet needed): the mission editor offers *Download*. Once it is there, *Manage* opens Settings › Handwriting recognition, where the English and Thai models are downloaded or deleted. |

---

## ภาษาไทย: เริ่มต้นใช้งานอย่างย่อ

นาฬิกาปลุกสำหรับ Galaxy S24 Ultra (Android 17 / One UI 9) พร้อมแอปบน Galaxy Watch5 ติดตั้งเองแบบ
sideload ไม่ผ่าน Play Store วิธี build อยู่ในหัวข้อ [Build](#build) ด้านบน (ต้องใช้ไฟล์
`keystore.properties` และ key เดียวกันทุกครั้งเพื่ออัปเดตทับได้)

### ติดตั้งบนโทรศัพท์

1. ปิด **ตัวบล็อกอัตโนมัติ (Auto Blocker)** ชั่วคราว: การตั้งค่า › ความปลอดภัยและความเป็นส่วนตัว ›
   ตัวบล็อกอัตโนมัติ
2. ติดตั้งไฟล์ `app-release.apk` ด้วย `adb install -r app-release.apk` (เปิด USB debugging ใน
   ตัวเลือกสำหรับนักพัฒนาก่อน) หรือคัดลอกไฟล์ไปที่เครื่องแล้วเปิดด้วยแอป ไฟล์ของฉัน (My Files)
   และอนุญาต "ติดตั้งแอปที่ไม่รู้จัก"
3. เปิดตัวบล็อกอัตโนมัติกลับคืน
4. เปิดแอป **นาฬิกาปลุก** แล้วทำตามขั้นตอนต้อนรับ (ภาษา ธีม สิทธิ์ การป้องกันของ Samsung และนาฬิกา)

### ตั้งค่า Samsung ที่สำคัญ (ไม่อย่างนั้นปลุกอาจไม่ดัง)

- การตั้งค่า › แอปพลิเคชัน › นาฬิกาปลุก › แบตเตอรี่ › **ไม่จำกัด (Unrestricted)**
- การตั้งค่า › แบตเตอรี่ › ขีดจำกัดการใช้งานเบื้องหลัง › **แอปที่ไม่สลีปเลย (Never auto sleeping
  apps)** › + › เลือกนาฬิกาปลุก และนำออกจาก แอปที่สลีป / แอปที่สลีปลึก ถ้ามี
- ในหน้าเดียวกัน ปิด **ให้แอปที่ไม่ได้ใช้เข้าสู่โหมดสลีป (Put unused apps to sleep)**
- การตั้งค่า › แอปพลิเคชัน › นาฬิกาปลุก › ปิด **หยุดกิจกรรมของแอปชั่วคราวหากไม่ได้ใช้**
- อนุญาต **การแจ้งเตือน** และ **การแจ้งเตือนแบบเต็มหน้าจอ** ให้นาฬิกาปลุก
- การดูแลอุปกรณ์ › ⋮ › ระบบอัตโนมัติ › รีสตาร์ตอัตโนมัติตามเวลาที่ตั้ง: เลือกเวลาที่ไม่มีการปลุก
  หรือปิดไว้
- (ไม่บังคับ) หน้าแอปล่าสุด › แตะไอคอนแอป › **เปิดค้างไว้ (Keep open)**
- (ถ้าใช้) ปลุกตามสถานที่: อนุญาตตำแหน่งแบบ **แม่นยำ** และ **อนุญาตตลอดเวลา**; ห้ามรบกวนตอนเข้านอน:
  อนุญาตสิทธิ์ ห้ามรบกวน; สถิติการนอน: อนุญาต Health Connect และให้ Samsung Health ส่งข้อมูลการนอน
- สุดท้ายเปิด การตั้งค่า › **ความพร้อมในการปลุก** › **ทดสอบการปลุก** แล้วล็อกเครื่องรอประมาณ 10 วินาที
- อย่ากด **บังคับหยุด (Force stop)** แอปนี้ เพราะ Android จะยกเลิกปลุกทั้งหมดจนกว่าจะเปิดแอปอีกครั้ง

### ติดตั้งแอปบน Galaxy Watch5

1. บนนาฬิกา: การตั้งค่า › เกี่ยวกับนาฬิกา › ข้อมูลซอฟต์แวร์ › แตะ เวอร์ชันซอฟต์แวร์ 5 ครั้ง
2. การตั้งค่า › ตัวเลือกสำหรับนักพัฒนา › เปิด **ADB debugging** และ **Wireless debugging**
   (นาฬิกาและคอมพิวเตอร์ต้องอยู่ Wi-Fi เดียวกัน)
3. Wireless debugging › Pair new device แล้วจดรหัสจับคู่ IP และพอร์ต
4. บนคอมพิวเตอร์ (ใช้ IP และพอร์ตที่นาฬิกาแสดง):

   ```bash
   adb pair 192.168.1.50:37123          # IP:พอร์ตสำหรับจับคู่ แล้วใส่รหัสจับคู่
   adb connect 192.168.1.50:41235       # IP:พอร์ตที่แสดงในหน้า Wireless debugging
   adb -s 192.168.1.50:41235 install -r wear-release.apk
   ```

5. เปิดแอปนาฬิกาปลุกบนนาฬิกาหนึ่งครั้ง แล้วดูสถานะในโทรศัพท์ที่ การตั้งค่า › การเชื่อมต่อ ›
   Galaxy Watch (แตะ ซิงก์ตอนนี้ ถ้าจำเป็น) เสร็จแล้วปิด ADB debugging

ไฟล์ของโทรศัพท์และนาฬิกาต้องมาจาก build เดียวกัน (key เดียวกัน) ไม่อย่างนั้นสองเครื่องจะเชื่อมกันไม่ได้
