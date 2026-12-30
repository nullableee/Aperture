# Aperture

A client-side visual framework for Minecraft 26.4.1 with Fabric, Kotlin, Orbit and an Apple-inspired architecture.

## Build

Requires JDK 25.

```sh
./gradlew build
```

## First launch and appearance

On the first visit to the Minecraft title screen, Aperture displays a Setup Assistant with **System**, **Dark** and **Light** appearances. System is selected by default for a fresh installation and follows the desktop appearance. The choice applies to all Aperture UI, including Spotlight, module settings and Dynamic Island, and to Aperture-styled vanilla controls; native Minecraft behavior and OS settings are unchanged. To change it later, open the Dynamic Island module's settings in Spotlight and choose **Appearance (all Aperture UI)**. The value indicates the selected preference, not the current effective color.

After selecting an appearance, Continue opens a separate second step for **Frosted Glass** (matte blur) or **Liquid Glass** (refraction and Fresnel highlights), each with its own preview. Continue opens a separate third step for **Glass blur multiplier**, with a live preview and a 0–200% slider. Back preserves all choices; Done saves them together. The choice applies to Spotlight and its glass panels, inspectors and menus; change it later under **Glass material** in the Dynamic Island module settings. Liquid Glass is selected by default, including for existing configs without a glass preference.

The assistant saves all three preferences in `config/aperture/conf.cfg` inside the current game directory (`run/config/aperture/conf.cfg` for the development client):

```json
{"theme":"system","glass":"liquid","blur":1.0}
```

The theme values are `system`, `dark` and `light`; glass values are `frosted` and `liquid`. The global `blur` multiplier applies to both glass materials and Aperture’s explicit glass blur surfaces. 0 disables the blur kernel, 1 preserves the original, and 2 increases the radius; refraction remains independent. Existing configurations default to 1 without prompting setup again. Adjust it later under **Glass blur multiplier** in Dynamic Island settings. Existing explicit choices are preserved, including through migration from a legacy `conf.cfg` in the game directory; the old file is not deleted. In System mode, bounded background reads check the XDG desktop portal (with GNOME/KDE fallbacks), macOS appearance preference or Windows app color-mode registry value every four seconds. If detection is unavailable, the last known appearance is retained (dark before the first successful reading). Explicit modes always override desktop changes. A missing or invalid preferred-theme file will trigger Setup Assistant if no valid legacy preference can be migrated.

## Vanilla controls

Standard Minecraft and Realms buttons (including title-screen icon buttons), checkboxes and option sliders use a rounded, appearance-aware Apple-inspired design. Buttons, checkboxes and full-width slider backgrounds use the selected Frosted Glass or Liquid Glass material to sample the actual GUI backdrop between native draw ranges, sharing one capture and composite batch per non-overlapping native layer (up to four captures per frame). Unsupported transforms or unavailable capture fall back to the rounded native geometry. Icons and borders remain sharp. A slider’s label and inset track sit on one rounded card. The slider wells in Aperture settings and Setup Assistant follow the same material choice. While dragging, the thumb expands into an animated, refracting liquid lens using the existing GPU droplet shader, with one additional bounded backdrop capture per frame. Supported scrolling button and slider labels use Aperture's MSDF atlas and native GUI ordering, including a supplemental multiplication glyph for biome radius labels; unsupported glyphs, fonts and styles retain their original text rendering. The original click targets, keyboard actions, narration and tooltips remain native. Specialized graphical sprites and controls not using these standard vanilla paths are unchanged.

## 2D rendering

The canvas uses Minecraft's RenderPipeline and RenderPearl device API on both Vulkan and OpenGL. Hook an enabled function into Orbit using `EventRender2D` (above the vanilla GUI) or `EventBackdrop2D` (below it). The canvas is scoped to the event callback and uses logical GUI coordinates and ARGB colors.

```kotlin
@EventHandler
private fun render(event: EventRender2D) {
 val canvas=event.canvas
 canvas.glass(24f,24f,168f,56f,14f,GlassMaterial.regular)
 canvas.glass(204f,24f,48f,48f,24f,GlassMaterial.clear,2f)
 canvas.squircle(36f,36f,32f,32f,9f,0xff85b3ed.toInt())
 canvas.stroke(24f,24f,168f,56f,14f,0.65f,0x55ffffff,4f)
}
```

