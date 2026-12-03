# SafeShake permissions and review demonstration — draft

Owner must tailor and submit the actual Console declarations. These statements describe the implemented behavior; approval has not been obtained.

## SEND_SMS exception rationale

SafeShake's core safety workflow lets a user save up to five trusted contacts and deliberately arm gesture monitoring before going out. After an SOS gesture or the armed SOS button, a cancellable five-second countdown completes before optional automated SMS is submitted to those contacts. Location is included only when separately enabled/available. SMS is off by default, disclosed before permission, uses the configured default SMS SIM and may incur carrier charges. Test gestures never send SMS. An optional check-in is sent only after the user presses “I'm safe” during an active SOS and enabled that option. The app does not read inboxes, call logs or SMS history, and failed SMS is not automatically retried.

Request the physical safety/emergency alert exception for **SEND_SMS only**. Google's exception listing includes that use case, but reviewers determine eligibility. [Restricted SMS permission policy](https://support.google.com/googleplay/android-developer/answer/10208820).

If rejected, the current automatic SMS feature cannot ship unchanged on Play. Remove SEND_SMS and its dispatcher/UI/disclosures and provide a user-initiated compose/share route, then rebuild and re-test. Do not add default-SMS-handler or accessibility-service behavior just to obtain the permission.

## Foreground service rationale

| Declared type | User-visible purpose | Start / stop |
|---|---|---|
| specialUse | Deliberate accelerometer shake monitoring in user-armed Safety Mode, including locked screen | Starts from visible Arm; persistent notification with Disarm; no automatic monitoring restart |
| location | Opt-in SOS current/live fixes after visible arming prepares while-in-use access | No idle armed collection; stops at SOS end/disarm, interruption or fixed live-link expiry |
| microphone | Opt-in SOS AAC recording after visible arming prepares while-in-use access | No recording while merely armed or during countdown/Test; ends on SOS end/disarm/interruption, bounded to 30 minutes |

Explain why the intended feature needs an already prepared foreground service when the phone is locked. Android/Play can still restrict or reject a specific service use; only tested behavior should appear in the listing. Declaring types in the manifest is not approval. [FGS declaration requirements](https://support.google.com/googleplay/android-developer/answer/13392821).

No BACKGROUND_LOCATION, CALL_PHONE, CAMERA, READ_CONTACTS, SMS-read, call-log, accessibility, exact-alarm or full-screen-intent permission is requested by the app. Torch uses CameraManager; the call shortcut opens ACTION_DIAL. AndroidX WorkManager adds boot/network/wake capabilities for authorized retries and cleanup, not automatic sensing.

## Reviewer walkthrough / video outline

Use a physical phone, consenting test recipients and a working HTTPS test backend. Do not include real private tokens, passwords, contact details or precise home locations in a public demo.

1. Show a fresh install with SMS/location/recording/backup off. Open Phone checks and the bundled/published privacy policy.
2. Add a consenting test contact manually or via the system picker. Show that no broad contact permission is requested.
3. Show SMS/location/microphone/live-sharing/backup disclosures before their permission/settings actions. Deny a permission and demonstrate the explanation/fallback.
4. Arm from the visible app. Show the persistent notification, microphone readiness without capture, and double-shake flashlight on/off on supported hardware.
5. Show a five-shake countdown and cancellation without messages or recording. Demonstrate Test gestures separately, emphasizing simulation.
6. Run a real SOS with test settings. Show chosen SMS submission status, labelled location and the test guardian page. Explain that submission/acknowledgement is not recipient delivery/help dispatch.
7. Show Android's microphone indicator and a saved clip. Demonstrate guardian audio loading only when backup is enabled.
8. Press “I'm safe”, show capture/location stopping, guardian state and the original audio/link expiry. Demonstrate deleting a clip and offline deletion retry.
9. Disarm; disable notifications and show arming refusal/phone-settings help. Revoke sensitive permission, reopen and re-arm explicitly; no background restart should be promised.

Attach a working backend origin and step-by-step configuration in app-access instructions. No login is needed. Record platform/device/version, actual observations and reviewer access separately. Never claim Android 12–17/OEM coverage from the API 34 emulator.
