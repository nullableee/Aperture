package why.nully.cry.client.graphics.composition

import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.LoadingOverlay
import net.minecraft.client.renderer.GameRenderer
import why.nully.cry.client.Aperture
import why.nully.cry.client.appkit.activity.media.NowPlaying
import why.nully.cry.client.appkit.windows.ClickGuiPreview
import why.nully.cry.client.appkit.windows.IslandPreview
import why.nully.cry.client.appkit.windows.SetupAssistantScreen
import why.nully.cry.client.appkit.windows.LockScreen
import why.nully.cry.client.core.events.EventBackdrop2D
import why.nully.cry.client.core.events.EventRender2D
import why.nully.cry.client.graphics.materials.GlassGyroscope
import why.nully.cry.client.graphics.materials.GlassRenderer
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.graphics.rendering.effects.GenieRenderer
import why.nully.cry.client.graphics.rendering.effects.PresentationBlurRenderer
import why.nully.cry.client.graphics.rendering.images.ArtworkBatch
import why.nully.cry.client.graphics.rendering.shapes.LiquidBatch
import why.nully.cry.client.graphics.rendering.shapes.ShapeBatch
import why.nully.cry.client.graphics.rendering.shapes.StrokeBatch
import why.nully.cry.client.graphics.rendering.shaders.ShaderHotReload
import why.nully.cry.client.graphics.rendering.text.MsdfBatch
import why.nully.cry.client.graphics.rendering.text.MsdfText

object UiCompositor {
 @JvmStatic fun render(renderer:GameRenderer,aboveGui:Boolean) {
  RenderSystem.assertOnRenderThread()
  val minecraft:Minecraft?=Minecraft.getInstance()
  if (minecraft==null || !minecraft.isGameLoadFinished() || !Aperture.instance.initialized) return
  if (minecraft.gui.overlay() is LoadingOverlay) { ShaderHotReload.invalidate();MsdfBatch.invalidate();ArtworkBatch.invalidate();return }
  MsdfText.resources(minecraft.resourceManager)
  ShaderHotReload.poll()
  val window=renderer.gameRenderState().windowRenderState
  if (window.isMinimized || window.guiScale<=0 || window.width<=0 || window.height<=0) return
  val target=renderer.mainRenderTarget()
  if (target.width<=0 || target.height<=0 || target.colorTextureView==null) return
  if (!aboveGui) GlassGyroscope.sample(minecraft)
  val scale=window.guiScale.toFloat()
  val canvas=Render2D(window.width/scale,window.height/scale,scale)
  try {
   if (aboveGui) {
    when (val screen=minecraft.gui.screen()) {
     is SetupAssistantScreen -> screen.paint(canvas)
     is LockScreen -> if (minecraft.gui.overlay()==null) screen.paint(canvas)
     else -> Aperture.instance.eventBus.post(EventRender2D(canvas))
    }
   }
   else Aperture.instance.eventBus.post(EventBackdrop2D(canvas))
   canvas.submit(target)
   if (aboveGui) { ClickGuiPreview.capture(minecraft,target);IslandPreview.capture(minecraft,target) }
  } finally { canvas.finish() }
 }

 @JvmStatic fun close() {
  RenderSystem.assertOnRenderThread()
  try { NowPlaying.stop() } finally {
   try { ShaderHotReload.close() } finally {
    try { GlassRenderer.close() } finally { try { ShapeBatch.close() } finally { StrokeBatch.close(); try { LiquidBatch.close() } finally { try { GenieRenderer.close() } finally { try { PresentationBlurRenderer.close() } finally { try { ArtworkBatch.close() } finally { MsdfBatch.close() } } } } } }
   }
  }
 }
}
