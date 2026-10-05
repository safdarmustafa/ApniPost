# ApniPost Enhancements — Learning Notes

What we changed on the `enhancements` branch, which tools did the work, and — most
importantly — **how each problem was found and fixed**. Read it problem by problem;
each one ends with the lesson worth keeping.

---

## 1. Tech stack used

| Area | Technology | Used for |
|---|---|---|
| Language | **Kotlin** | Everything |
| UI | **Jetpack Compose** + **Material 3** | Home feed, chips, buttons, splash |
| Custom layout | Compose `Layout { measurables, constraints -> }` | Two-row category chips |
| Video playback | **Media3 ExoPlayer** | Feed videos |
| Video editing | **Media3 Transformer** + **Media3 Effect** | Burning photo + name onto video/GIF |
| Caching | Media3 `SimpleCache` + `CacheDataSource` | Download each video once, share it between player and export |
| Concurrency | **Kotlin Coroutines**, `StateFlow`, `Semaphore`, `HandlerThread` | Background export, progress, one encoder at a time |
| Sharing / saving | `FileProvider`, `MediaStore`, `android.system.Os.link` | WhatsApp share, gallery download |
| System UI | Android 12 **SplashScreen** theme attributes, `WindowInsetsControllerCompat` | Splash, status-bar icon colours |
| Backend | **Supabase** (categories, posts) | Data the app reads |

**Debugging tools** (these found every root cause): `adb logcat`, `dumpsys meminfo`,
`dumpsys gfxinfo`, heap dump (`am dumpheap` + `hprof-conv`), **Perfetto** system trace,
`ffprobe`, `screenrecord` + `ffmpeg` frame extraction.

---

## 2. How the video share pipeline works

```
Feed video URL ──► SimpleCache (shared with ExoPlayer) ──► Transformer
                                                            │  FrameDropEffect (60→30 fps)
                                                            │  Presentation    (720 px wide)
                                                            │  OverlayEffect   (photo + name bitmap)
                                                            ▼
                                     branded_export_cache/<post>.mp4  ──► FileProvider ──► WhatsApp
```

- Export starts **in the background** once the user stays on a post for 1.5 s
  (`VisibleBrandedExportCache.prefetch`), so a later tap is often instant.
- A `Semaphore(1)` allows **one encode at a time** — phones have few hardware encoders.
- Progress comes from `Transformer.getProgress()` polled every 200 ms → `StateFlow` → button shows `तैयारी 42%`.

Key files: `TemplateMediaExport.kt`, `VisibleBrandedExportCache.kt`, `FeedMediaCache.kt`, `MediaActions.kt`.

---

## 3. Problems and how we solved them

### Problem 1 — Video share was slow

**Fixes applied**
- Export at **720p** instead of 1080p → ~2.25× fewer pixels to encode.
- **`FrameDropEffect` to 30 fps** → half the frames for 60 fps sources.
- Fixed **3.5 Mbps** bitrate via `VideoEncoderSettings` (smaller file, faster WhatsApp upload).
- Share uses a **hard link** (`Os.link`) instead of copying the MP4 — zero cost.
- Real **progress %** on the button instead of a blind spinner.

**The real root cause** (found with `ffprobe` on a feed URL):

```
1080x1920, 60 fps, 38 Mbps → 94 MB for 19.6 seconds
```

A normal phone video is 5–10 MB for that length. Downloading + decoding 94 MB takes
time no matter how good the app code is.

> **Lesson:** measure the *input* before optimising the code. The biggest remaining win
> is server-side: compress uploads to ~720p, 30 fps, 1.5–2 Mbps in the admin panel.
> That is how apps like Crafto feel instant — tiny templates + render before the tap.

---

### Problem 2 — App crashed (OutOfMemoryError)

**Symptom:** crash after ~1 minute of use; `logcat -b crash` showed `OutOfMemoryError` with
a 256 MB heap full.

**How we found the cause:** a heap dump.

```bash
adb shell am dumpheap <pid> /data/local/tmp/app.hprof
adb pull /data/local/tmp/app.hprof && hprof-conv app.hprof app-conv.hprof
```

Result: **198 MB of `byte[]`** held by ~2,900 ExoPlayer `SampleDataQueue` nodes —
compressed video sitting in buffers.

**Why:** with 38 Mbps video, ExoPlayer's 15-second buffer ≈ 70 MB **per player**, and the
pager keeps up to 3 players alive. Our first "preload next video" idea made it worse:
with the whole file on disk, buffers filled instantly.

**Fixes**
- Removed the whole-file preload.
- Capped each feed player: `DefaultLoadControl.Builder().setTargetBufferBytes(16 MB)`.
- `android:largeHeap="true"` as a safety margin (heap limit 256 → 512 MB).

> **Lesson:** buffers are sized in **seconds**, memory is spent in **bytes**. High-bitrate
> media turns "15 seconds" into 70 MB. Also: Media3 1.6.1's Transformer buffers up to
> 50 s internally and does not let you change it (a `LoadControl` option arrives after 1.8).

---

### Problem 3 — Scrolling felt stuck (jank)

**How we found the cause:** a Perfetto trace while swiping, then querying the slowest
main-thread slices with `trace_processor`. Three culprits:

