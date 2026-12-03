# SafeShake Data Safety mapping — draft

Not submitted. Review the final release, actual server/provider configuration and all versions distributed on Play before answering the Console form. Optional data still needs disclosure when any user can enable it. An HTTPS connection or a two-hour expiry does not make persisted backend data “ephemeral.” [Google Play Data Safety definitions](https://support.google.com/googleplay/android-developer/answer/10787469).

| Data / behavior | Actual flow | Draft form assessment and verification |
|---|---|---|
| Approximate/precise location | Optional SOS fixes sent by SMS and/or to configured server; only latest backend fix retained | Optional collection for app functionality when live sharing is enabled. Include the location categories the release can transmit. Recipient transfer and processor exceptions require review before selecting “shared.” |
| Voice / sound recordings | Local by default; optional AAC backup and capture metadata sent to server and guardian link holders | Optional audio collection for app functionality when backup is enabled. Stored off-device; not ephemeral. Review sharing using explicit user consent and provider/recipient roles. |
| Contact names and phone numbers | Selected/manual contacts stay in private DataStore; phone numbers are used by SMS carrier/dialer, not uploaded to the Worker | Local-only storage is not off-device developer collection. Document user-directed carrier/recipient transfers and confirm any applicable sharing exception. Do not imply broad contact-book access. |
| SMS message / send status | App creates SOS/check-in texts; the carrier/recipients receive them, local submission status retained | No SMS inbox collection. Review user-directed message transfer against final form categories; no carrier-delivery or recipient-read receipt promise. |
| Network IP / session identifiers | Infrastructure handles IP and rate limits; D1 stores temporary session credential hashes and retained revoked-reader hashes | Review the actual provider logs and current “device or other IDs” definitions. No advertising ID, IMEI or persistent device fingerprint is read by the app. Do not answer “no identifiers” solely because tokens are random. |
| Motion samples | Used transiently on phone for gesture detection | Not transmitted or stored as motion history. |
| App activity / analytics / crash diagnostics | No analytics, ads or remote crash-reporting SDK currently included | No app telemetry intentionally transmitted. Play reports and platform/provider behavior need separate assessment. Future SDKs require a new review. |
| User account | No account/authentication system | Account-creation/deletion questions are not applicable to the current app. Deletion controls still apply to optional data. |

## Security and deletion answers

Release app HTTP clients require HTTPS, disallow redirects and block cleartext. Debug loopback HTTP support is development-only. Completed local audio/retry credentials use AES-GCM/Keystore; contacts/preferences use ordinary private storage. Cloud audio is decrypted before upload so the guardian browser can play it. The server operator and reader-link holders can access cloud data; this is not end-to-end encryption.

Users can remove contacts, clear recent local SOS results, delete recordings and disable future optional sharing. Audio deletion queues remote removal even after backup is disabled. Offline/force-stop delays and recipient-downloaded copies must be explained. Server access expires at the original two-hour deadline; batch cleanup and infrastructure historical retention differ from immediate access revocation. The final operator must supply actual retention for D1 backups, R2 lifecycle fallback, infrastructure logs and revoked hashes. See PHASE_5.md and the policy draft.

Record the final form decisions, provider details and reviewer/date here when the release owner completes the Console form. This draft deliberately leaves interpretation-dependent collection/sharing categories for that final review; it does not claim Play approval or a “no data collected” label.
