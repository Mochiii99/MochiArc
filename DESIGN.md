# MochiArc — DESIGN.md

## Brief

- App and audience: MochiArc, Android archive utility (7z / ZIP / RAR / tar.gz) for power users who need encryption, multi-volume sets, background extraction, and share-sheet integration.
- Mood (3 words): Precise, utilitarian, grounded.
- Modes: light / dark / both
- Dynamic color: no (utility identity fixed to the brand palette; opt-in flag supported in Theme.kt)
- Must keep: MochiArc brand mark (`#17181C` tile, `#FF6B35` orange lid, `#F4F1EA` cream body, M letter), supplied 2026-12-25.

## Color

- Harmony: tetradic, low chroma — graphite + slate blue + warm orange + cool grey, matched to a tools/utility identity instead of a generic purple gradient.
- Dominant (about 60%): graphite `#23272F` (dark surface) / cool paper `#F4F5F7` (light background)
- Supporting (about 30%): cool grey `#8B95A5` / `#4B5563`, slate blue `#4A6FA5` → M3 primary `#2C4668` light, `#8FA8CC` dark
- Accent (about 10%): signal orange `#F28C28` → M3 tertiary `#9B450D` light (5.20:1 on `#E3E7ED`, 6.46:1 on `#FFFFFF`), `#FFD6B8` dark; brand lid `#FF6B35` reserved for the logo
- Semantic: success `#1B6B3A` / `#8FD6A0`, warning `#9B450D` / `#FFD6B8`, error `#BA1A1A` / `#FFB4AB`
- Contrast verified with `scripts/contrast.py`: yes (2026-12-25) — all foreground/background pairs in `Color.kt` >= 4.5:1 for normal text; e.g. `#2C4668`/`#FFFFFF` 9.62, `#9B450D`/`#FFFFFF` 6.46, `#1E2126`/`#F4F5F7` 14.80, `#23272F`/`#F4F5F7` 13.72, `#E3E7ED`/`#23272F` 12.06, `#BA1A1A`/`#FFFFFF` 6.46, `#FFB4AB`/`#690005` 7.72.

## Typography

- Heading: Inter (bundled), weights: Medium, SemiBold
- Body: Inter (bundled), weights: Regular, Medium, SemiBold
- Source: bundled `res/font/inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf`

## Shape and spacing

- Radius scale: 4 / 8 / 12 / 16 / 24 dp (`Shape.kt`)
- Spacing grid: 4 / 8 dp tokens (`Spacing.kt`)
- Screen padding: 16 dp; touch target: 48 dp

## Icons

- Family and style: custom 2dp stroke round-cap vector drawables, 24dp viewport
- Custom icons live in: `app/src/main/res/drawable/ic_*.xml`, indexed by `ui/icons/AppIcons.kt`
- Brand mark: `ui/icons/MochiLogo.kt`, `res/drawable/ic_launcher_foreground.xml`, launcher PNGs in `mipmap-*`

## Components

- Shared: `ScreenScaffold`, `SectionHeader`, `EmptyState`, `MochiArcShell`
- Navigation: bottom bar with 4 items (Arsip, Buat, Tugas, Setelan); active = tinted icon + emphasized label

## Decisions log

- 2026-12-25: chose tetradic low-chroma graphite/slate/orange utility palette and supplied brand logo; bundled Inter; custom 2dp stroke icons; no dynamic color by default.
- 2026-12-25: bottom navigation 4 tabs; no emoji or pictographs anywhere; all user-facing strings in `strings.xml`.

## Known gaps

- Runtime visuals and device contrast not yet verified (no local build; CI-only build pipeline).
- 7zz binary build via Android NDK in CI is unverified until first Actions run.
