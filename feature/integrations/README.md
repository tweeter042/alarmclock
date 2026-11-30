# feature:integrations

Weather (Open-Meteo), Thai public holidays, calendar alarms, location alarms (geofences),
text-to-speech, the spoken morning briefing, quotes and news headlines — the services behind the
`AppGraph` integration members, plus their settings screens.

## Wiring (:app)

```kotlin
val integrations = IntegrationServices(
    app, data.settings, data.holidays, data.locationAlarms, appScope,
    calendarRules = data.calendarRules,                          // restored calendar choices
    calendarIdsAreThisPhones = { !RestoredData.isMarked(app) },  // :app backup/RestoredData
)

// AppGraph
weather = integrations.weather            // WeatherProvider
holidayProvider = integrations.holidayProvider
calendar = integrations.calendar          // CalendarSource
speaker = integrations.speaker
briefing = integrations.briefing
quotes = integrations.quotes
news = integrations.news

// Engine
EngineDependencies(
    hooks = CompositeEngineHooks(listOf(WidgetRefreshHooks(app), integrations.hooks)),
    speaker = integrations.speaker, briefing = integrations.briefing, weather = integrations.weather,
    holidays = integrations.holidayProvider, calendar = integrations.engineCalendar, …
)

// Application.onCreate (Direct Boot safe, returns at once)
integrations.start()
```

- Construction does no I/O; every member is created on first use. All caches (weather snapshot +
  hourly forecast, the next 36 h of calendar events, news headlines) live in device-protected
  storage (`no_backup/integrations/`), so the ring screen and the briefing work before the first
  unlock and offline.
- `start()` waits for the first unlock when needed, then keeps the geofences equal to the enabled
  location alarms, schedules the periodic jobs (weather every 3 h with a network connection while
  weather is on; geofence repair every 6 h while a location alarm is on) and re-imports the holiday
  calendars once a week. `IntegrationsBootReceiver` does the same after boot and app updates.
- `hooks` (`IntegrationHooks`): on `PreAlarmKind.PREFETCH` it refreshes the weather (shared with the
  engine's own prefetch: refreshes are single-flight), caches the calendar (a read that fails keeps
  the last good copy instead of caching "no events") and warms the news cache, within 7 s.
- `engineCalendar` is `calendar` for the alarm engine: its `events()` throws
  `CalendarUnreadableException` when the calendar cannot be read (before the first unlock, provider
  failing), so the engine keeps the calendar alarms it planned before instead of dropping them.
- WorkManager is used through `Configuration.Provider` (the Application already implements it).

## Services

| Member | Implementation | Notes |
|---|---|---|
| `weather` | `OpenMeteoWeatherProvider` | DEVICE mode: `LocationManager` (fused → network → GPS, approximate permission), last known fix, previous fix. MANUAL: the chosen place. Snapshot < 15 min reused unless forced. `conditionAt` reads the cached hourly forecast (refreshes it when older than 3 h; never uses one older than 24 h). WMO codes → `WeatherCondition` in `WmoCodes` (all of WMO 4677). |
| `holidayProvider` | `DefaultHolidayProvider` | See *Holidays* below. `holidayDates` only reads settings + the repository (ring path, fast). |
| `calendar` | `ContentCalendarSource` | `CalendarContract.Instances`, cancelled and declined instances left out; never throws (empty without permission or before unlock). `CalendarReader.readEvents` tells the two apart: null when the calendar could not be read (no permission, provider unavailable or failing), a list — maybe empty — when it was. |
| `speaker` | `TtsSpeaker` | Lazy TextToSpeech, `USAGE_ALARM` when `useAlarmStream`, Thai/English voice or nothing (returns false), chunks long text, suspends until spoken/stopped/timeout, shuts the engine down after 2 min idle. |
| `briefing` | `DefaultBriefingComposer` | Natural EN/TH sentences from `integ_briefing_*` (`BriefingText`): greeting, time (Thai voices get the time in words), date with the Buddhist year when chosen, label, weather in the user's unit, today's events (count + first three), quote. Sources run in parallel with their own time limits; cached data first. `Briefing.eventsAvailable` is false when today's events are unknown (no permission; calendar unreadable or too slow with no recent prefetched copy): the events are then empty and not spoken; true also when there are simply no events. |
| `quotes` | `ResourceQuoteProvider` | 64 original lines per language (`integ_quotes`, EN/TH aligned), one per day (`QuoteRotation`). |
| `news` | `FeedNewsProvider` | `settings.morning.newsFeedUrl` (http → https), RSS 2.0 / RSS 1.0 / Atom via XmlPullParser (`FeedParser`), cached 1 h, up to 12 h old headlines when offline. |

Failures are `Result.failure(IntegrationException)`; every `IntegrationException` is a
`LocalizedError` (`integ_error_*`), so any screen can show it with `ErrorState`.

## Holidays

- Built-in: fixed-date Thai holidays generated for any year (`ThaiHolidayGenerator`, names in
  `integ_holiday_*`) while `settings.holidays.builtInThai`. Lunar holidays and substitution days
  come from a calendar import (the screen says so).
- **Switching a built-in holiday off** stores an *override row* in the holiday repository:
  `source = BUILT_IN, enabled = false` on that date (one built-in holiday per date). Switching it on
  deletes the row. Override rows are backed up with the other holidays; without the provider the
  engine ignores them anyway (they are disabled). See `HolidayMerge` / `setHolidayEnabled`.
