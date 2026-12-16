# Privacy policy manager

The signed manifest already used by PR #176 is the authoritative version file: https://bluetoothdisable.app/privacy/manifest.json. No R2, device identifiers, cookies, or APK-embedded secrets are needed. Both translations must pass signature-bound SHA-256, size and PDF render checks before activation. Existing v4 PDFs remain the offline fallback.

Explicit acceptance is separate from viewed_edition; migration never converts a view into acceptance. The viewer can only accept the current available verified edition. The dialog uses the CRYONUM layout and colors, with a non-destructive decline path to preserve Device Owner recovery. The normal main screen retains a review link. Cover activities never host the dialog; background checks and notifications are suppressed while a cover or hidden launcher is active. Internal variants do not perform public checks. No restriction is changed by a policy decision.

WorkManager schedules unique weekly work, initially Sunday 09:00, with a six-hour flex and network constraints. Main entry also requests unique work; the existing persisted weekly throttle and hourly failure delay apply. Notifications are optional and deduplicated.

The public manifest format remains compatible with the existing website signature and pinned key. All new integer editions require explicit acknowledgement. A browser restriction is not authentication: an APK cannot keep a shared secret. Strict client-only access requires a separate authenticated enrollment/attestation architecture.

Before merge: verify production manifest, run public/internal unit and instrumentation tests, test migration from edition 4, offline, broken signature/PDF, rollback, notification denial, cover and Device Owner recovery. No production deployment is performed by this branch.
