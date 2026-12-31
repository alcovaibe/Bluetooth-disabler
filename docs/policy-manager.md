# Privacy policy manager

The signed manifest already used by PR #176 is the authoritative version file: https://bluetoothdisable.app/privacy/manifest.json. No R2, device identifiers, cookies, or APK-embedded secrets are needed. Both translations must pass signature-bound SHA-256, size and PDF render checks before activation. Existing v4 PDFs remain the offline fallback.

Explicit acceptance is separate from viewed_edition; migration never converts a view into acceptance. The viewer can only accept the current available verified edition. The first-use, update and decline dialogs use the theme surface in light mode and `surfaceContainerHigh` (#262626) in dark mode. Declining preserves Device Owner recovery. The normal main screen retains a review link. Cover activities never host the dialog; background checks and notifications are suppressed while a cover or hidden launcher is active. Public checks require the official application ID. No restriction is changed by a policy decision.

WorkManager schedules unique weekly work, initially Sunday 09:00, with a six-hour flex and network constraints. Main entry also requests unique work; the existing persisted weekly throttle and hourly failure delay apply. Notifications are optional and deduplicated.

The public manifest supports signed v1 (both flags default true) and v2 (monotonic revision, versionName, notificationEnabled, requiresReaccept). New PDF editions require explicit acknowledgement when requiresReaccept is true; optional editions remain reviewable. The first launch always requires explicit acknowledgement to dismiss the prompt permanently. A browser restriction is not authentication: an APK cannot keep a shared secret. Strict client-only access requires a separate authenticated enrollment/attestation architecture.

Version 1.6.4.5 (51) adds no audio permission or active speech service. The calendar microphone button makes no network request. The [future model download and text insertion interfaces](android/calendar-dictation.md) have no production model or provider configured. Before enabling downloads or audio input, review both policy translations against the selected implementation, including download hosts, connection metadata, audio handling and local storage. The signed PDFs remain unchanged.

Before merge: verify production manifest, run public unit and instrumentation tests, test migration from edition 4, offline, broken signature/PDF, rollback, notification denial, cover and Device Owner recovery. No production deployment is performed by this branch.

Acceptance regression: PolicyEditionFlowInstrumentedTest signs fixture editions with a disposable key, verifies both real PDF render paths, refuses altered files/rollback and stale acceptance. The screenshot workflow additionally records all three policy dialogs in both themes. Fixtures are not published and never use production signing keys.