| Main-thread stall | Cause | Fix |
|---|---|---|
| `Compose:onForgotten` 100–145 ms | `ExoPlayer.release()` waited for the decoder to shut down when a page left the pager | Call `stop()` as soon as a watched video is fully off-screen — the codec shuts down on the player's own thread, so the later `release()` is quick |
| "animation" frames ~100 ms | `Transformer.cancel()` **blocks** until codecs are released, and it ran on the main thread when scrolling cancelled an export | Run Transformer on its own `HandlerThread` via `Transformer.Builder.setLooper(...)` |
| Page prefetch ~47 ms | Default `PlayerView` layout inflates a full controller UI even with `use_controller=false` | Custom minimal layout: `app:player_layout_id="@layout/feed_player_content"` |

Plus: background export now waits **1.5 s on a post** before starting, so fast scrolling
never starts heavy encodes.

**Result (release build):** janky frames 14% → **6%**, worst frames 150 ms → **81 ms**, 0 crashes.

> **Lessons:**
> - Never guess jank — trace it. Look for the main thread in state **S (sleeping)**: that means it is *waiting* on something.
> - Some library calls (`release()`, `cancel()`) are secretly blocking. Check before calling them on the UI thread.
> - Measure performance on a **release** build. Debug Compose is ~2× slower and lies to you.

---

### Problem 4 — Theme black on some phones, white on others

**Cause:** the theme followed **system dark mode** and **Material You dynamic colours**,
and some OEMs (Xiaomi, Samsung) also **force-dark** apps.

**Fix:** fixed light colour scheme in `Theme.kt`, `android:forceDarkAllowed=false` in
`themes.xml`, and dark status-bar icons via `enableEdgeToEdge(SystemBarStyle.light(...))`.
Verified with `adb shell cmd uimode night yes/no`.

> **Lesson:** if the design is white-only, opt out of *all three* dark sources: Compose scheme, OEM force-dark, and system-bar icon style.

---

### Problem 5 — New splash screen without a "jump"

**First attempt:** show the logo in the Android 12+ system splash and the window background.
Recording the cold start frame by frame (`screenrecord` → `ffmpeg -vf fps=8`) showed Xiaomi
drew the system-splash icon **1.46× bigger**, so the logo visibly shrank on hand-off.
Other brands scale differently again.

**Final design (same on every phone):**
1. System splash + window background = **plain brand blue** `#0F3D9E` (sampled from the logo).
2. Compose draws the logo: mark **fades + scales in**, wordmark **rises in** after it.
3. Status-bar icons turn white on blue, and the window background is reset to white when
   the splash leaves (so blue never shows behind other screens).

Assets were cut from the logo PNG with Python/Pillow at 4× and placed in `drawable-nodpi/`.

> **Lesson:** test cold starts on a real device frame by frame. OEMs customise system UI, so draw what must look exact yourself.

---

### Problem 6 — Desi look: Devanagari categories and buttons

- Category names stay **English in the database** (filtering + analytics depend on them).
- `CategoryLabels.kt` maps names → **display-only** Devanagari labels and emoji icons
  (`categoryDisplayName()`, `categoryIcon()`); unknown names fall back to English.
- Button texts moved to `strings.xml`: `शेयर करें`, `डाउनलोड करें`, `तैयारी %1$d%%`.

> **Lesson:** separate *data keys* from *display text*. Translating the key would have broken filtering.

---

### Problem 7 — Two-row category chips that fill the width

Material's `FlowRow` overflow API is deprecated in this Compose version, so we wrote a small
custom `Layout` (`CategoryChipFlow` in `HomeScreen.kt`):

1. Read each chip's natural width with `maxIntrinsicWidth` (plan first, measure once).
2. Place chips in order into **2 rows**, always reserving space for **"और"** at the end.
3. Chips that don't fit are reported back and shown first in the "और श्रेणियाँ" sheet.
4. **Justify** full rows: leftover width is shared evenly between that row's chips.

> **Lesson:** a custom `Layout` is ~60 lines and gives full control. In Compose each child can be measured **only once** per pass — so plan with intrinsics, then measure with the final size.

---

## 4. Debugging cheat-sheet

```bash
adb logcat -b crash                                  # crash stack traces
adb shell dumpsys meminfo com.apnipost.app           # Java / native / graphics memory
adb shell dumpsys gfxinfo com.apnipost.app           # janky frames, p90/p99 frame time
adb shell am dumpheap <pid> /data/local/tmp/h.hprof  # heap dump → hprof-conv → analyse
adb shell perfetto ...                               # system trace (open in ui.perfetto.dev)
ffprobe <video-url>                                  # resolution, fps, bitrate of media
adb shell screenrecord /data/local/tmp/x.mp4         # record, then ffmpeg -vf fps=8 frames
adb shell cmd uimode night yes|no                    # test dark mode quickly
```

---

## 5. Open items

- **Admin panel:** compress uploaded videos (≈720p, 30 fps, 1.5–2 Mbps, faststart). Biggest remaining speed win.
- **Data:** 107 posts tagged `Bhagwan` (category is `Bhagwan ji`) and 4 tagged `Islamic` (no category) only appear under सभी.
- **Lint:** existing Media3 opt-in errors (`@OptIn` should be `androidx.annotation.OptIn`).
- New admin categories need a line in `CategoryLabels.kt` for a Hindi label / icon.

## 6. Five lessons to remember

1. **Measure before fixing** — `ffprobe`, heap dumps and traces found every real cause.
2. **Input size beats code tricks** — a 94 MB source can't be shared instantly.
3. **Keep the UI thread free** — watch for hidden blocking calls (`release`, `cancel`).
4. **Test on real devices, release builds, cold starts** — emulators and debug builds mislead.
5. **Keep data and display separate** — labels can change; keys must not.
