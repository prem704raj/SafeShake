# SafeShake privacy policy — publication draft

**Release gate:** supply the publisher identity, privacy contact, actual server/provider retention and public URL before publishing. This file mirrors the bundled app policy; edit both when finalizing.

SafeShake privacy policy
Development policy text • Updated 8 October 2026

What SafeShake does
SafeShake is a user-armed personal safety utility. While armed, a visible foreground service watches deliberate shake gestures. Optional SOS features send alerts to your saved contacts, obtain location, share an expiring browser link or record microphone audio. Permission alone does not enable a feature; SMS, location, live sharing, recording and audio backup each require their setting to be enabled. No emergency service dispatch or successful delivery is guaranteed.

Data on your phone
Shake samples are processed on the phone and are not uploaded or saved as motion history. Contact names/numbers and preferences remain in private app storage until you remove them or clear/uninstall the app. Contacts use ordinary private app storage, not the recording encryption scheme. The most recent SMS status and optional location link can remain locally until cleared or replaced. Completed audio and pending session credentials are encrypted locally using an Android Keystore key in no-backup storage. Unfinished recording and playback use temporary private plaintext files. Android app backup is disabled.

Location and alerts
If enabled, location is requested during an SOS or an explicit location preview. While armed, location service access is prepared so SOS can work after the screen is locked; continuous location collection does not run during idle arming. Approximate location is supported. A fresh or labelled recent fix may be sent in a Maps link by SMS. Your mobile carrier and recipients receive the message and phone numbers. Opening a Maps link uses the chosen external maps/browser provider, whose privacy terms apply. SafeShake does not read SMS history, call logs or the full contact book. The call shortcut opens the phone dialer and requires your action.

Optional server sharing
If you enable live sharing, the server you configure receives the latest reported position, accuracy/time, session status and acknowledgement. It processes network metadata such as the connecting IP address. The current Cloudflare implementation stores hashes of separate reader/writer credentials, not raw credentials or saved contact lists. Anyone with the private reader link can view and acknowledge the session. An acknowledgement does not confirm that help is coming. This app has no account, advertising, analytics or remote crash-reporting SDK.

Optional microphone and audio backup
Recording begins only during SOS when opted in and prepared from visible arming. Android indicates microphone use. Completed clips stay on the phone unless you separately enable audio backup. Backup sends playable AAC audio and capture metadata to your configured server; the server operator and anyone holding the SOS link can listen. Release network requests use HTTPS and cloud storage uses provider-managed encryption at rest. This is not end-to-end encryption. Only enable backup for a server you trust. A call, privacy control, another microphone user, siren, device restriction or sudden process interruption can affect recording.

Retention and deletion
Local audio older than seven days is removed when the app or scheduled cleanup runs; Android can delay background work. Recording targets one-minute segments, stops after 30 minutes per SOS and reserves space against a 50 MiB local storage budget. Delete clips in Audio. For backed-up clips, deletion queues removal of the server copy; offline removal or force-stop may delay it. Disabling backup cancels queued uploads when processed but does not recall an upload in progress or erase an already uploaded clip. Removing a contact does not erase messages already sent. Use Settings to clear the recent local SOS result.

Live links expire at their original two-hour deadline, including shared audio after “I'm safe” or Stop SOS. Ending SOS stops new capture and location; remote ending may be delayed while offline. Expired access is denied by the server immediately. Scheduled backend cleanup removes session/clip rows and audio objects in batches; failures or provider scheduling can delay physical deletion. Hashed expired reader identities remain to prevent link reuse. Infrastructure logs, D1 historical backups/Time Travel and other provider retention are controlled by the server operator. A final published policy must specify the operator's actual retention/contact details. Downloaded recordings, SMS and screenshots held by recipients cannot be recalled. Clearing/uninstalling the app removes local data and keys, but cannot guarantee immediate remote deletion without the retained credentials.

Your controls
Keep optional features off, decline permissions, disarm, cancel the SOS countdown or end an SOS. Change sensitive settings while disarmed, then re-arm. Remove saved contacts, delete audio or clear the recent local SOS result from the app. You can revoke permissions or clear app storage in Android settings. After a reboot, force-stop or permission revocation, reopen the app and check that it is armed before relying on gestures. Safety Mode never automatically resumes microphone/location capture after process death. WorkManager may resume previously authorized upload/deletion/closure work when Android permits it.

Publication details
This bundled text describes the current development build. Before Play release, the publisher must supply its identity, privacy contact, a public policy URL and actual server/provider retention details. There is no published privacy contact or public backend configured in the default build. If using a separately operated server, ask that operator about access, hosting region, retention and deletion. Changes to the released app's data practices must be reflected in this policy and its Play Data Safety declaration.
