# Microphone controls (Android 1.6.1)
 
Device Owner only. The existing switch remains an explicit permanent block/unblock control. No microphone capture permission is requested. The restriction is global, not an app-specific audio grant.
 
- Strict: no call or timed exceptions. Only the app switch may deliberately relax protection; the tile can reblock or open the app.
- Calls (default, preserving existing behavior): confirmed active Telecom call exception; optional existing phone-state prompts. Check every approximately 15 minutes, restore at call end or after approximately two hours even if still active. VoIP and emergency-call behavior is not guaranteed.
- Timed: explicit confirmation in the app; choose 30 s, 1, 5, 10 or 15 min. The tile uses the last selected duration (default 1 min). Phone state changes do not end a timed exception.
- Manual: permanent explicit switch, including the unlocked Quick Settings tile.
 
Mode changes restore an outstanding exception before persisting the new mode. Recovery is journaled before clearing the restriction; manual reblock, process startup, reboot/package replacement and best-effort alarms restore it. Force-stop, Doze and OEM restrictions may delay background recovery. No exact alarm or new runtime permissions. The Quick Settings tile is unavailable when Cover Mode is active, but its label may remain visible if previously added; remove it from Quick Settings for privacy.
 
## Verification
 
Instrumentation covers strict-mode rejection, invalid duration, timed exception, unrelated phone-state event, mode-change and startup restoration. Validate physical Samsung/Honor/other devices: 30 s through 15 min timing, screen lock/Doze, process death, restart, two SIM calls, long calls, emergency calls, VoIP, recording, external mic, quick settings on API 26–37 and Cover Mode. A released APK is not produced by this change.
