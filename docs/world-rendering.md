# World rendering (Minecraft 26.4.1)

Aperture visual functions can subscribe to `EventRender3D` on their usual Orbit bus. This is a world-space extraction event, not the HUD event. It is safe to sample the active level here; do not retain the level, event or canvas for later frames.

```kotlin
@EventHandler
private fun render(event:EventRender3D) {
 val a=Vec3(10.0,65.0,10.0)
 event.canvas.line(a,a.add(1.0,0.0,0.0),0xff80baff.toInt(),2f)
}
```

- Supply absolute `Vec3` positions, straight-alpha ARGB colors, and positive screen-space line widths. `quad(a,b,c,d,color)` takes the four corners of a plane **in perimeter order**. Positions are made camera-relative in double precision before conversion to GPU floats. Do not apply a second camera offset.
- Read `event.partialTick` for interpolation and `event.canvas.camera` for the camera used this frame. Emit only during the callback, from its thread. Invalid coordinates, transparent geometry, invalid/zero-length lines or submissions over the shared cap (16,384 primitives/frame) return false.
- The extraction pass freezes the geometry on the current Fabric level render state. The submission pass reads only that snapshot; lines and quads are depth-tested; fully opaque quads use a solid depth-writing batch, while translucent quads and lines do not write depth. The client owns its GPU buffers, transforms and transparency passes. Order across material types is **not** painter's order. No primitives are submitted by default.

## Try it

Use `-Daperture.debug.world3d=10,65,10` in the **game JVM** options, then stand near those coordinates in any local world. It draws three one-block RGB axes and a small pale blue quad at this fixed point. Move the camera; the marker should stay anchored. Put a solid block between yourself and the marker; the marker should be hidden. Remove this JVM option for a normal launch. Nothing is written to world data or player settings by the probe.

Build and run the offline CPU regression from the project directory with JDK 25: `./gradlew --offline build` (or just `checkWorldRender`). The check uses vanilla submit storage and emitted vertices; it does not assert what a GPU actually displayed.

## Spatial Glass preview

1. Enter a world and look into an open space.
2. Press **F10** (or toggle **Spatial Glass** in Aperture's Visual category).
3. The panel is placed 2.8 blocks along your current view. Walk around: it stays anchored in the world. Solid terrain occludes it.
4. Toggle again to hide it; turn it on again to place at the new location. Changing worlds disables it. The module has Size and Opacity settings; it is initially off.

This is a neutral, visionOS-inspired glass **mesh** with a continuous rounded silhouette, interpolated edge color, and a slight bevel. It does not sample/blur the world behind it or refract scene pixels. The translucent surface uses the vanilla depth-tested rendering pipeline, including its transparency modes. `Render3D.gradientQuad` allows per-vertex straight-alpha ARGB and a repeated last corner for triangles.

### Spatial Control Center

The **Content** setting defaults to Controls; choose **Glass only** to keep the empty panel. In Controls mode the three rounded tiles (left to right) toggle Dynamic Island, cycle the Aperture appearance (System → Dark → Light → System), and toggle the F2 screenshot-thumbnail preference. Light tiles indicate active preferences; the center tile uses a desktop monitor for System (follows the OS), a sun for explicit Light, and a moon for explicit Dark. Its fill still shows the effective light/dark appearance. F2 thumbnail display still requires Dynamic Island to be enabled.

Look at a tile in first person, inside normal block-interaction reach (capped at four blocks); a bright edge identifies the targeted tile. Press the normal attack button (left mouse by default) once to activate it. A consumed press stays consumed until release, even if you look away. Clicking gaps, other surfaces, occluded or rear-facing tiles, or clicking with the module off leaves vanilla input alone. Occlusion uses conservative CPU ray checks against block outlines, liquids and nearer visible entity bounding boxes; this can reject clicks through transparent surfaces too. It is not a GPU visibility readback. The back of the panel is glass only. The panel actions themselves are local and send no custom packets. The renderer remains a tinted glass mesh approximation, not framebuffer frost or refraction.

The control face is tessellated as a single planar partition. Tile bodies, borders and symbols form a single opaque, depth-writing surface; transparent entities behind it cannot blend over the tiles. The gaps and glass rim stay translucent and follow Opacity. The partition keeps tiles and glass disjoint without overlapping translucent geometry. The outer glass bevel retains its original mesh. The hit plane is the face itself. Adjacent spans bounded by the same contours and paint are merged, so unrelated icon vertices do not subdivide a whole panel. Local layouts are cached per glyph, and placed/colored geometry is cached until appearance/control state or hover changes. This removes internal ordering ambiguity without changing the native depth test.
