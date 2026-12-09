# Nanoleaf Canvas alarm sync

## Codex implementation brief

Build a local Android app that turns a Nanoleaf Canvas installation into a wake-up light for the next alarm on the user's phone. The user continues to set, change and disable alarms in Samsung Clock. For a 07:00 alarm and a 30-minute lead, the panels should start dim at 06:30 and reach the selected brightness at 07:00. Samsung Clock remains responsible for ringing.

The December 2, 2026 chat **“Nanoleaf Wecker Synchronisieren”** supplied the goal, the Android app proposal and the question about routines stored on Canvas. Carry forward Kotlin, Jetpack Compose with Material 3, Android 12+, one Canvas controller and local Wi-Fi. Use Android to schedule the first version. Investigate controller scheduling separately. A phone-triggered sunrise requires the phone to be on and able to reach Canvas when the fade starts.

## 1. Prove the two integrations

| Experiment | Procedure | Evidence to record |
| --- | --- | --- |
| Read Samsung Clock | Build a minimal screen showing the timestamp from `AlarmManager.getNextAlarmClock()`. On the actual phone, create a 07:00 alarm, move it to 07:30, add an earlier alarm, then disable each in turn. Repeat an edit while the app is backgrounded and once after ordinary process death. | Phone model, Android and Clock versions, expected/observed timestamps, and when each change became visible. The API returns one upcoming alarm-clock event exposed by Android. Other apps can supply it. |
| Run a fade on Canvas | Pair locally. Start with the panels off and their previous brightness high. Establish a dim starting level, then request a short brightness transition. Repeat for 30 minutes and for the longest duration offered in the UI. Disconnect the phone after sending the command. | Firmware, starting behavior (including any bright flash), observed intermediate brightness and time to target. A successful HTTP response alone does not establish that the full ramp works. |
| Answer the routines question | Make a temporary, clearly named schedule in the Nanoleaf app. Test with the phone powered off, then with the LAN powered and its internet connection disconnected. Isolate other automation hubs for the second test. Remove the test schedule afterward. Separately check the published API for creating, identifying, replacing and cancelling a single future occurrence. | Record offline execution and third-party write access as two separate findings. Adopt controller scheduling only if both are demonstrated for this firmware and an app-owned occurrence can be replaced or removed without touching the user's schedules. |

If hardware is unavailable to Codex, build the Android path with a fake clock and fake Canvas, and leave the physical checks marked **untested**. Nanoleaf documents Canvas schedules and brightness ramps in its app. I could not verify a public Canvas routine-management endpoint in the published API.

## 2. Build one working path

1. **Pair and test the light.** Start with manual IP entry and a “Test light” button. Use the controller's pairing window and `POST /api/v1/new` on port 16021. Read device identity, model and firmware with the returned token. Send power and brightness commands to `PUT /api/v1/{token}/state`. Add discovery through Android NSD using `_nanoleafapi._tcp` once the manual path works. Store settings in DataStore and encrypt the token with a key held in Android Keystore. Redact token-bearing URLs from logs, disable redirects for authenticated requests, and limit cleartext HTTP use to the selected local Canvas. Handle local-network permission for the chosen target SDK.
2. **Calculate the next sunrise.** Write a pure Kotlin function taking the observed next alarm, current instant, local time zone and settings. Apply the optional morning window to the **alarm time**. Subtract the lead from the alarm instant. If observation occurs inside the sunrise window, begin a shortened fade ending at the alarm. At or after the alarm, skip that occurrence. If the reported alarm is outside the morning window, wait for Android to report another event.
3. **Keep one pending start.** Recalculate after settings changes, app launch/resume, reboot, clock or zone changes, exact-alarm access grants and `ACTION_NEXT_ALARM_CLOCK_CHANGED`. The last action reaches runtime-registered receivers, so it can be missed while the process is absent. Add a unique periodic WorkManager reconciliation while sync is enabled to recover missed edits as a best effort. Use an explicit immutable `PendingIntent` with `setExactAndAllowWhileIdle(RTC_WAKEUP, …)` for the light start. Check `canScheduleExactAlarms()` and offer the system access screen when needed. Use a single pending start and cancel it when sync is disabled or the next alarm disappears.
4. **Validate again before lighting up.** Serialize reconciliation and delivery. Persist an occurrence identifier, settings revision and dispatch status so an old or duplicate delivery can be recognized after restart. Immediately before sending, reread the current alarm and settings. If they differ, discard the stale start and recalculate. Send a bounded sequence of local commands to establish the dim level and request a controller-timed fade for the remaining duration. Use short timeouts within the receiver's execution budget. If the device is unreachable, record the failure. Expire retries at the alarm time. After a successful start, leave manual lighting changes to the user.
5. **Build the dashboard.** Show sync on/off, paired device, next reported alarm, calculated sunrise start and last outcome. Provide the morning-only filter (04:00 inclusive to 11:00 exclusive), lead time (5–60 minutes in 5-minute steps, default 30), start brightness (1–20%) and target brightness (20–100% in 5-point steps). Include an on-screen preview and a separate, explicitly activated hardware test. Offer verified fade durations and curves on hardware. If a long fade fails testing, expose the verified durations and explain the limit. The earlier chat's smooth-start curve is a follow-up once the device can reproduce it.