`glass` accepts a `GlassMaterial` with `regular` (frosted backdrop with adaptive contrast) and `clear` (sharper, translucent lens) presets. Use `.copy(...)` for custom tint, saturation, luminance, opacity, clarity, refraction and bevel width in logical pixels, normalized optical `thickness` (0–1), chromatic dispersion, Fresnel strength, ambient color spill, contrast for white foreground content, gloss, and soft shadow strength. The renderer snapshots the backdrop only when requested and shares the variable-depth Dual Kawase pyramid across panels in the same layer. The glass shader models a curved lens face, extended refracted ray travel, and a directional inner return reflection; matte and pure-blur modes use zero optical thickness. Foreground content drawn after the material remains sharp. The shape renderer batches contiguous draws, and the canvas supports nested `clip` and `translate` scopes.

Each panel can override all optical parameters independently:

```kotlin
canvas.glass(24f,24f,180f,75f,18f) {
 refraction=9f
 bevel=15f
 dispersion=0.16f
 fresnel=0.65f
}
canvas.glass(222f,24f,44f,44f,22f,preset=GlassMaterial.clear,power=2f) {
 refraction=3f
 bevel=7f
}
```

Reusable materials can also be created with `GlassMaterial.regular.copy(...)`. `GlassMaterial.regular.forSize(width,height)` optionally scales the refraction and bevel relative to the shorter side of the rectangle (64 logical pixels by default). All other properties remain unchanged. The blur itself is the classic four-level Dual Kawase with half-texel sampling, without any text-preservation or hybrid filters.

The virtual gyroscope shifts the light across the glass with camera angular velocity while the mouse is captured. With a free cursor in menus, the light tilts toward the cursor instead. Set `gyro=0f` to keep the lighting static on a panel, or choose a strength up to `1f` (default). `-Daperture.disableGyro=true` disables motion globally.

