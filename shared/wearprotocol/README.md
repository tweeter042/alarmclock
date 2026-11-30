# shared:wearprotocol — phone ⇄ Galaxy Watch protocol

The Wearable Data Layer paths and JSON payloads shared by the phone (feature:connected `wear/`) and
the watch app (`:wear`). Pure Kotlin on `core:model`; minSdk 33 like the watch.

- `WearProtocol.kt` — `WearPaths` (every path and both capability names), alarms
  (`WearAlarmsPayload`, `WearAlarm`, `WearMission`), appearance, rings (`WearRingPayload`,
  `WearRingSnoozed`, `WearRingStopped`, `WearRingAction`), smart wake, alarm switch, nap, the test
  vibration, and `WearCodec` (UTF-8 JSON with `ModelJson`).
- `ClockSync.kt` — timers and the stopwatch shared by both devices: `WearTimer` /
  `WearTimersPayload` (`stamped`: keeps the time of unchanged timers), `WearTimerCommand` /
  `WearTimerAction`, `WearStopwatchPayload` and `StopwatchSync.shouldAdopt` (last writer wins by
  `updatedAt`, ties go to the phone, an equal copy is never taken over).

The table of paths, who sends them and what they carry is in `docs/ARCHITECTURE.md` §4.5.

## Ownership

- **Alarms**: the phone computes every occurrence; the watch schedules its own exact alarms from
  them so it rings with the phone away. Rings are correlated by ring id, else by alarm and
  occurrence.
- **Timers**: each device owns the timers it started and publishes all of them as one item
  (`PHONE_TIMERS` / `WATCH_TIMERS`). The other device shows them counting down from `endAt` (wall
  clock) and changes them only through `MSG_TIMER_COMMAND` to the owner, which applies the
  request like its own buttons and publishes the result. A running timer more than a minute past
  its end without news is stale (`WearTimer.isStaleAt`): shown as not connected.
- **A phone timer that is up** rings on the phone; the watch rings it too only when
  `WearRingPayload.ringsOnWatch()` (WATCH_ONLY, or a phone too old to send `watchMode`), otherwise
  it shows it ringing with one vibration.
- **Naps** the watch asks for are set on the phone (`WearNapRequest`; with `ringOnWatch` the
  phone's nap is never phone-only, so the watch gets its RING_STARTED); the watch keeps a backup
  that rings a moment after the nap's end if the phone's ring never reached it (at most 10
  minutes late). While the phone does not sync with the watch (no `ALARMS` item) the watch sends
  no request: the phone would send none of the nap's ring messages, so the nap is the watch's
  alone.
- **Stopwatch**: one for both devices; each publishes its copy after every change
  (`PHONE_STOPWATCH` / `WATCH_STOPWATCH`) and takes over the other's when it is newer.

## Compatibility

Phone and watch apps are updated together but either may briefly run an older build:

- Fields are only added, each with a default that reproduces the old behaviour (`ModelJson`
  ignores unknown keys and falls back to the default for an unknown enum value), so payloads of
  older and newer builds still decode. A required field is only one whose absence must fail
  (e.g. `WearTimerCommand.action`: an unknown request is refused, never guessed).
- New features get new paths, which older builds ignore. Every path a device receives must be in
  its listener service's manifest filter (watch: the `/alarmclock` prefix for items and messages;
  phone: the `/alarmclock` prefix for messages and the watch's item paths one by one).

## Tests

`./gradlew :shared:wearprotocol:testDebugUnitTest` — round trips of every payload, payloads of
older and newer builds, the snooze and mission rules mirrored from the phone, upcoming
occurrences, path uniqueness, and the clock sync (`ClockSyncTest`: timer countdown and staleness,
stamping, which phone timer rings on the watch, last writer wins).
