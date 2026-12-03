# Development screenshot previews

Captured from the actual SafeShake **0.6.0 / code 6 debug APK**, on the owned API 34 `audit34` emulator on 8 October 2026. These are local previews; recapture the signed final release before publication, especially after finalizing publisher/privacy text.

The emulator viewport was set to 1080×2160 at normal font scale. Screens were captured using adb `screencap`; exports preserve the screenshot pixels while converting to 24-bit RGB PNG without alpha. No UI content was retouched or fabricated. Optional SMS, location, live tracking, recording and backup remained off; there are no real contacts, locations, credentials or audio clips in these captures. Emulator battery/clock values are not real-device measurements.

| File | State | Suggested alt text |
|---|---|---|
| 01-home.png | Safety Mode disarmed | SafeShake Home with the Arm Safety Mode button and two-shake flashlight/five-shake SOS guidance. |
| 02-test.png | Test idle, zero events | Gesture test screen with zero detected gestures and a Start test button. |
| 03-phone-checks.png | Notifications enabled; optional location/mic off | Phone checks with sensor, notifications, battery, privacy policy and phone-settings controls. |
| 04-audio.png | No saved recordings | Emergency audio screen explaining local encryption and recording setup. |
| 05-privacy.png | Offline policy development draft | Bundled privacy policy clearly showing pending publisher details and development text. |

The Home/Settings pages scroll; these images show one viewport. Large-font visual checks were kept separately in `.validation`, not substituted into these normal-font previews. The screenshots do not demonstrate working carrier delivery, physical shake calibration, speech quality, a production backend or Play approval.
