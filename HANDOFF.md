# Handoff: OpenCode Android mod

Update terakhir: 2026-12-31. Branch `main-mod` = `origin/main-mod` = `40301b7e3`, working tree bersih.

## Tujuan

Mod pribadi OpenCode Android di fork `Nirune/opencode-android`. Fitur ditambah sesuai pemakaian
sendiri plus issue upstream yang relevan. Upstream cuma dibaca, nggak pernah disentuh.

## Keputusan final

- Remote: `origin` = fork (default branch `main-mod`), `upstream` = anomalyco/opencode-android
  (push dimatikan). Jangan push, PR, comment atau bikin issue di upstream.
- Alur: branch fitur dari `main-mod`, build, install ke HP, user test, commit kalau user bilang,
  tanya dulu sebelum push. Kalau diizinin: ff-only merge ke `main-mod` lalu push ke `origin`.
- Izin push cuma berlaku sekali. Nggak ada force push, nggak rewrite history yang udah di-push.
- Stage file spesifik aja, jangan `git add -A` / `git add .`.
- Install cuma `adb install -r`. Jangan uninstall, jangan `pm clear`.
- Laporan akhir selalu "Status: terpasang, menunggu test manual." sampai user konfirmasi.
- Commit: Conventional Commits bahasa Inggris, akhiri dengan baris Co-Authored-By sesuai reminder sesi.
- Bahasa ke user: Indonesia santai, "gua"/"lu", tanpa em dash atau en dash.
- Font: user prefer import `.ttf`/`.otf` dari app, bukan bundling font baru (biar nggak build ulang).
- Skip: upstream #357 (/goal). #350 (/btw) masih open di upstream, belum ditambah.
- Kitty nggak bisa jalan di dalam mod. Gambar di terminal lewat Sixel (addon-image).

## Fitur yang udah di-push (lama ke baru)

| Commit | Isi |
| --- | --- |
| `476462311` | Terminal stage 3: Attach All/Selection ke composer, layout landscape, scrollbar tipis |
| `b99ef4385` | Pinch zoom terminal cuma dari dua jari yang gerak |
| `e57c0ce73` | Merge 7 commit upstream dev |
| `2cd55f065` | Save to Downloads di file viewer |
| `1278eac67` | Lampiran ikut terkirim bareng slash command |
| `23f76647a` | Toggle Keep Keyboard While Scrolling (#438) |
| `de76f3b2e` | Buka terminal dari header New Session |
| `5303edffd` | Scroll program full-screen (Claude Code dll) lewat wheel event |
| `d3d0cfb93` | Colorful Replies + Pure Black (#458) |
| `76242783c` | Import font buat UI, code dan terminal (#368) |
| `b60b6ce06` | Gambar inline di terminal (xterm addon-image 0.9.0, Sixel + iTerm) |
| `a0bd441b1` | Merge `android/` dari `opencode-mobile` sampai `d69d73fec` |
| `40301b7e3` | Merge `android/` dari `opencode-mobile` sampai `697522f2b` (Pin Folder dipindah ke mode `Group by: Project` dari `#503`) |

## File penting

- Terminal: `feature/session/src/main/assets/terminal/terminal.html` (+ `addon-image.js`,
  xterm 6.0.0, addon-fit), `TerminalView.kt`, `TerminalFeature.kt`, `TerminalWebView.kt`.
- Kirim pesan/command: `SessionFeatureSend.kt`, `SessionFeatureBrowser.kt`, `LiveCatalog.kt`.
- Tema: `core/.../ui/ReplyColors.kt`, `OpenCodeColors`, `DynamicSystemTheme`, `MarkdownPresentation`.
- Font: `core/.../fonts/CustomFonts.kt`, `FontLibraryClient.kt`,
  `feature/settings/.../FontSettingsView.kt`, `OpenCodeTypography`.
- Download: `feature/media/.../DownloadsClient.kt`, `FullscreenViewer.kt`.
- Aturan repo: `AGENTS.md` (string resource berprefix modul, parity doc `docs/parity/*.md`
  bagian "Android only", justifikasi tiap library baru, komentar minimal).

## Command

```bash
export JAVA_HOME=$HOME/Toolchains/jdk-17.0.9+9 ANDROID_HOME=$HOME/Toolchains/android-sdk
export PATH=$ANDROID_HOME/platform-tools:$PATH

# build APK mod (20 detik sampai 9 menit)
CI=true ./gradlew :app:assembleMod

# full check (29 sampai 38 menit, jalanin di background)
CI=true ./gradlew assembleDebug testDebugUnitTest lintDebug :app:assembleMod --continue
# test flaky: devtools TraceUploadsTests timeout, ulang pakai
./gradlew :devtools:testDebugUnitTest --rerun

# install ke HP (wireless adb sering putus: adb mdns services, lalu ulang)
D=adb-ef9afb52-nccZ2a._adb-tls-connect._tcp
adb -s $D install -r app/build/outputs/apk/mod/app-mod.apk
adb -s $D shell cmd package compile -m speed -f ai.opencode.mobilecode.mod.debug
adb -s $D shell dumpsys package ai.opencode.mobilecode.mod.debug | rg 'versionName|lastUpdateTime'
adb -s $D shell am start -n ai.opencode.mobilecode.mod.debug/ai.opencode.app.MainActivity

# push setelah diizinin
git switch -q main-mod && git merge -q --ff-only <branch> && git push origin main-mod
```

Tes gesture terminal bisa pakai headless Chrome via CDP (script node di scratchpad `touch/`,
kemungkinan udah kehapus, bikin ulang kalau perlu).

## Status

- Backlog kosong. Semua item udah di-push.
- Belum dikonfirmasi eksplisit di HP: Pure Black, font code/terminal, tolak file non-font,
  Reset Fonts. Font import dan Colorful Replies udah dikonfirmasi.
- APK di HP (2026-12-31 16:47:56) udah berisi `40301b7e3` (`app-mod.apk`). Logo fastfetch harus pakai
  `fastfetch --logo-type sixel --logo-width 20 --logo-height 10` (mode iterm ditolak karena nggak ada `size=`).
- File command `fotoprompt` di laptop masih ngelarang gambar lampiran; yang di server HP udah diganti user.

## Langkah berikutnya (opsional, tunggu user minta)

- Update `fotoprompt.md` di laptop.
- Border zigzag di Sweep Lyrics (user bilang "seadanya aja").
- Atur weight font kalau Pliant kerasa terlalu tebal.
- Merge upstream lagi kalau ada commit baru (`git fetch upstream`, merge ke branch, test, baru gabung).
- Item baru dari user: catat dulu di backlog, jangan dikerjain sebelum diminta.

## Upstream pindah (2026-12-25)

- `anomalyco/opencode-android` udah diarsip. Upstream sekarang `anomalyco/opencode-mobile`, folder `android/`
  (remote `mobile`, push dimatikan).
- Sync berikutnya: `git fetch mobile dev`, lalu bikin snapshot
  `git commit-tree "mobile/dev:android" -p 982b51664 -m "chore: import android/ from opencode-mobile <sha>"`
  dan merge hasilnya. Ganti `982b51664` dengan snapshot terakhir setiap habis sync.
- `main-mod` (`40301b7e3`, udah di-push ke `origin/main-mod`) berisi merge sampai `697522f2b` (snapshot `982b51664`).
- Catatan drawer (`#503`): upstream menjadikan desktop-style session list satu-satunya list; fitur mod Pin Folder sekarang ada di mode `Group by: Project` (tekan tahan header project -> Pin/Unpin Folder, tetap pakai `SharedKeys.pinnedDrawerFolders`).
