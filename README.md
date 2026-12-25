# MochiArc

Android archive utility built with Kotlin + Jetpack Compose. Designed as a ZArchiver-style tool with stronger creation, encryption, background work, and sharing features.

## Features

- **Read & extract**: 7z, ZIP/ZIPX, RAR/RAR5, TAR, GZIP/TGZ, XZ, BZ2, CAB (7z/RAR/XZ/BZ2/CAB require the bundled `7zz` arm64 binary; ZIP and TAR/GZ work on any ABI).
- **Create**: 7z and ZIP, compression levels 1–9, AES-256 encryption (7z with optional encrypted headers; ZIP via WinZip AES-256), multi-volume split archives (`.v01`, `.z01`).
- **Background tasks**: WorkManager foreground service (`dataSync`) with progress notification, cancellation from the notification, and resume via skip-existing.
- **Share sheet**: "Ekstrak dengan MochiArc" for VIEW intents, "Buat arsip dengan MochiArc" for SEND/SEND_MULTIPLE, plus "Ekstrak di sini" intent extras (`mochiarc_extract_here`, `mochiarc_folder_uri`).
- **Batch**: picking multiple archives extracts each into its own folder named after the title.
- **Cloud / URL**: download archives from a URL and automatically expand split volume sets (`movie.7z.v01`, `movie.zip.001`, `movie.part1.rar`, `movie.z01`).
- **Integrity & repair**: CRC/header test for ZIP and 7zz; best-effort recovery via 7zz extraction of readable members.

## Architecture

- `:engine` — pure-JVM Kotlin archive engine (zip4j 2.11.5, 7zz CLI wrapper, pure-Kotlin TAR/GZ reader), unit-tested in CI.
- `:app` — Compose UI, WorkManager workers, notification channels, SAF/DocumentFile storage, FileProvider sharing.
- `.github/workflows/build.yml` — job `build-7zz` cross-compiles 7-Zip 26.06 for aarch64 with NDK r26b clang; job `build-app` runs `:engine:test` and `:app:assembleDebug`, uploading the APK as the `MochiArc-debug` artifact.

## Install

1. Open the repository's Actions tab and run the latest successful workflow (or trigger `workflow_dispatch`).
2. Download the `MochiArc-debug` artifact and extract `app-debug.apk`.
3. Enable "Install unknown apps" for your file manager and install the APK on an arm64 Android 7.0+ device.

## Licenses

- 7-Zip / 7zz: Unlicense (public domain), https://7-zip.org/
- zip4j: BSD-4-Clause
- RAR read support via 7-Zip: non-commercial use only (per 7-Zip's RAR licensing note)
- Inter font: SIL Open Font License 1.1

## Design

See [DESIGN.md](DESIGN.md) for palette, contrast checks, typography, icons, and layout decisions (following the makintamvan skill).
