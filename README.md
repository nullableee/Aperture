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

The optical model is an original implementation inspired by the documented material behaviors in Apple’s [Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/) and [AppKit design session](https://developer.apple.com/videos/play/wwdc2025/310/). It is not Apple’s private shader implementation.

For an optional visual preview, use `-Daperture.preview2d=true` in the Minecraft JVM options. The preview renders a large regular Liquid Glass panel by default; add `-Daperture.previewBlur=true` for a pure-blur panel, or `-Daperture.previewGlass=true` for the regular and clear optical controls. The preview is disabled by default. `canvas.blur(...)` uses only the backdrop filter, without optical shading.

## Shader hot reload

With a Fabric development client, edits to `.vsh`, `.fsh` and `.glsl` in `src/client/resources/assets/aperture/shaders` are detected automatically. Save a shader while Minecraft is rendering; the active Aperture pipelines are compiled against a stable source snapshot and switched only after every previously used pipeline compiles. Invalid shader edits keep the previous working generation and emit a warning. Retired GPU pipelines are closed after a render fence.

The development watcher can be disabled with `-Daperture.shaderHotReload=false`. An explicit source directory can be selected with `-Daperture.shaderDir=/path/to/shaders`. Normal packaged clients use Minecraft's pipeline/resource cache.

## License

GNU General Public License v3. See [LICENSE](LICENSE).
