# SafeShake device acceptance and battery/gesture protocol

**No physical-device acceptance has been completed in this workspace.** API 34 emulator tests verify mechanics; emulated recording and battery values do not validate real speech, sensor false positives, carrier delivery or battery consumption. Record actual evidence below before release.

| Device / OS | Locked gestures | SOS cancel/end | Mic speech / interruptions | Location / offline end | SIM / SMS | Battery / OEM | Accessibility | Evidence |
|---|---|---|---|---|---|---|---|---|
| API 34 audit34 emulator | Synthetic mechanics only | 18 tests passed | AAC container/lifecycle only | Local API/retry checks | No real carrier | Not a battery measurement; system QA failures recorded | Visual Home/Settings font scale 1.3; TalkBack pending | .validation/phase6-instrumentation-final.log; PHASE_6.md |
| Pixel / Android 14–16 physical | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Pending |
| Samsung / supported Android physical | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Pending |
| Xiaomi/OnePlus/Vivo/Oppo/Realme intended phones | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Pending |
| Android 8–13 minimum/legacy acceptance | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Pending |
| Other supported/latest OS versions | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Pending |

Choose the actual supported/tested device set before launch. The SDK minimum does not prove every supported OS/OEM is reliable. If a capability is unreliable on a tested device, fix it, disable it with an explanation, or narrow the stated compatibility.

## Gesture calibration

Use Test gestures first; use real SOS only with consenting test recipients/settings. For each sensitivity, record 20 double-shake and 20 five-shake attempts in hand, pocket and bag with screen on/off/locked. Record intended gesture, detected result, latency, false triggers and cooldown behavior. Then record at least 30 minutes each of walking, running, stairs, vehicle movement and routine phone handling. Include sustained movement and a single jolt. The Phase 6 detector now requires a valley before counting another peak; synthetic tests cannot establish real-world accuracy.

Record misses/false triggers as counts and denominators. Set and justify acceptance targets with real data; no accuracy percentage is asserted by this build. Do not collect personal emergency location/audio as a gesture dataset.

## Battery and lifecycle

Compare disarmed versus armed idle for at least two matched two-hour runs at similar charge, radios, screen state, background apps and temperature. Measure separately with location/microphone options prepared but no active SOS, and during test SOS. Record start/end battery %, duration, app background time and settings; repeat instead of attributing all drain from one run to SafeShake.

On a dedicated test phone, capture `adb shell dumpsys batterystats` / Android Studio power/CPU traces. Reset batterystats only if the test owner intends it; never do this on a user's everyday phone without authorization. No battery-optimization exemption or wake lock for permanent sensing is added by SafeShake itself. Test battery saver and each OEM's default background restrictions, removal from Recents, process kill, force-stop and reboot. Confirm UI never silently promises monitoring after the owner process is gone; recovery workers may perform already authorized network retries but cannot re-arm capture.

## Permissions, interruption and storage

Test first denial, repeated denial, notification channel/app disable, approximate-only location, phone location off, microphone privacy toggle, revocation while armed, another recorder/call, full storage and process death mid-segment. Confirm explanatory states, SOS isolation, no recording during countdown/Test and no automatic sensing restart. Verify seven-day cleanup scheduling/delays, deletion after offline backup, key loss and reader expiry against a deployed test backend.

## Carrier and accessibility

Use consenting recipients and record default/no/default-choice SIM, dual SIM, no signal and multipart message outcomes. Submission is not delivery; verify recipient receipt separately and record both. Test TalkBack focus/labels, 1.3×/2× font scale, display enlargement, landscape and long contact names. Check that Cancel/Disarm/I'm safe remain reachable; inspect Play pre-launch report findings before closed testing.

## Evidence log template

Date • tester • device/model • OS/build • app version/signature • settings • scenario • expected behavior • actual result • pass/fail • screenshot/log/trace path • issue/fix/retest. Redact contacts, coordinates and reader/writer credentials before sharing evidence.