The optical model is an original implementation inspired by the documented material behaviors in Apple’s [Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/) and [AppKit design session](https://developer.apple.com/videos/play/wwdc2025/310/). It is not Apple’s private shader implementation.

Press **F8** in-game to toggle `GlassPreview`, a regular visual function that starts disabled. Rebind it in **Options → Controls → Key Binds → Aperture → Test glass**. No JVM property is needed to enable the preview. It draws a large glass panel by default; `-Daperture.previewBlur=true` selects pure blur, and `-Daperture.previewGlass=true` selects the compact regular and clear controls instead. `canvas.blur(...)` uses only the backdrop filter, without optical shading.

## Function bindings

Each registered `Function` has a native gameplay key mapping in the **Aperture** category. Pass `defaultKey=InputConstants.KEY_F8` (or any supported key) to its constructor; omit `defaultKey` to leave it unbound. Pressing the assigned key toggles the function once. Input is ignored while typing in chat, in menus, or when the window is not focused. Bindings use Minecraft's `options.txt`, and conflicts are shown in the standard controls screen.

On the client thread, `Aperture.instance.bindings.bind(fn,key)` assigns an `InputConstants.Key` and saves the change; `unbind(fn)` clears it.

## ClickGUI and motion

Press **Right Shift** in-game to open Aperture's Spotlight palette. Its resting state is a compact glass search field using the selected material, with four independent mode buttons. Type to search real registered modules by name, category, description or shortcut, and find local actions and calculations. The browser expands only as needed.

- **Ctrl+1 / Modules:** an icon catalog grouped by category; choose a module to open its inspector.
- **Ctrl+2 / Settings:** browse and search module settings.
- **Ctrl+3 / Actions:** timer, stopwatch, clock, calculator and offline unit conversion. For example, `timer 5m`, `tm 90s`, `sw`, `2*(3+4)`, `10 km to mi`, `20 C to F`. Timer notifications stay inside Minecraft and work when Spotlight is closed. Ctrl+Shift+C explicitly copies a selected calculation/conversion result.
- **Ctrl+4 / History:** recent searches from this Aperture session; select one to restore it. No OS clipboard monitoring, persistence or network service is used.

Use arrow keys to navigate, Enter to open settings or run an action, Ctrl+Enter to toggle a module. Typed mode filters `/modules`, `/settings`, `/actions`, `/history` and `/search` are available. Each inspector displays its real settings, enabled state and key binding. Click a choice setting to open its animated glass menu; select a value with the mouse or arrow keys and Enter. Escape dismisses that menu first, then the inspector, clears the query or returns to the compact palette before closing. Click a key label to capture a replacement; Escape cancels capture, and Delete or Backspace clears the binding. Minecraft's HUD stays visible outside the palette. The opening key can also be changed in Minecraft's Aperture key bindings.

The palette takes its cues from [Spotlight in macOS Tahoe](https://support.apple.com/en-gb/guide/mac-help/mchlp1008/26/mac/26), [Spotlight quick actions](https://support.apple.com/guide/shortcuts-mac/run-a-shortcut-from-spotlight-apd8d2af91df/mac), Apple’s [Human Interface Guidelines on materials](https://developer.apple.com/design/human-interface-guidelines/materials) and [motion](https://developer.apple.com/design/human-interface-guidelines/motion). Right Shift uses a reversible, velocity-preserving damped spring around the Spotlight window's center, with a 220 ms response and a small overshoot. Opening fades from 0 to 1 opacity, removes the presentation blur and scales toward 1.00 from 1.04; closing reverses these effects. Retargeting keeps the current position and velocity. The reusable smooth, snappy and bouncy spring presets take cues from Apple's [Animate with springs](https://developer.apple.com/videos/play/wwdc2023/10158/), with an independent analytical solver. A reusable independent [Genie effect](https://patents.google.com/patent/US6396520B1/en) renderer remains available to other windows. Reduced motion skips the transition.

Search indexes visible settings by their names and IDs (e.g. `refraction`); Enter opens the module inspector with that exact setting focused and revealed. Ctrl+Enter toggles its parent module. Quick Keys: type `/qk tg = Test glass`, choose the matching module and press Enter to save; then type `tg` and press Enter to toggle it. `/qk` lists saved keys; `/qk remove tg` and Enter removes the shortcut. Quick Keys are stored locally in `config/aperture/quickkeys.json` and typing alone never executes an action.

The reusable Liquid Glass and GPU droplet primitives remain available to other interfaces.

### Function settings

A function can register typed settings during construction. The available controls are boolean switches, bounded/stepped floats, choices with stable option IDs, and ARGB color swatches. Settings can be conditionally visible and reset independently. The GUI commits changes on interaction completion; `Aperture.instance.saveSettings()` saves the current settings atomically to the isolated game's `config/aperture/settings.json`. Bindings continue to use Minecraft's own controls configuration.

```kotlin
private val intensity=setting(FloatSetting("intensity","Intensity",0.5f,0f,1f,0.05f))
private val animate=setting(BooleanSetting("animate","Animate",true))
```

The settings dialog is automatically populated from each registered function. F8 toggles GlassPreview; its dialog exposes material mode, opacity, radius, refraction, bevel, size scaling, gyroscope and tint.

### MSDF typography

`Render2D.text(text,x,y,size,color,face,weight)` adds GPU-rendered text to the ordered canvas. `MsdfText.measure(text,size,face)` and `MsdfText.lineHeight(size,face)` use the same atlas metrics as the renderer. The MSDF pipeline supports top and bottom Y origins, MSDF/MTSDF PNG+JSON, Unicode glyph lookup, optional kerning, multiple lines, clipping, and texture reuse. Atlas pairs are copied from `assets/aperture/font` to `assets/aperture/msdf` during resource processing to avoid Minecraft’s native font JSON parser. The private repository includes the MSDF atlas pairs used by the local client. Raw font sources in `font/source` are excluded from Git and builds. Do not publish this repository or distribute JARs containing private font assets without the necessary rights.

```kotlin
canvas.text("Aperture",24f,24f,16f,0xffeeeeee.toInt(),MsdfFace.display)
val width=MsdfText.measure("Aperture",16f,MsdfFace.display)
```

For development-only testing, `-Daperture.previewClickGui=true` opens the window after joining a world; additionally set `-Daperture.previewClickGuiScreenshot=true` to save a screenshot. `-Daperture.previewSettings=true` opens the first configurable function dialog in that preview.

Motion helpers in `graphics/animation` are reusable in any UI: `MotionClock.tick()` supplies elapsed seconds, `MotionSpring.step(target,dt)` drives a continuous spring, and `MotionTween.step(target,dt)` interpolates through a selected `MotionEase`. A `-Daperture.reduceMotion=true` JVM option disables motion transitions without disabling controls.

## Dynamic Island

Enable **Dynamic Island** from Spotlight or with **F7**. The top-center island shows real Spotlight timers, stopwatch state and recent module notifications. Hold **F9** for expanded details; both keys can be reassigned in Minecraft's Aperture controls. With chat open, hovering a non-music activity expands it. Click the island in chat or Spotlight to pin the expanded view; click its body again or elsewhere to collapse it. A timer completion can temporarily expand the island instead of showing a duplicate toast in gameplay. F1 hides it with the rest of the HUD. Its appearance and activity filters are configurable in the module inspector.

The compact, minimal and expanded presentations use an independent design inspired by Apple's [Live Activities guidance](https://developer.apple.com/design/human-interface-guidelines/live-activities).

The **Screenshot preview** switch (on by default) briefly displays the ordinary Minecraft screenshot in the island after the configured screenshot key (F2 by default) successfully saves it. Aperture uses only a small in-memory thumbnail of that existing image for 2.5 seconds; it does not make another screenshot, scan existing screenshots, upload anything or modify the saved file. Disable the switch in Dynamic Island settings if you prefer the original behavior.

### Now Playing

Enable the island's **Now Playing** setting. Aperture reads metadata from an existing media session; it does not play, record or download audio. The compact view shows the track and artist, cover when available and a decorative playback indicator. The expanded player shows the album, time, seek bar, transport controls and synchronized local lyrics. Click the controls while the mouse is free in Spotlight or chat. Opening a settings modal hides the island.

- **Linux:** reads MPRIS over the user's D-Bus session directly, listens for player/metadata changes and periodically reconciles playback position. No external program is required for normal operation. Existing `playerctl` is an optional fallback if the session bus or Java transport is unavailable (Arch: `sudo pacman -S playerctl`). Spotify, SoundCloud and other browser players work when the player publishes an MPRIS session. Artwork is read from known browser media-artwork caches or supported artwork CDNs (SoundCloud and Spotify); unsupported artwork uses a fallback icon.
- **macOS:** supports already-running Music, Spotify, TV and QuickTime Player through their scripting interfaces. macOS may ask permission to control a supported app; allow this only if you want to use media integration. QuickTime supports play/pause and seeking a saved, current video/audio document. For Chromium-based browsers, a separate, optional [local browser media bridge](integrations/chromium/README.md) shares metadata from a tab you explicitly select. It is not installed automatically; browser transport controls are not yet supported.
- **Windows 10 version 1809+/11 (experimental):** persistent workers use the documented WinRT system media-session API through installed Windows PowerShell, with a separate artwork worker. A worker initializes its session manager once and is restarted only after failure or shutdown, not on every poll. Windows apps and browsers that publish system media sessions are supported in principle; native Windows runtime testing is still pending.

Lyrics use user-supplied UTF-8 `.lrc` files in `config/aperture/lyrics/` within the game directory. Name the file `<artist> - <title>.lrc` (replace filesystem-reserved characters with `_`), for example `Demo Artist - Demo Track.lrc`. Standard `[mm:ss.xx]` timestamps and `[offset:...]` are supported. To reuse an existing authorized LRC collection, create `config/aperture/lyrics-library.txt` containing one absolute directory path; the same filename convention applies. Files in the game directory take priority. Delete the configuration file to disable the extra library. Enable **Online lyrics (LRCLIB)** in Dynamic Island settings to automatically look up synchronized text through the [public LRCLIB API](https://lrclib.net/docs). No account or API key is required. This optional setting sends track title, artist, album and duration to LRCLIB; consult its [terms](https://lrclib.net/terms) and [privacy policy](https://lrclib.net/privacy). Enable only for lyrics you are entitled to use. No audio or credentials are transferred. Local files take priority; matched lyrics are cached in memory, and requests are paced with retry backoff. Unknown or unmatched tracks retain the empty state.

Metadata and transport commands run independently of artwork and lyrics on bounded background workers. Slow image loading cannot block player controls; obsolete artwork/lyrics are discarded if the track changes. The worker sessions stop when Now Playing is disabled, the island is disabled or the game closes. Playback never starts automatically. Unsupported transport controls are dimmed and inactive.

Development-only visual QA: `-Daperture.previewIslandMusic=true` supplies an original fictional track and cover (without playing audio or querying an OS player) and captures compact and expanded in-game PNGs after joining a world. Add `-Daperture.previewIslandExit=true` to stop the client automatically after the captures.

## Shader hot reload

With a Fabric development client, edits to `.vsh`, `.fsh` and `.glsl` in `src/client/resources/assets/aperture/shaders` are detected automatically. Save a shader while Minecraft is rendering; the active Aperture pipelines are compiled against a stable source snapshot and switched only after every previously used pipeline compiles. Invalid shader edits keep the previous working generation and emit a warning. Retired GPU pipelines are closed after a render fence.

The development watcher can be disabled with `-Daperture.shaderHotReload=false`. An explicit source directory can be selected with `-Daperture.shaderDir=/path/to/shaders`. Normal packaged clients use Minecraft's pipeline/resource cache.

## License

GNU General Public License v3. See [LICENSE](LICENSE).
