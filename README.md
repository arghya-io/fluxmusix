<div align="center">
<img src="fastlane/metadata/android/en-US/images/FluxMusixFull.png" width="240" alt="FluxMusix" />

# FluxMusix
**Music in motion.**
</div>

## Features

- Ad-free streaming
- Offline downloads and caching
- Synced lyrics
- Playlists and library
- Background playback
- Equalizer and crossfade
- Material 3 theming with an obsidian, cyan and violet look

## App details

| | |
|---|---|
| Package ID | `com.fluxmusic.app` |
| Android | minSdk 26, targetSdk 36 |
| Stack | Kotlin, Jetpack Compose |
| Source | https://github.com/arghya-io/fluxmusix |

## Build and install

1. Push the repository to GitHub and open the **Actions** tab.
2. Run the build workflow.
3. Download the APK from the run's artifacts and install it.

## Release signing

Pushing a `v*` tag builds signed release APKs. Add these repository secrets first: `SIGNING_KEY` (the `.jks` file, base64-encoded), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

For local builds, put `KEYSTORE_PATH` and the three password/alias values in `local.properties`. Without them, release builds use the debug key.

## License

GPL-3.0. See [NOTICE](NOTICE).

## Support Development

Voluntary support for ongoing UI updates and maintenance: [GitHub Sponsors](https://github.com/sponsors/arghya-io)

## Disclaimer

FluxMusix is not affiliated with, funded, authorized, or endorsed by YouTube, Google LLC, or any of its subsidiaries. All trademarks belong to their respective owners.
