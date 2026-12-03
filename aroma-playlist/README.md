# Aroma Playlist (Android)
Independent Android app to identify tracks continuously from the microphone and build an ordered playlist.

## Status and build
This is an **experimental alpha**. GitHub Actions builds the **non-debuggable release variant** as an aligned unsigned APK. Official Android `apksigner` then signs it offline using an owner-controlled, persistent private keystore. **Do not distribute unsigned files as installable builds.** The release signature is verified with APK Signature Scheme v2 and v3. Song recognition and Android foreground-service behavior must still be tested on a real device. The Shazam protocol is unofficial and may change without notice.

- Requires Android 7.0+ (API 24), microphone and Internet.
- Starts only by tapping **התחל האזנה**; foreground service shows a permanent notification and continues when the screen turns off.
- Captures 10-second microphone segments, processes a local Shazam-compatible fingerprint in Python (Chaquopy + NumPy), submits *fingerprints* to Shazam's unofficial recognition endpoint.
- Stores recognized title, artist, timestamp and link locally. Suppresses immediate consecutive duplicates for four minutes.
- Shares the session playlist as ordinary text, through Android's share sheet; this does **not** automatically create a YouTube playlist.
- Uses only a transient locally cached PCM segment during processing, then deletes it. Not intended for covert recording.

## Credits and caveats
The files in `app/src/main/python/legacy_shazamio` derive from [ShazamIO v0.6.0](https://github.com/shazamio/ShazamIO/tree/0.6.0), released under MIT (license included). The current ShazamIO package uses a Rust extension which is not available as a standard Android wheel; the historical Python fingerprint algorithm is used here instead. ShazamIO and this app are not endorsed by Apple or Shazam.

### Build locally
With Android SDK, JDK 17, Gradle 8.9, and Python 3.11:
```sh
gradle -p aroma-playlist :app:assembleRelease
```
CI workflow: `.github/workflows/aroma-playlist.yml` in the parent repository. CI archives an **unsigned** `aroma-playlist-release-unsigned` artifact for offline signing, and publishes the Android `apksigner` CLI. Keep the release PKCS#12 keystore and its password secure and separate from the public repository. Sign all future releases with the same key for in-place updates. Never commit the private key or password to GitHub. If migrating from a debug-signed install, export the playlist and uninstall the debug build first because the signing certificates differ.

## Long-remix duplicate protection (v0.1.4)
Repeated Shazam hits are now compared throughout a single listening session,
not just a fixed 4.5-minute time window. Even a 35-minute remix with repeated
recognition adds only one entry while no two distinct songs have been saved.
A/B/A alternation after one false positive also stays deduplicated.
A genuine repeat becomes eligible after two different recognized tracks and
the original short guard time, or when the user starts a new session.
Intentional back-to-back repeats can therefore be omitted.
Updating preserves the playlist from earlier releases.

## Multiple named playlists (v0.1.5)
- Existing tracks remain in the original playlist and are preserved on an in-place update signed with the original certificate.
- Stop listening to create, select, rename or delete a named playlist. Each playlist has its own tracks; sharing exports only the selected playlist.
- New recognitions deduplicate against the entire selected playlist, across sessions, using the existing recording/title normalization. A track can appear in another playlist. Existing duplicate entries are not retroactively removed.
- Late recognition results from a stopped or superseded session cannot write to another playlist.
- Deletion and clearing require confirmation. Deleting the last list creates an empty replacement.

## MusiMine / playlist cleanup (v0.1.6)
- Display name changed to MusiMine; application ID and signing requirements unchanged.
- Manual cleanup scans only the selected playlist and previews all duplicate entries before confirmation. Preserves first occurrence, ordering, and other playlists. Undo is available until the cleaned list changes.
- Pure local PlaylistDeduplicator API is separate from recording and persistent storage. No external service, API key, or Internet required for cleanup.

## MusiMine (v0.1.7)
- Approved brand name is MusiMine. No change to application ID, signing identity or stored playlists.

## MusiMine 0.1.8: separately compiled playlist-cleaner library
The pure Java module `playlist-cleaner` has no Android, JSON, network or external library dependencies. The app consumes the module as a Gradle project dependency. Standalone compile with JDK 17: `bash aroma-playlist/playlist-cleaner/build.sh`, which writes `playlist-cleaner/build/standalone/playlist-cleaner.jar`. Its public API is `PlaylistDeduplicator.cleanList(List<T>, Identity<T>) -> List<T>`; `clean` additionally returns removed items for preview. Identity is supplied via title/artist/key adapter. Original input and ordering are preserved. The matching helper SongIdentity is shared with live recognition; changes confined to the cleanup class do not modify live detection. A new app build is needed to ship changed JAR code to Android; the JAR can be developed/tested alone without recompiling the app. CI compiles and tests the independent JAR before the APK and exports it as its own artifact.
