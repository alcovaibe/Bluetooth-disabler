# Troubleshooting screen

Open Device Owner setup → Troubleshooting. The shared Android Compose screen
uses the selected light/dark theme, a single rounded card, dividers, expandable
question rows and a scrollable body. Both Russian and English are supported.
One question can be open at a time; tapping it again collapses it. All questions
start collapsed. The previews show the second row expanded, as in the mockup.

## Data boundary

`TroubleshootingScreen(questions, onBack)` accepts a list of
`TroubleshootingQuestion(id, question, answer)`. The caller supplies localized,
ordered plain text with unique, stable IDs; the screen does not know where the
data comes from. It keeps expansion state by ID, clears removed entries, and
displays a localized empty state if the caller supplies an empty list.

This UI-only phase deliberately uses five local mockup entries from
`troubleshootingPlaceholderQuestions()` with generic titles and explicitly
temporary answers. No actual support content, network calls, endpoint, remote
repository, secrets, or authorization have been introduced.

The subsequent configuration integration should replace only the placeholder
source. Design repository access, server-side authorization, validation and
caching separately. Any credential embedded in an APK can be extracted, so a
private repository token must not be embedded in the Android application;
application-only access requires a separately designed authorization boundary.

## Verification

- Two Compose previews show the light and dark variants.
- `ProvisioningGuideInstrumentedTest` verifies localized navigation, toggling,
  scrolling and returning from the new screen across themes and languages.
- `TroubleshootingInstrumentedTest` checks injected content, mutually exclusive
  expansion, stable IDs across reordering/removal, empty state and system Back.
- Build and run the existing Android CI / `connectedDebugAndroidTest` on a
  configured Android SDK, then compare the on-device layout with the mockup.
