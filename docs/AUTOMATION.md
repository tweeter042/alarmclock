# Automation · การสั่งงานอัตโนมัติ

[English](#english) · [ภาษาไทย](#ภาษาไทย)

---

## English

Alarm Clock can be controlled by other apps: automation apps (Tasker, MacroDroid, Automate),
Samsung Modes & Routines (within its limits, see below), the app's own shortcuts, voice assistants
and `adb`. Nothing here can make an alarm *not ring while it rings*: a ringing alarm with a wake-up
mission is only turned off by doing the mission.

### Actions

Package (application id): `io.github.tweeter042.alarmclock`

| Action | Extras | What it does |
|---|---|---|
| `io.github.tweeter042.alarmclock.action.ENABLE_GROUP` | `group_name` (text) **or** `group_id` (number) | Turns an alarm group on. |
| `io.github.tweeter042.alarmclock.action.DISABLE_GROUP` | `group_name` **or** `group_id` | Turns an alarm group off. |
| `io.github.tweeter042.alarmclock.action.DISABLE_ALL_ALARMS` | – | Turns every alarm off and remembers which ones were on. |
| `io.github.tweeter042.alarmclock.action.ENABLE_ALL_ALARMS` | – | Turns back on the alarms that `DISABLE_ALL_ALARMS` turned off. |
| `io.github.tweeter042.alarmclock.action.START_NAP` | `minutes` (1–720, default 20) | Starts a nap that rings in that many minutes. |
| `io.github.tweeter042.alarmclock.action.SKIP_NEXT` | `alarm_id` (optional) | Skips the next ring of that alarm, or of the alarm that rings next. |

Details:

- **Groups** are found by name, ignoring upper/lower case and spaces around it (`work days` finds
  “Work days”). If several groups have that name, all of them change. `group_id` wins over
  `group_name`; an empty `group_id` (an unset variable in your automation app) is ignored.
- **All alarms on** brings back exactly what **all alarms off** switched off (handy for a
  “Vacation” routine). If there is no such record — for example you switched the alarms off by
  hand — it turns on the repeating alarms only, so an old one-time alarm never rings out of the blue.
- **Skip next** on a repeating alarm skips one ring; the alarm stays on and rings as usual after
  that. A one-time alarm is switched off instead (it would not ring again anyway). Without
  `alarm_id` the alarm that rings next is used; naps and calendar alarms are not skipped.
- Numbers may be sent as numbers or as text (`minutes:25` from Tasker works).
- Invalid requests (unknown group, nap of 0 minutes, …) change nothing; the activity entry point
  shows why in a short message.

### Two ways in

1. **Broadcast — runs silently in the background.** Use this from automation apps.
   - Component: `io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationReceiver`
2. **Activity — confirms with a short toast.** Use this when a tool can only “open an app with an
   intent”, and from `adb`.
   - Component: `io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity`

Both need the calling app to hold the permission `com.android.alarm.permission.SET_ALARM`.
Automation apps that can set alarms themselves (Tasker, MacroDroid, Automate) normally hold it; if
a request seems to do nothing, the sending app lacks it. The app's own shortcuts always work:
Android starts them as Alarm Clock itself.

What the permission does and does not do: `SET_ALARM` is a *normal* permission, which Android
grants without asking to every app that lists it in its manifest. It keeps out apps that do not
declare it — not apps that do. An app that declares it can control your alarms here, just as it
can set and dismiss alarms in any clock app through Android's standard alarm intents (below), so
install automation apps you trust.

### Tasker

Task › **+** › System › **Send Intent**:

| Field | Value |
|---|---|
| Action | `io.github.tweeter042.alarmclock.action.DISABLE_GROUP` |
| Extra | `group_name:Work days` |
| Package | `io.github.tweeter042.alarmclock` |
| Class | `io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationReceiver` |
| Target | Broadcast Receiver |

For a nap: Action `…START_NAP`, Extra `minutes:25`. To see a confirmation instead, use Class
`…automation.AutomationActivity` with Target **Activity**.

### MacroDroid / Automate

MacroDroid: add a **Send Intent** action — Target *Broadcast*, the same action, package, class and
extras (`group_name`, `minutes`, `alarm_id`). Automate: block **Broadcast send** (or
**App start** for the activity) with the same values.

### adb (for testing)

```sh
# Nap for 25 minutes (activity: shows a confirmation)
adb shell am start -n io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity \
  -a io.github.tweeter042.alarmclock.action.START_NAP --ei minutes 25

# Turn the “Work days” group off
adb shell am start -n io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity \
  -a io.github.tweeter042.alarmclock.action.DISABLE_GROUP --es group_name "Work days"

# Skip the next alarm
adb shell am start -n io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity \
  -a io.github.tweeter042.alarmclock.action.SKIP_NEXT
```

The shell user holds `SET_ALARM`, so `adb shell am broadcast` to the receiver works as well.

### Samsung Modes & Routines — what One UI can and cannot do

Honest notes (as far as Samsung documents Modes & Routines up to One UI 8; menus move between
versions, so check on your phone with One UI 9):

- Modes & Routines has **no action that sends an intent or a broadcast to another app**, and apps
  cannot add their own actions to its list. Its **Apps › Open an app** action only launches an app,
  without telling it what to do.
- **App shortcuts** are the closest thing Alarm Clock offers to “an app action”: long-press the app
  icon to see *New alarm*, *Nap 20 min*, *Timer*, *Stopwatch*, *Bedside clock* and one shortcut per
  alarm group (“Work days off” / “Work days on” — the label always says what a tap will do).
  Drag one to the home screen for one-tap control. If your One UI version offers app shortcuts in
  a routine (some versions list them when you pick an app), choose one of these: they run the same
  actions as the table above.
- **Good Lock › Routines+** adds extra actions to Modes & Routines; Samsung does not document an
  intent action there either, so check its list on your phone before relying on it.
- **Reliable set-up for “Vacation turns off all alarms”**: let Tasker or MacroDroid do the sending.
  Both can react to something a routine changes (for example Do Not Disturb, or a Bluetooth/Wi-Fi
  state the routine sets) and then send `DISABLE_ALL_ALARMS`, and `ENABLE_ALL_ALARMS` when it ends.
- Whatever starts it, the alarm engine reschedules immediately and the widgets, tiles and the
  Galaxy Watch follow.

### Other apps and voice assistants (standard alarm intents)

Alarm Clock also answers Android's standard `AlarmClock` intents, which voice assistants and other
apps use. Choose Alarm Clock as the default when Android asks which clock app to use.

| Intent | Notes |
|---|---|
| `SET_ALARM` | Hour, minutes, label, days, ringtone (`silent` or a sound the app can read), vibrate. Without “skip UI” the new alarm's editor opens; without an hour, a new alarm opens. With “skip UI” and no days, the new one-time alarm deletes itself once it has rung, as Android's own clock does. An identical alarm is switched on again instead of being duplicated (it keeps its own settings, including whether it deletes itself). |
| `SET_TIMER` | Length 1 s – 24 h and label; starts at once. Without a length the timer screen opens. |
| `SHOW_ALARMS`, `SHOW_TIMERS` | Open the alarm list or the timers (no permission needed). |
| `DISMISS_ALARM` | The ringing alarm, or an upcoming one within 24 hours (search by next, all, label or time; several matches open the list). A ringing alarm with a wake-up mission is not dismissed. |
| `SNOOZE_ALARM` | Snoozes the ringing alarm for the snooze duration asked for (1–60 minutes), otherwise for the alarm's own snooze length. The alarm's snooze rules still apply: no snooze when it is off, the limit is reached or the wake-up missions come first. |
| `DISMISS_TIMER` | Stops the timers that are ringing. |

Changing alarms or timers needs the caller to hold `com.android.alarm.permission.SET_ALARM`, as
Android specifies.

---

## ภาษาไทย

แอปอื่นสั่งงานนาฬิกาปลุกได้ ทั้งแอปสั่งงานอัตโนมัติ (Tasker, MacroDroid, Automate),
Modes & Routines ของ Samsung (เท่าที่ระบบทำได้ ดูด้านล่าง), ทางลัดของแอปเอง, ผู้ช่วยเสียง และ `adb`
แต่ไม่มีคำสั่งใดทำให้การปลุก *หยุดดังขณะกำลังดัง* ได้ การปลุกที่มีภารกิจปลุกจะปิดได้ด้วยการทำภารกิจให้เสร็จเท่านั้น

### คำสั่งที่ใช้ได้

แพ็กเกจ (application id): `io.github.tweeter042.alarmclock`

| คำสั่ง (action) | ข้อมูลเพิ่ม (extras) | ผลลัพธ์ |
|---|---|---|
| `io.github.tweeter042.alarmclock.action.ENABLE_GROUP` | `group_name` (ข้อความ) **หรือ** `group_id` (ตัวเลข) | เปิดกลุ่มการปลุก |
| `io.github.tweeter042.alarmclock.action.DISABLE_GROUP` | `group_name` **หรือ** `group_id` | ปิดกลุ่มการปลุก |
| `io.github.tweeter042.alarmclock.action.DISABLE_ALL_ALARMS` | – | ปิดการปลุกทั้งหมด และจำไว้ว่ารายการไหนเคยเปิดอยู่ |
| `io.github.tweeter042.alarmclock.action.ENABLE_ALL_ALARMS` | – | เปิดการปลุกที่ `DISABLE_ALL_ALARMS` ปิดไว้กลับคืนมา |
| `io.github.tweeter042.alarmclock.action.START_NAP` | `minutes` (1–720 ค่าเริ่มต้น 20) | เริ่มงีบ แล้วปลุกเมื่อครบจำนวนนาที |
| `io.github.tweeter042.alarmclock.action.SKIP_NEXT` | `alarm_id` (ไม่ใส่ก็ได้) | ข้ามการปลุกครั้งถัดไปของการปลุกนั้น หรือของการปลุกที่จะดังเป็นลำดับถัดไป |

รายละเอียด:

- **กลุ่ม** ค้นหาจากชื่อ โดยไม่สนตัวพิมพ์เล็ก/ใหญ่และช่องว่างหัวท้าย ถ้ามีหลายกลุ่มชื่อเดียวกันจะเปลี่ยนทุกกลุ่ม
  ถ้าใส่ทั้ง `group_id` และ `group_name` จะใช้ `group_id` ส่วน `group_id` ที่ว่างเปล่า (ตัวแปรที่ยังไม่ได้ตั้งค่าในแอปอัตโนมัติ) จะถูกข้ามไป
- **เปิดการปลุกทั้งหมด** จะคืนค่าเฉพาะรายการที่ **ปิดการปลุกทั้งหมด** ปิดไว้ (เหมาะกับรูทีน “ลาพักร้อน”)
  ถ้าไม่มีบันทึกนี้ เช่น ปิดการปลุกเองด้วยมือ จะเปิดเฉพาะการปลุกที่ตั้งให้ดังซ้ำ เพื่อไม่ให้การปลุกครั้งเดียวเก่า ๆ ดังขึ้นมาเอง
- **ข้ามครั้งถัดไป** สำหรับการปลุกที่ดังซ้ำ จะข้ามแค่หนึ่งครั้ง แล้วกลับมาดังตามปกติ ส่วนการปลุกครั้งเดียวจะถูกปิดแทน
  ถ้าไม่ใส่ `alarm_id` จะใช้การปลุกที่จะดังเป็นลำดับถัดไป (ไม่รวมการงีบและการปลุกจากปฏิทิน)
- ส่งตัวเลขเป็นตัวเลขหรือเป็นข้อความก็ได้ (`minutes:25` จาก Tasker ใช้ได้)
- คำสั่งที่ไม่ถูกต้อง (ไม่พบกลุ่ม งีบ 0 นาที ฯลฯ) จะไม่เปลี่ยนแปลงอะไร และช่องทางแบบกิจกรรมจะแสดงข้อความบอกสาเหตุสั้น ๆ

### ช่องทางสั่งงาน 2 แบบ

1. **บรอดแคสต์ — ทำงานเงียบ ๆ เบื้องหลัง** เหมาะกับแอปสั่งงานอัตโนมัติ
   - คอมโพเนนต์: `io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationReceiver`
2. **กิจกรรม (activity) — ยืนยันด้วยข้อความสั้น ๆ** ใช้เมื่อเครื่องมือทำได้แค่ “เปิดแอปพร้อม intent” และใช้กับ `adb`
   - คอมโพเนนต์: `io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity`

ทั้งสองแบบ แอปที่สั่งต้องมีสิทธิ์ `com.android.alarm.permission.SET_ALARM` แอปอัตโนมัติที่ตั้งปลุกเองได้
(Tasker, MacroDroid, Automate) มักมีสิทธิ์นี้อยู่แล้ว ถ้าสั่งแล้วไม่เกิดอะไรขึ้น แสดงว่าแอปที่สั่งไม่มีสิทธิ์นี้
ส่วนทางลัดของแอปเองใช้ได้เสมอ เพราะ Android เปิดทางลัดในนามของนาฬิกาปลุกเอง

สิ่งที่สิทธิ์นี้กันได้และกันไม่ได้: `SET_ALARM` เป็นสิทธิ์ระดับ *ปกติ* ที่ Android ให้แอปทุกแอปที่ประกาศขอไว้ในแมนิเฟสต์โดยไม่ถามคุณ
จึงกันได้เฉพาะแอปที่ไม่ได้ขอสิทธิ์นี้ แอปที่ขอไว้จะสั่งการปลุกของคุณที่นี่ได้ เช่นเดียวกับที่สั่งตั้งหรือปิดปลุกในแอปนาฬิกาใดก็ได้
ผ่าน intent มาตรฐานของ Android (ดูด้านล่าง) จึงควรติดตั้งเฉพาะแอปอัตโนมัติที่ไว้ใจได้

### Tasker

Task › **+** › System › **Send Intent**:

| ช่อง | ค่า |
|---|---|
| Action | `io.github.tweeter042.alarmclock.action.DISABLE_GROUP` |
| Extra | `group_name:วันทำงาน` |
| Package | `io.github.tweeter042.alarmclock` |
| Class | `io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationReceiver` |
| Target | Broadcast Receiver |

ถ้าจะงีบ: Action `…START_NAP` และ Extra `minutes:25` ถ้าอยากเห็นข้อความยืนยัน ให้ใช้ Class
`…automation.AutomationActivity` และ Target เป็น **Activity**

### MacroDroid / Automate

MacroDroid: เพิ่มแอ็กชัน **Send Intent** เลือก Target เป็น *Broadcast* แล้วใส่ action, package,
class และ extras (`group_name`, `minutes`, `alarm_id`) แบบเดียวกัน ส่วน Automate ใช้บล็อก **Broadcast send**
(หรือ **App start** สำหรับแบบกิจกรรม) ด้วยค่าเดียวกัน

### adb (สำหรับทดสอบ)

```sh
# งีบ 25 นาที (แบบกิจกรรม: มีข้อความยืนยัน)
adb shell am start -n io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity \
  -a io.github.tweeter042.alarmclock.action.START_NAP --ei minutes 25

# ปิดกลุ่ม “วันทำงาน”
adb shell am start -n io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity \
  -a io.github.tweeter042.alarmclock.action.DISABLE_GROUP --es group_name "วันทำงาน"

# ข้ามการปลุกครั้งถัดไป
adb shell am start -n io.github.tweeter042.alarmclock/io.github.tweeter042.alarmclock.feature.widgets.automation.AutomationActivity \
  -a io.github.tweeter042.alarmclock.action.SKIP_NEXT
```

ผู้ใช้ shell มีสิทธิ์ `SET_ALARM` จึงใช้ `adb shell am broadcast` ส่งไปยังตัวรับบรอดแคสต์ได้เช่นกัน

### Modes & Routines ของ Samsung — สิ่งที่ One UI ทำได้และทำไม่ได้

ข้อมูลตามจริง (เท่าที่ Samsung ระบุไว้สำหรับ Modes & Routines ถึง One UI 8 เมนูเปลี่ยนไปตามเวอร์ชัน
จึงควรตรวจบนเครื่องที่เป็น One UI 9 อีกครั้ง):

- Modes & Routines **ไม่มีคำสั่งสำหรับส่ง intent หรือบรอดแคสต์ไปยังแอปอื่น** และแอปภายนอกเพิ่มคำสั่งของตัวเองลงในรายการไม่ได้
  คำสั่ง **แอป › เปิดแอป** ทำได้แค่เปิดแอป โดยไม่ได้บอกให้แอปทำอะไร
- **ทางลัดของแอป** ใกล้เคียง “คำสั่งของแอป” ที่สุด: กดค้างที่ไอคอนแอปจะเห็น *ตั้งปลุกใหม่*, *งีบ 20 นาที*,
  *ตัวจับเวลา*, *นาฬิกาจับเวลา*, *นาฬิกาข้างเตียง* และทางลัดของแต่ละกลุ่มการปลุก (“ปิด วันทำงาน” / “เปิด วันทำงาน”
  ชื่อทางลัดบอกเสมอว่าแตะแล้วจะเกิดอะไร) ลากไปไว้ที่หน้าจอหลักเพื่อแตะครั้งเดียวได้เลย
  ถ้า One UI เวอร์ชันของคุณให้เลือกทางลัดของแอปในรูทีนได้ (บางเวอร์ชันแสดงเมื่อเลือกแอป) ให้เลือกทางลัดเหล่านี้
  ซึ่งทำงานเหมือนคำสั่งในตารางด้านบน
- **Good Lock › Routines+** เพิ่มคำสั่งให้ Modes & Routines แต่ Samsung ไม่ได้ระบุว่ามีคำสั่งส่ง intent
  ควรตรวจรายการบนเครื่องก่อนใช้งานจริง
- **วิธีที่ใช้ได้แน่นอนสำหรับ “ลาพักร้อนแล้วปิดการปลุกทั้งหมด”**: ให้ Tasker หรือ MacroDroid เป็นผู้ส่งคำสั่ง
  ทั้งสองแอปตอบสนองต่อสิ่งที่รูทีนเปลี่ยนได้ (เช่น ห้ามรบกวน หรือสถานะ Bluetooth/Wi‑Fi ที่รูทีนตั้งไว้)
  แล้วส่ง `DISABLE_ALL_ALARMS` และส่ง `ENABLE_ALL_ALARMS` เมื่อรูทีนจบ
- ไม่ว่าคำสั่งมาจากที่ใด ระบบปลุกจะตั้งเวลาใหม่ทันที และวิดเจ็ต ไทล์ และ Galaxy Watch จะอัปเดตตาม

### แอปอื่นและผู้ช่วยเสียง (intent มาตรฐานของการปลุก)

นาฬิกาปลุกรองรับ intent `AlarmClock` มาตรฐานของ Android ที่ผู้ช่วยเสียงและแอปอื่นใช้
เมื่อ Android ถามว่าจะใช้แอปนาฬิกาใด ให้เลือกนาฬิกาปลุกเป็นค่าเริ่มต้น

| Intent | หมายเหตุ |
|---|---|
| `SET_ALARM` | ชั่วโมง นาที ชื่อ วัน เสียง (`silent` หรือเสียงที่แอปอ่านได้) และการสั่น ถ้าไม่ได้ขอ “ข้ามหน้าจอ” จะเปิดหน้าแก้ไขการปลุกใหม่ ถ้าไม่ระบุชั่วโมงจะเปิดหน้าตั้งปลุกใหม่ ถ้าขอ “ข้ามหน้าจอ” และไม่ระบุวัน การปลุกครั้งเดียวที่สร้างขึ้นจะลบตัวเองเมื่อดังเสร็จแล้ว เหมือนแอปนาฬิกาของ Android ถ้ามีการปลุกที่เหมือนกันอยู่แล้วจะเปิดอันเดิมแทนการสร้างซ้ำ (อันเดิมคงการตั้งค่าของตัวเองไว้ทั้งหมด รวมถึงจะลบตัวเองหรือไม่) |
| `SET_TIMER` | ระยะเวลา 1 วินาที – 24 ชั่วโมง และชื่อ เริ่มจับเวลาทันที ถ้าไม่ระบุระยะเวลาจะเปิดหน้าตัวจับเวลา |
| `SHOW_ALARMS`, `SHOW_TIMERS` | เปิดรายการปลุก หรือหน้าตัวจับเวลา (ไม่ต้องใช้สิทธิ์) |
| `DISMISS_ALARM` | การปลุกที่กำลังดัง หรือการปลุกที่จะดังภายใน 24 ชั่วโมง (ค้นหาแบบถัดไป ทั้งหมด ตามชื่อ หรือตามเวลา ถ้าตรงหลายรายการจะเปิดรายการปลุกให้เลือก) การปลุกที่กำลังดังและมีภารกิจปลุกจะไม่ถูกปิด |
| `SNOOZE_ALARM` | เลื่อนการปลุกที่กำลังดังตามระยะเวลาที่ขอ (1–60 นาที) ถ้าไม่ระบุจะใช้ระยะเลื่อนปลุกที่ตั้งไว้ในการปลุกนั้น ทั้งนี้ยังใช้กฎการเลื่อนปลุกเดิม คือเลื่อนไม่ได้ถ้าปิดการเลื่อนปลุกไว้ เลื่อนครบจำนวนครั้งแล้ว หรือต้องทำภารกิจปลุกก่อน |
| `DISMISS_TIMER` | หยุดตัวจับเวลาที่กำลังดัง |

การเปลี่ยนการปลุกหรือตัวจับเวลา ผู้เรียกต้องมีสิทธิ์ `com.android.alarm.permission.SET_ALARM` ตามที่ Android กำหนด
