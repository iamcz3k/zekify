# Zekify multi-platform expansion

## Baseline

This work starts from the published Zekify TV v3.9.1 / Android build code 400 source on `release/v3.9.1`. Platform expansion is isolated on `platform-expansion`; it must not change the existing mobile release branch or replace the current mobile APK.

The current project is a React 19 + Vite web application packaged for Android with Capacitor 7 and extended by native Android Java/Kotlin code and patch scripts. The existing match, score, source-discovery and web playback layers are the starting point. Platform-specific interaction and packaging still need implementation and testing.

## Product targets

| Product | Target devices | Distribution |
|---|---|---|
| Zekify Mobile | Existing Android phones | Existing signed APK and updater |
| Zekify TV | Google TV, Android TV, Android TV boxes, Chromecast with Google TV | Separate TV APK |
| Zekify Fire TV | Amazon Fire TV Stick and Fire OS devices | Separate Fire TV APK |
| Zekify Desktop | Windows 10/11 and supported Linux distributions | Windows installer; Linux AppImage and DEB |

A Chromecast device without Google TV cannot install an APK. It will need a future Cast receiver/casting route rather than being listed as directly installable.

## Architecture

### Shared product layer

Keep the existing React/Vite app as the shared source for match data, sport categories, match details, source selection, and compatible web playback. Extract platform-neutral logic where practical. Do not duplicate backend or stream-provider logic in each client.

### Android TV and Fire TV

Build a dedicated TV experience, not a phone layout stretched onto a television. It must support D-pad and remote-only operation, visible focus states, predictable Back behavior, large readable text, landscape layouts, overscan-safe spacing, and playback controls usable from a couch.

Use separate Android product flavors/application IDs and release artifacts:
- Google/Android TV: `com.v3x.zekify.tv`
- Fire TV: `com.v3x.zekify.firetv`

These identifiers are proposed and must be checked against any existing published package before first release. The TV app should not require Google Play Services for core browsing or playback. Google Cast support, if added, must remain optional and unavailable on Fire TV. Fire TV builds must be tested without Play Services and with Amazon remote input.

The TV build must not reuse the mobile updater's version gate or force users to install the mobile APK. It needs its own package identity, build code, update feed and signing key. Preserve the current mobile package, signing key and update path unchanged.

### Windows and Linux

Use Tauri 2 with the existing Vite frontend as the desktop shell candidate. This avoids shipping a full bundled Chromium runtime as Electron normally would. Build Windows installers and Linux AppImage/DEB in GitHub Actions. Confirm HLS playback and media-key/keyboard behavior on actual target systems before release. Native desktop packaging and playback are not considered complete merely because the frontend compiles.

## Release separation

Keep independent release channels and artifacts:
- Mobile: existing v3.9.1 channel, untouched by this work.
- Android/Google TV: TV-specific releases and APK.
- Amazon Fire TV: Fire TV-specific releases and APK.
- Desktop: Windows and Linux release assets.

Each client checks only its own release channel. Never overwrite the v3.9.1 mobile APK with another platform's artifact. Use platform-specific version codes and package identifiers. Do not publish a platform build until its signing, package identity, installation, remote/keyboard navigation and playback checks pass.

## Implementation phases

1. **Foundation:** this branch, architecture and platform separation. Audit Capacitor plugin use and the existing native patch pipeline before adding dependencies.
2. **TV interaction:** add a TV-specific mode and D-pad focus/navigation layer; validate every major screen and source-picker/player interaction with a remote.
3. **TV packaging:** add Google/Android TV and Fire TV product flavors, manifests, launcher assets and independent CI artifacts. Verify installability on emulators and physical devices.
4. **Desktop shell:** integrate Tauri 2, add keyboard/mouse behavior, and build Windows/Linux installers in CI.
5. **Release hardening:** verify signatures, package IDs, checksums, playback, upgrades and clean installs. Publish platform-specific releases only after verification.

## Non-negotiable safeguards

- Do not edit the existing mobile release branch or change its signing identity.
- Do not claim compatibility based only on a successful CI build.
- Do not claim Chromecast support for older cast-only dongles without a separate casting implementation.
- Do not bundle or redistribute streams; clients continue to use the existing backend and source flow.
- Keep platform-specific updates independent.
- Test on real hardware where remote, DRM, codecs, audio and playback behavior can differ from emulators.