- Calendar import: all-day events of `settings.holidays.calendarIds` from 1 January last year to 31
  December in two years → `replaceSource(CALENDAR, …)`. English and Thai calendars chosen together
  give one holiday with both names; Google "Observance" events are imported switched off; the user's
  switches survive re-imports. Holiday-looking calendars are recognised by
  `HolidayCalendarHeuristics` (`#holiday@group.v.calendar.google.com`, "holiday", "วันหยุด", …).
  Holiday calendars restored from another install are imported only once they are found again on
  this phone (see *Calendar choices after a restore*): until then, and while they must be chosen
  again, `importFromCalendars` imports nothing and the restored CALENDAR holidays stay.

## Calendar choices after a restore

Calendar ids (`CalendarContract.Calendars._ID`) are numbered by each phone's calendar provider, so
the chosen calendars of calendar alarm rules and of the holiday import are kept with their
identity (core:model `CalendarIdentity`: account type and name, owner account, display name), and
a restored choice carries a `CalendarChoiceState`:

- Restored (core:data JSON restore, :app `backup/RestoredData` after Android's cloud backup or
  device transfer; core:model `restoredFrom`): with identities `RESTORED` — on another phone (or
  from data that does not say which phone made it) its ids are not used meanwhile, so a rule matches
  every calendar and the holiday import waits; on the same phone the ids stay while they are
  checked. Saved without identities (before 1.1.1): kept on the same phone, otherwise
  `CHOOSE_AGAIN` with no ids.
- `CalendarChoices.find` looks a calendar up by the same account and owner account (a Google
  calendar's own address, so a renamed calendar is found), else the same account and name where an
  owner is unknown, else the same owner address in another account of the same kind (a public
  holiday calendar subscribed there); among several only the same name counts, or, restored on the
  phone that chose it, the same id.
  All found → `OK` with this phone's ids; any missing → `CHOOSE_AGAIN`: a rule matches every calendar
  (its alarms still ring), no holidays are imported, and the identities stay for a later try (an
  account that syncs later).
- `CalendarChoiceKeeper` (`IntegrationServices.calendarChoices`) runs it as soon as the calendar can
  be read: at every start after unlock (before the start-up holiday import), when a restore while
  the app runs leaves a `RESTORED` choice, before every holiday import, when the app comes to the
  foreground with a choice waiting (`IntegrationServices.findRestoredCalendars`, called by :app:
  calendar access may have been allowed in the system settings), and when the rule list, a rule's
  editor or the holidays screen read the calendars (each finds both kinds). Without READ_CALENDAR,
  or while the provider lists no calendars, nothing changes. Never on the ring path.
- Picking calendars stores their identities (`CalendarChoices.chosen`); the start-up run also
  records identities for choices saved before they were kept, unless data Android restored still
  waits to be handled (`calendarIdsAreThisPhones`, from :app).
- The rule list and editor and the holidays screen show *Choose calendars again* (with why, in the
  editor) for `CHOOSE_AGAIN`, and for a rule none of whose calendars is on this phone any more
  (deleted; it reads no events) — until the user confirms a choice in the chooser.

## Calendar alarms

`CalendarRulePlanner` is the same pure selection as the engine's `CalendarAlarmPlanner` (first
non-ignored event of the day matching keyword/calendars/days, `begin − minutesBefore` raised to
`earliest`, day skipped when later than `latest`). The editor previews today and tomorrow with
`planFor`, the list shows `nextOccurrence`.

## Location alarms

- `GeofenceRegistrar.create(context, repository).sync(reason)` registers every enabled alarm
  (radius 100–5000 m, ENTER or EXIT, no initial trigger) and records a `GeofenceStatus`
  (`LocationAlarmState`). Needs precise location **and** "Allow all the time"; the list screen walks
  the user through both, in order, plus the location switch.
- `GeofenceBroadcastReceiver` → `LocationAlarmTrigger`: `LocationAlarmRules.decide` (enabled,
  transition, active window incl. overnight windows, 10-minute cooldown for repeating alarms) →
  `engine.triggerNow(RingKind.LOCATION, id, template labelled with the alarm)`; one-shot alarms are
  switched off.
- Map: osmdroid (`OsmLocationMap`), user agent = package name, tiles cached in `cacheDir/osmdroid`,
  "© OpenStreetMap contributors" always shown, tiles inverted on dark themes.

## Screens

`integrationsGraph(navController)`: `WeatherSettingsRoute`, `HolidaysRoute`, `CalendarRulesRoute`,
`CalendarRuleEditRoute`, `LocationAlarmsRoute`, `LocationAlarmEditRoute`. Each screen is a stateless
composable + `*Actions` + a ViewModel built with `appViewModel { graph -> … }`; editors keep their
draft in `SavedStateHandle` and ask before discarding changes. Sound templates ("copy sound &
missions from an alarm") use `Templates.fromAlarm` (no time, repeat, label, smart wake, sunrise or
weather adjustment).

## Tests

`./gradlew :feature:integrations:testDebugUnitTest` — JVM tests for all pure logic (fixtures in
`src/test/resources/fixtures`), Robolectric for resources, feeds, preferences and WorkManager,
ViewModel tests with fakes, counts in Thai numerals (`ThaiNumeralsTest`: location status, template
missions, holiday import), and Roborazzi screenshots in Minimal (light), Neon (dark), Thai and
200 % font (`build/screenshots-out/integ_*.png`).
