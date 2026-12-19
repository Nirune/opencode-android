# OpenCode Mod

Catatan lengkap soal mod pribadi OpenCode Android: apa bedanya dari upstream, cara build dan
pasang, fitur yang udah masuk, dan aturan kerjanya. Update terakhir: 2026-12-08.

## Ringkasnya

- Fork: `Nirune/opencode-android`, branch utama `main-mod` (default branch fork).
- Upstream: `anomalyco/opencode-android` branch `dev`. Cuma dibaca dan di-merge ke mod, nggak
  pernah di-push, di-PR, dikomentari, atau dibikinin issue.
- Lisensi: upstream pakai MIT sejak 2026-12-03 (`895c6ddd7`, #426). Rilis dari fork boleh selama
  copyright dan `LICENSE` ikut. MIT nggak mencakup nama atau logo OpenCode.
- Basis upstream terakhir yang di-merge: `fe2764a2e` (2026-12-04, #465). Per 2026-12-08 upstream
  `dev` udah maju 3 commit (#471, #473, #477) yang belum masuk mod.

## Identitas aplikasi

| Hal | Upstream | Mod |
| --- | --- | --- |
| `applicationId` dasar | `ai.opencode.mobilecode` | `ai.opencode.mobilecode.mod` |
| Package yang dipasang di HP | - | `ai.opencode.mobilecode.mod.debug` |
| Build type harian | `debug` | `mod` |
| Ikon dan nama | ikon release | ikon dan nama debug (`src/debug/res`) |

Karena ID-nya beda, mod bisa terpasang berdampingan sama OpenCode resmi dari Play Store.

### Build type `mod`

Didefinisikan di `app/build.gradle.kts` (`0a16cdbf3`):

```kotlin
create("mod") {
    initWith(getByName("release"))
    matchingFallbacks += "release"
    applicationIdSuffix = ".debug"
    signingConfig = signingConfigs.getByName("debug")
    isProfileable = true
}
```

- Isinya release (R8 minify, shrink resources, nggak debuggable), tapi pakai ID dan kunci debug.
  Jadi APK `mod` bisa `install -r` di atas APK `debug` tanpa kehilangan data, dan sebaliknya.
- Alasannya: build `debug` kerasa patah-patah di semua layar (habis launch, ganti sesi, scroll).
  Compose di mode debug memang jauh lebih lambat; R8 yang bikin cepat. Dikonfirmasi ulang
  2026-12-08: lag di semua layar hilang setelah pindah dari `debug` ke `mod`.
- Konsekuensi: build `mod` lama (R8 bisa 5 sampai 40 menit tergantung cache), jadi `debug` cuma
  buat iterasi cepat. Yang dipakai harian selalu `mod`.

## Workflow

1. Branch fitur dari `main-mod`.
2. Edit, build `mod`, pasang ke HP pakai `adb install -r`.
3. User test manual di HP. Laporan dari agent selalu ditutup "Status: terpasang, menunggu test
   manual." sampai user konfirmasi.
4. Commit kalau user udah oke. Conventional Commits, bahasa Inggris, stage file spesifik
   (`git add <path>`), jangan `git add -A` / `git add .`.
5. Push cuma kalau user izinin di percakapan saat itu (izin berlaku sekali):
   `git switch main-mod && git merge --ff-only <branch> && git push origin main-mod`.
6. Nggak ada force push, nggak rewrite history yang udah di-push.

Larangan di HP: jangan uninstall, jangan `pm clear`, jangan apa pun yang menghapus data.

### Merge upstream

```bash
git fetch upstream
git switch -c merge-upstream main-mod
git merge upstream/dev
# beresin konflik, build, test, pasang, tunggu konfirmasi
git switch main-mod && git merge --ff-only merge-upstream
```

Merge sebelumnya: `a61725a76` (29 commit), `e57c0ce73` (7 commit). Konflik yang biasa muncul ada
di `docs/parity/*.md` dan file transcript yang disentuh fitur Thinking.

## Toolchain dan command

```bash
export JAVA_HOME=$HOME/Toolchains/jdk-17.0.9+9 ANDROID_HOME=$HOME/Toolchains/android-sdk
export PATH=$ANDROID_HOME/platform-tools:$PATH

# APK harian
CI=true ./gradlew :app:assembleMod
# hasil: app/build/outputs/apk/mod/app-mod.apk

# cek penuh (29 sampai 38 menit, jalanin di background)
CI=true ./gradlew assembleDebug testDebugUnitTest lintDebug :app:assembleMod --continue
# test flaky: devtools TraceUploadsTests kadang timeout
./gradlew :devtools:testDebugUnitTest --rerun

# pasang ke HP
D=adb-ef9afb52-nccZ2a._adb-tls-connect._tcp
adb -s $D install -r app/build/outputs/apk/mod/app-mod.apk
adb -s $D shell cmd package compile -m speed -f ai.opencode.mobilecode.mod.debug
adb -s $D shell dumpsys package ai.opencode.mobilecode.mod.debug | rg 'versionName|lastUpdateTime'
adb -s $D shell monkey -p ai.opencode.mobilecode.mod.debug -c android.intent.category.LAUNCHER 1
```

- Wireless adb sering putus. Cari alamat baru pakai `adb mdns services` atau
  `avahi-browse -rtp _adb-tls-connect._tcp`, lalu `adb connect`.
- `cmd package compile -m speed` habis install bikin start pertama nggak nunggu JIT.
- Hasil test dan lint dibaca dari log Gradle atau exit code Gradle sendiri, bukan exit status
  wrapper.
- `gradle.properties` membatasi memori Gradle; jangan dinaikin, jangan `./gradlew clean` seluruh
  project.

## Fitur mod

Urut dari yang paling awal. Hash = commit di `main-mod`.

### Thinking (reasoning model)

| Commit | Isi |
| --- | --- |
| `f1c923b9b` | Reasoning model tampil sebagai baris Thinking yang bisa dilipat, nggak digabung ke grup tool |
| `aa31a11d2` | Label Thinking berkilau (shimmer) selama reasoning masih streaming |
| `c97ef20ee` | Animasi Thinking live dibikin lebih kuat |
| `9032553b0` | Pilihan gaya animasi Thinking di Appearance |
| `f1e8d610c` | Animasi Brain dan Star |
| `4eafb694d` | Animasi Spark |
| `b74a9cc6a` | Test disesuaikan ke default Show Thinking versi mod |
| `520dec3d7` | Header thought yang lagi dibuka nempel di atas (pinned) selama dibaca |
| `b05feeb51` | Box thought gaya upstream: label "Thought" + judul, isi Markdown di box bergaris (`ThoughtBox`) |

### Transcript dan tampilan

| Commit | Isi |
| --- | --- |
| `f38c4e8aa` | Tema Ayu (diganti Ayu bawaan upstream sejak merge 2026-12-19, #488) |
| `dbb46e8aa` | Pesan error dari provider ditampilkan di bawah run error |
| `d3d0cfb93` | Colorful Replies (warna balasan ngikut tema) + opsi Pure Black (#458 upstream) |
| `b6e50a3cc` | Ikon splash debug disamain ke ikon launcher biru |

### Session, composer, drawer

| Commit | Isi |
| --- | --- |
| `434df764b` | Baris Context bisa dibuka jadi detail context |
| `6ae603729` | Recents dikelompokkan per folder |
| `a91c901b9` | Folder bisa di-pin ke section sendiri |
| `d7e2d2ded` | Command dan skill yang dipilih di composer diwarnai |
| `1278eac67` | Lampiran ikut terkirim bareng slash command |
| `23f76647a` | Toggle Keep Keyboard While Scrolling (#438 upstream) |

### Terminal (experimental)

Terminal di komputer server, digambar pakai xterm.js 6.0.0 + addon-fit 0.11.0 + addon-image
0.9.0 (vendored di `feature/session/src/main/assets/terminal/`). Glyph prompt dari Symbols Nerd
Font Mono 3.5.1.

| Commit | Isi |
| --- | --- |
| `1b1c30c1d` | Terminal experimental |
| `ba72bdff5` | Shift+Return bikin baris baru |
| `e3ba496bd` | Tab, reconnect, seleksi, tema |
| `476462311` | Attach All/Selection ke composer, layout landscape, scrollbar tipis |
| `b99ef4385` | Pinch zoom cuma kalau dua jari sama-sama gerak |
| `de76f3b2e` | Buka terminal dari header New Session |
| `5303edffd` | Scroll program full-screen (Claude Code, dll) lewat wheel event |
| `b60b6ce06` | Gambar inline (Sixel dan iTerm) |

Catatan terminal:

- Kitty graphics nggak jalan. Gambar lewat Sixel.
- Logo fastfetch: `fastfetch --logo-type sixel --logo-width 20 --logo-height 10`. Mode iterm
  ditolak karena fastfetch nggak ngirim `size=`.
- Config fastfetch dan greeting fish user sengaja nggak diubah.
- File penting: `terminal.html`, `TerminalView.kt`, `TerminalFeature.kt`, `TerminalWebView.kt`.

### Media dan font

| Commit | Isi |
| --- | --- |
| `2cd55f065` | Save to Downloads dari file viewer |
| `76242783c` | Import font `.ttf`/`.otf` buat UI, code, dan terminal (#368 upstream) |

Font sengaja diimport dari app, bukan dibundel, biar ganti font nggak perlu build ulang. File:
`core/.../fonts/CustomFonts.kt`, `FontLibraryClient.kt`, `feature/settings/.../FontSettingsView.kt`.

### Build

| Commit | Isi |
| --- | --- |
| `f1c923b9b` | `applicationId` jadi `ai.opencode.mobilecode.mod` |
| `0a16cdbf3` | Build type `mod` (lihat atas) |

## Status konfirmasi di HP

- Udah dikonfirmasi: semua terminal stage 1 sampai 3, font import, Colorful Replies, kecepatan
  build `mod`, box thought gaya upstream.
- Belum dikonfirmasi eksplisit: Pure Black, font code/terminal, penolakan file non-font, Reset
  Fonts.

## Keputusan yang udah diambil

- Skip upstream #357 (`/goal`). #350 (`/btw`) masih open di upstream, belum diambil.
- Nggak ada terminal stage 4.
- Item baru dari user dicatat dulu di backlog, baru dikerjain kalau diminta.

## Ide opsional (nunggu diminta)

- Border zigzag di Sweep Lyrics.
- Atur weight font kalau Pliant kerasa terlalu tebal.
- Merge 3 commit upstream terbaru (#471, #473, #477).

## Aturan repo yang tetap berlaku

Semua aturan `AGENTS.md` tetap jalan di mod, kecuali bagian PR ke `dev` dan rilis Play Store:

- String UI di resource dengan prefix modul, lalu `scripts/translate.py` dan
  `scripts/translations.py`.
- Tiap file yang disentuh dicatat di `docs/parity/<area>.md`; perbedaan mod ditulis sebagai
  "Android only" atau "differs on purpose".
- Library baru wajib ada justifikasi satu baris di `AGENTS.md`.
- Komentar minimal, log cuma lewat `AppLog`, haptic lewat vocabulary `Haptic`.
- Fitur yang belum jadi masuk Experimental, mati secara default.
