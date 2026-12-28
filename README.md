# Aperture

A client-side visual framework for Minecraft 26.4.1 with Fabric, Kotlin, Orbit and an Apple-inspired architecture.

## Build

Requires JDK 25.

```sh
./gradlew build
```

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

`glass` accepts a `GlassMaterial` with `regular` (frosted backdrop with adaptive contrast) and `clear` (sharper, translucent lens) presets. Use `.copy(...)` for custom tint, saturation, luminance, opacity, clarity, refraction and bevel width in logical pixels, chromatic dispersion, Fresnel strength, ambient color spill, contrast for white foreground content, gloss, and soft shadow strength. The renderer snapshots the backdrop only when requested and shares the four-level Dual Kawase pyramid across panels in the same layer. The glass shader refracts and shades scene samples inside the rounded surface; foreground content drawn after the material remains sharp. The shape renderer batches contiguous draws, and the canvas supports nested `clip` and `translate` scopes.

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

Press **Right Shift** in-game to open Aperture's Spotlight palette. Its resting state is a compact Liquid Glass search field with four independent glass mode buttons. Type to search real registered modules by name, category, description or shortcut, and find local actions and calculations. The browser expands only as needed.

- **Ctrl+1 / Modules:** an icon catalog grouped by category; choose a module to open its inspector.
- **Ctrl+2 / Settings:** browse and search module settings.
- **Ctrl+3 / Actions:** timer, stopwatch, clock, calculator and offline unit conversion. For example, `timer 5m`, `tm 90s`, `sw`, `2*(3+4)`, `10 km to mi`, `20 C to F`. Timer notifications stay inside Minecraft and work when Spotlight is closed. Ctrl+Shift+C explicitly copies a selected calculation/conversion result.
- **Ctrl+4 / History:** recent searches from this Aperture session; select one to restore it. No OS clipboard monitoring, persistence or network service is used.

Use arrow keys to navigate, Enter to open settings or run an action, Ctrl+Enter to toggle a module. Typed mode filters `/modules`, `/settings`, `/actions`, `/history` and `/search` are available. Each inspector displays its real settings, enabled state and key binding; Escape dismisses the inspector, clears the query or returns to the compact palette before closing. Click a key label to capture a replacement; Escape cancels capture, and Delete or Backspace clears the binding. Minecraft's HUD stays visible outside the palette. The opening key can also be changed in Minecraft's Aperture key bindings.

The palette takes its cues from [Spotlight in macOS Tahoe](https://support.apple.com/en-gb/guide/mac-help/mchlp1008/26/mac/26), [Spotlight quick actions](https://support.apple.com/guide/shortcuts-mac/run-a-shortcut-from-spotlight-apd8d2af91df/mac), Apple’s [Human Interface Guidelines on materials](https://developer.apple.com/design/human-interface-guidelines/materials) and [motion](https://developer.apple.com/design/human-interface-guidelines/motion). Right Shift uses a reversible 190 ms transition around the Spotlight window's center: opening fades from 0 to 1 opacity and scales from 1.04 to 1.00, closing follows the reverse path. Interrupting the motion reverses the current timeline without a discontinuity. A reusable independent [Genie effect](https://patents.google.com/patent/US6396520B1/en) renderer remains available to other windows. Reduced motion skips the transition.

The reusable Liquid Glass and GPU droplet primitives remain available to other interfaces.

### Function settings

A function can register typed settings during construction. The available controls are boolean switches, bounded/stepped floats, choices with stable option IDs, and ARGB color swatches. Settings can be conditionally visible and reset independently. The GUI commits changes on interaction completion; `Aperture.instance.saveSettings()` saves the current settings atomically to the isolated game's `config/aperture/settings.json`. Bindings continue to use Minecraft's own controls configuration.

```kotlin
private val intensity=setting(FloatSetting("intensity","Intensity",0.5f,0f,1f,0.05f))
private val animate=setting(BooleanSetting("animate","Animate",true))
```

The settings dialog is automatically populated from each registered function. F8 toggles GlassPreview; its dialog exposes material mode, opacity, radius, refraction, bevel, size scaling, gyroscope and tint.

### MSDF typography

`Render2D.text(text,x,y,size,color,face,weight)` adds GPU-rendered text to the ordered canvas. `MsdfText.measure(text,size,face)` and `MsdfText.lineHeight(size,face)` use the same atlas metrics as the renderer. The MSDF pipeline supports top and bottom Y origins, MSDF/MTSDF PNG+JSON, Unicode glyph lookup, optional kerning, multiple lines, clipping, and texture reuse. Atlas pairs are copied from `assets/aperture/font` to `assets/aperture/msdf` during resource processing to avoid Minecraft’s native font JSON parser. The public repository intentionally does not include font atlases or raw fonts. Local development uses optional SF Pro atlas pairs supplied in `assets/aperture/font`; without those assets the custom text renderer cannot display the interface. Use only fonts you have rights to use or distribute. Raw fonts in `font/source` are excluded from builds; do not distribute local JARs containing private font assets.

```kotlin
canvas.text("Aperture",24f,24f,16f,0xffeeeeee.toInt(),MsdfFace.display)
val width=MsdfText.measure("Aperture",16f,MsdfFace.display)
```

For development-only testing, `-Daperture.previewClickGui=true` opens the window after joining a world; additionally set `-Daperture.previewClickGuiScreenshot=true` to save a screenshot. `-Daperture.previewSettings=true` opens the first configurable function dialog in that preview.

Motion helpers in `graphics/animation` are reusable in any UI: `MotionClock.tick()` supplies elapsed seconds, `MotionSpring.step(target,dt)` drives a continuous spring, and `MotionTween.step(target,dt)` interpolates through a selected `MotionEase`. A `-Daperture.reduceMotion=true` JVM option disables motion transitions without disabling controls.

## Shader hot reload

With a Fabric development client, edits to `.vsh`, `.fsh` and `.glsl` in `src/client/resources/assets/aperture/shaders` are detected automatically. Save a shader while Minecraft is rendering; the active Aperture pipelines are compiled against a stable source snapshot and switched only after every previously used pipeline compiles. Invalid shader edits keep the previous working generation and emit a warning. Retired GPU pipelines are closed after a render fence.

The development watcher can be disabled with `-Daperture.shaderHotReload=false`. An explicit source directory can be selected with `-Daperture.shaderDir=/path/to/shaders`. Normal packaged clients use Minecraft's pipeline/resource cache.

## License

GNU General Public License v3. See [LICENSE](LICENSE).
