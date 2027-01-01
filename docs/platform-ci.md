# Platform CI and required checks

`.github/workflows/ci.yml` is the only automatic platform CI entrypoint. It runs
on every PR to main, push to main, merge-group request, and manual dispatch.
Its weekly schedule runs CodeQL and dependency audits, without emulator/build
test matrices. Individual platform workflows remain manually callable.

`scripts/ci_changes.py` reads the full git diff. PRs use merge-base versus head;
pushes use before versus after; merge groups use base versus head. Renames are
classified as removal plus addition. Unclassified paths and shared CI files
select both platforms. Invalid/missing git history fails detection.

- Android: app, Gradle, Android workflows and their scripts.
- Windows: windows source/config, Windows workflows and NuGet audit script.
- Both: .gitignore, .editorconfig, dispatcher, gate/detector/tests, unknown paths.
- Neither: markdown, docs/site, site-specific workflows/scripts and license text.

Before PR #69 introduces the Windows solution, tracked .gitkeep files are an
explicit scaffold-only state. Windows jobs are skipped with a detector message.
If actual Windows source exists but the solution/SDK/projects are incomplete,
detection fails instead of silently skipping Windows.

## Configure main protection

After the workflow has reported a successful **CI Gate**, configure the main
branch protection/ruleset to require that job from GitHub Actions. Remove old
unconditional requirements for platform-specific jobs: those jobs can now be
correctly skipped on unrelated changes. Retain unrelated required reviews or
checks. Do not require a workflow that is absent because of paths filtering.

This setting is repository administration state; committing this file does not
enable it. The integration used for the CI migration could read an empty ruleset
list but could not read/write classic main protection. The owner must complete
this setting in GitHub Settings → Branches or Rules → Rulesets.

`CI Gate` uses `always()` and explicitly requires success from selected checks,
including CodeQL/dependency audits; skipped is permitted only for unselected
checks. Failure, cancellation, missing flags or an unexpected skip fails the gate.

## CodeQL security and code quality

Both Android (Java/Kotlin) and Windows (C#) use the GitHub-maintained
`security-and-quality` suite, adding extended security and code quality queries
without disabling default queries or excluding source paths. Keep manual builds
so Kotlin and C# extraction sees the compiled application sources. The Android
Kotlin compatibility override is local to the analysis job, not the release
build. Each analysis has a 45-minute timeout to accommodate the larger suite.

Keep the SARIF categories `/language:java-kotlin` and `/language:csharp` stable:
renaming them can leave outdated alert configurations on the default branch.
Platform CI runs the analysis for selected platforms on PRs and pushes, and
scans all available platforms on the existing weekly schedule. A successful
CI Gate confirms the selected analysis jobs ran successfully; it does not
mean there are no security or quality findings. Review findings separately in
GitHub Security and quality, including medium-severity findings.

If an alert is still open after an active configuration reports it fixed,
inspect the alert's affected-branch configurations and analysis activity.
Only remove a definitively obsolete configuration in repository settings
after verifying a successful current analysis of the default branch; do not
dismiss the alert or remove an actively reporting configuration. See
[GitHub's troubleshooting guidance](https://docs.github.com/en/code-security/reference/code-scanning/troubleshoot-analysis-errors/results-different-than-expected).

## Windows dependencies

Windows Debug/Release builds preserve the commands validated in PR #69.
Windows CodeQL uses C# manual build on windows-2025, with signing and installer
creation disabled. This does not install an MSIX or change Bluetooth hardware.

The Windows audit restores the full solution with NuGetAuditMode=all, treating
NU1900–NU1905 as errors. `windows/NuGet.Config` explicitly declares an audit data
source so missing vulnerability metadata cannot silently pass. A second JSON
report includes direct and transitive vulnerabilities at every severity; the
Python checker validates the report and inventories nuspec license metadata.
License-file evidence is copied into the retained artifact. Missing metadata
fails CI; custom/file licenses and legacy URLs are release-review items, not an
automatic declaration of license compatibility. Artifacts are kept for 7 days.
Dependabot monitors /windows NuGet packages monthly.

## Android build and signing boundary

Android supports the public `debug` and signed `release` variants. PR CI compiles
and tests debug, builds a release using an ephemeral CI key, verifies both APKs'
application ID, launcher aliases, permissions and absence of retired access code,
and validates the release APK with the public-update publisher. The main
compatibility workflow runs the debug instrumentation matrix without production
signing secrets. Production releases still use the configured release signing
key and the shared SDK-backed verifier in `scripts/apk_certificates.py`.
The public application ID, release name/code, and Device Owner requirement for
Cover Mode are unchanged.

The device compatibility screen uses the major platform API reported by
`Build.VERSION.SDK_INT`. Android 17 reports API 37, including an API 37.2
emulator image. The verified range is API 26–37. A regression test in
`scripts/ci_tests.py` compares the app's `LAST_VERIFIED_API` and Gradle's
`minSdk` against the instrumented-test matrices in both Android workflows,
including quoted minor-version entries. When extending the matrix, review the
bound and update the compatibility tests after validating the new API.
Keep warnings for later unverified releases and for missing hardware; the
Android 14 camera-specific warning is also unchanged. Emulator results do not
guarantee that every OEM firmware permits Device Owner provisioning.

## Acceptance checks

Run `python3 -m unittest discover -s scripts -p 'ci_tests.py'` and actionlint.
Confirm actual Actions routing for a Windows-only PR, an Android-only PR and a
docs-only PR. Shared .gitignore changes intentionally run both platforms.
Check that a failed/cancelled selected job fails CI Gate. Windows runtime,
MSIX signing/install/update and real device mutation remain separate validation.

PR #69 adds an earlier version of windows.yml. When incorporating this main
commit into that branch, retain the reusable windows.yml from main so there is
one dispatcher and no duplicate Windows runs.

## About-screen screenshots

The screenshot workflow builds both APKs before booting the Android 15 emulator
and uses the prebuilt APKs for its two real screenshot tests. The emulator has
3 GB RAM, consistent with the API 35 compatibility job. On ADB transport failure
during PNG retrieval only, the script can wait for the device and boot completion
and retry the transfer up to three attempts. Failed instrumentation, permanent
disconnects, run-as permission errors and invalid PNGs still fail the workflow.
The shell path is tested with a mock ADB in `scripts/ci_tests.py`; the real CI
requires all eleven genuine device screenshots.

## CI artifact retention

All new Actions artifacts are retained for at most 7 days. The same-run verified
Gradle distribution keeps its existing 1-day retention. Existing artifacts retain
their original expiry dates; published release assets and workflow run history
are not affected by these per-artifact settings.
