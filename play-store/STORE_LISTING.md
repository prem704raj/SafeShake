# SafeShake listing and assets — draft

Owner must approve the final brand, category, audience, support details and demonstrated compatibility before publication. No listing was uploaded.

## App name

SafeShake

## Short description

Shake flashlight shortcuts and opt-in SOS tools for trusted contacts.

## Full description

Prepare your phone before you go out. SafeShake lets you arm a visible Safety Mode so deliberate shake gestures can activate useful safety actions while monitoring remains running.

Two deliberate shakes toggle the flashlight on supported phones. Five shakes start an SOS countdown, with time to cancel an accidental trigger. Test gestures helps you try detection without sending messages or recording audio.

Choose the SOS tools you want:

- A local siren and flashlight strobe.
- Optional SMS to saved trusted contacts using your default SMS SIM.
- Optional location in an alert and an expiring private browser link.
- A primary-contact shortcut that opens your phone dialer.
- Optional SOS microphone recording, encrypted local clips and playback/deletion controls.
- Optional audio backup through the private SOS link, when a compatible trusted server is configured.

SMS, location, recording and cloud sharing are off by default and explained before enabling. Arm Safety Mode from the app before relying on gestures. Android shows an ongoing notification; you can disarm and stop an SOS. After reboot, force-stop or permission changes, open the app and check its state again.

Audio capture starts only during SOS, with Android's microphone indicator. Shared links expire at their original two-hour deadline, including audio after “I'm safe”. You can request clip deletion; offline deletion may be delayed and downloaded copies cannot be recalled.

Phone hardware, Android/OEM restrictions, permissions, battery, signal and internet affect availability. SMS charges may apply. Submission/guardian acknowledgement does not guarantee delivery or assistance. SafeShake does not dispatch police or emergency services. Use your phone's emergency calling functions when needed.

## Asset inventory and screenshot plan

`assets/store-icon-512.png` is a 512×512 32-bit PNG with an opaque alpha channel, derived from the app's shield/bolt identity. `assets/feature-graphic-1024x500.png` is a 1024×500 24-bit PNG without alpha. Both have editable SVG sources and a reproducible exporter in `tools/generate-store-assets.py`. Visually review the final brand/artwork before uploading. [Google Play graphic asset guidance](https://support.google.com/googleplay/android-developer/answer/9866151).

Suggested icon alt text: “SafeShake teal shield with a white lightning bolt.” Suggested feature graphic alt text: “SafeShake: Arm, shake and act, with two shakes for flashlight and five for SOS.”

Actual app screenshots captured during Phase 6 are development previews, not proof of physical-device acceptance or completed hosting. Five 1080×2160 RGB PNGs are in `assets/screenshots`: Home (disarmed), Test (idle), Phone checks (optional microphone/location off), Audio (empty), and Privacy (labelled development draft). See `assets/screenshots/README.md` for provenance and alt text. For the shipping listing, recapture Home/armed status, Test gestures, permission/phone checks and Audio from the signed final build. Use consenting dummy contact data and no private tokens/precise real locations. Do not add fake emergency-delivery confirmations or guarantee language to screenshots. A working configured server is needed before showcasing cloud features as ready to use.
