# Microphone controls
 
Device Owner only. The existing switch remains an explicit permanent block/unblock control. These controls require no audio capture permission. Only [optional calendar dictation](covermode/calendar/en/CALENDAR_COVER_MODE.md) can ask for `RECORD_AUDIO`. The restriction is global, not an app-specific audio grant.
 
- Strict: no call or timed exceptions. Only the app switch may deliberately relax protection; the tile can reblock or open the app.
- Calls (default, preserving existing behavior): confirmed active Telecom call exception; optional existing phone-state prompts. Check every approximately 15 minutes, restore at call end or after approximately two hours even if still active. VoIP and emergency-call behavior is not guaranteed.
- Timed: explicit confirmation in the app; choose 30 s, 1, 5, 10 or 15 min. The tile uses the last selected duration (default 1 min). Phone state changes do not end a timed exception.
- Manual: permanent explicit switch, including the unlocked Quick Settings tile.
 
Mode changes restore an outstanding exception before persisting the new mode. Recovery is journaled before clearing the restriction; manual reblock, process startup, reboot/package replacement and best-effort alarms restore it. Force-stop, Doze and OEM restrictions may delay background recovery. Recovery uses no exact alarm. The Quick Settings tile is unavailable when Cover Mode is active, but its label may remain visible if previously added; remove it from Quick Settings for privacy.
 
## Settings and tile state in 1.6.4.5

The mode sheet enables confirmation only after a change. Reapplying the same mode would end an active timed or call exception. When one is active, the sheet warns before applying another mode.

With Device Owner active and the standard launcher visible, open the microphone options and select the tile action. The app uses the shared bottom sheet. API 26–32 shows manual instructions. API 33+ keeps the Android confirmation after Continue. Declining leaves the option available.

`TileStateStore` tracks the microphone tile separately from the main tile. The service records addition, removal and the first listening event after an upgrade. The system results `TILE_ADDED` and `TILE_ALREADY_ADDED` also confirm presence. A preference listener refreshes open options and the activity rereads state on resume. On an upgrade from a version without this flag, Android may need to start listening or report the existing tile once.

## Verification
 
Instrumentation covers strict-mode rejection, invalid duration, timed exception, unrelated phone-state event, mode-change and startup restoration. Validate physical Samsung/Honor/other devices: 30 s through 15 min timing, screen lock/Doze, process death, restart, two SIM calls, long calls, emergency calls, VoIP, recording, external mic, quick settings on API 26–37 and Cover Mode. Also add and remove both tiles independently, decline an addition, rotate the screen and switch back from a cover. Check that selecting the current mode keeps a temporary exception running.
