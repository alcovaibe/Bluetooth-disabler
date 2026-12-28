# Cover Mode icon resources

The four original 512×512 RGBA PNGs in source/ were recovered unchanged from the local Git history immediately before b6adc6c (Change cover icon format). They are the source files, not Android runtime resources. Their alpha and visible pixels match the former WebP drawables.

## Regeneration

From the repository root, on Windows with PowerShell, WPF and JDK 17+:

    powershell -ExecutionPolicy Bypass -File scripts/generate-cover-icons.ps1

The generator measures and uses the original opaque panel instead of the off-center canvas. It normalizes the source artwork around its actual center and extends panel colors over the full background. The detail layer has transparent outer margins; it does not contain a pre-cut rounded square or an external white wrapper. Android applies its own adaptive mask. The source-derived artwork is kept; no third-party art is downloaded.

For each cover style (calculator, notes, calendar, gallery):
- mipmap-anydpi-v26/ic_launcher_STYLE.xml and its round counterpart refer to the dedicated foreground, opaque background and monochrome vector.
- 108dp adaptive layers and 48dp legacy/round PNGs are supplied in mdpi, hdpi, xhdpi, xxhdpi and xxxhdpi.
- The monochrome vector is a separate, simplified silhouette in the 108dp canvas.
- A separate non-round `drawable-nodpi/launch_logo_STYLE.png` is an exact copy of the cleaned xxxhdpi legacy icon. It is rendered in full by Compose without an adaptive mask. The default splash is generated from `app/src/main/ic_launcher-playstore.png` with the same p=4 superellipse and 92% occupancy as these four bitmaps. Its original 512×512 resolution is retained; the original Play Store and launcher artwork is not modified.
- The picker displays the same adaptive mipmap via ImageView, allowing the system drawable to apply its mask.

The script only regenerates raster PNGs and synchronizes the startup bitmap copies. The adaptive XML, monochrome vector XML and references are maintained as source. See [launcher splash design](../../android/launcher-splash.md) for startup behavior. The default Bluetooth Disable icon, cover access mechanisms and launcher alias state transitions are unchanged.

## Validation

Run:

    powershell -ExecutionPolicy Bypass -File scripts/verify-cover-icons.ps1

Build the standard debug variant with Gradle and validate on a physical device. In particular, check Samsung One UI home/app drawer, circular and squircle masks, themed icons, selection dialog, cold-start splash, switching all four styles and returning to default. Launcher caching and OEM-specific appearance must be verified on a device; a resource-only link or desktop preview cannot replace that test.