## 3. Acceptance checks

| Scenario | Expected result |
| --- | --- |
| 07:00 alarm, 30-minute lead, panels initially off | With a verified 30-minute fade, the panels start dim at 06:30 and reach the target around 07:00. Record actual times on a locked phone. The phone alarm still rings. |
| Move 07:00 to 07:30 before 06:30 | The stale 06:30 delivery sends no light command. On reconciliation the new start is 07:00. |
| Disable the only alarm, or turn off sync before the start | Pending work for that occurrence cannot turn on the panels, including a delivery already queued. |
| Enable sync at 06:50 for a 07:00 alarm | The app requests a 10-minute fade. Reopening the app or receiving duplicate broadcasts does not restart it. |
| Morning filter and multiple alarms | A 04:10 alarm can start the light at 03:40. If Android reports 03:00 as the next alarm, the dashboard shows it is filtered. When Android later exposes 07:00, the app replans. |
| Change an alarm with the app process absent | At an old pending start, the app suppresses the obsolete command. A newly added or earlier alarm may be seen late. Record the observed detection delay and whether a sunrise was shortened or missed. |
| Reboot, time-zone change, daylight-saving transition, permission revoked | Rebuild from the current Android alarm when available. Handle first unlock after reboot. Show when exact timing needs access. Verify a repeated local time using its actual instant. |
| Wi-Fi down, controller address changed, token rejected | No late sunrise after the alarm. Show the failure and offer rediscovery or re-pairing as appropriate. Confirm device identity before reusing a credential at a changed address. |

## Handoff

Start with the alarm display and manual light test, then connect them through the pure planner and Android scheduler. Keep platform calls at the edges so tests can simulate alarm edits, clock changes, duplicate deliveries and controller failures. Verify a debug build, lint and unit tests using the repository's Gradle wrapper. Deliver the app with setup instructions, results for each acceptance check, and the phone/firmware used for physical tests. Distinguish a simulated pass from a measured sunrise.

## Technical references

- [Android AlarmManager — next alarm, registered receivers and exact alarms](https://developer.android.com/reference/android/app/AlarmManager)
- [Android guide to scheduling alarms and handling exact-alarm access](https://developer.android.com/develop/background-work/services/alarms)
- [Android local-network access across target SDK versions](https://developer.android.com/privacy-and-security/local-network-permission)
- [Nanoleaf local API quick start — discovery, pairing and state control](https://support.nanoleaf.me/hc/en-us/articles/41105798500628-API-Quick-Start-Guide)
- [Nanoleaf Light Panels Open API, including Canvas](https://nanoleaf.atlassian.net/wiki/x/QoBBpg)
- [Nanoleaf's instructions for schedules and brightness ramps](https://support.nanoleaf.me/hc/en-us/articles/36323864944532-In-the-App-Feature-Create-Automate-Schedules)
