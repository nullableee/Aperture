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
- The extraction pass freezes the geometry on the current Fabric level render state. The submission pass reads only that snapshot; both line and quad batches are terrain-depth-tested and don't write depth. The client owns its GPU buffers, transforms and transparency passes. Order across material types is **not** painter's order. No primitives are submitted by default.

## Try it

Use `-Daperture.debug.world3d=10,65,10` in the **game JVM** options, then stand near those coordinates in any local world. It draws three one-block RGB axes and a small pale blue quad at this fixed point. Move the camera; the marker should stay anchored. Put a solid block between yourself and the marker; the marker should be hidden. Remove this JVM option for a normal launch. Nothing is written to world data or player settings by the probe.

Build and run the offline CPU regression from the project directory with JDK 25: `./gradlew --offline build` (or just `checkWorldRender`). The check uses vanilla submit storage and emitted vertices; it does not assert what a GPU actually displayed.
