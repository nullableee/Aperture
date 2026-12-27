package why.nully.cry.client.graphics.composition

import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.LoadingOverlay
import net.minecraft.client.renderer.GameRenderer
import why.nully.cry.client.Aperture
import why.nully.cry.client.core.events.EventBackdrop2D
import why.nully.cry.client.core.events.EventRender2D
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.materials.GlassRenderer
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.graphics.rendering.shapes.ShapeBatch
import why.nully.cry.client.graphics.rendering.shaders.ShaderHotReload
import kotlin.math.min

object UiCompositor {
 private val preview=java.lang.Boolean.getBoolean("aperture.preview2d")
 private val previewGlass=java.lang.Boolean.getBoolean("aperture.previewGlass")
 private val previewBlur=java.lang.Boolean.getBoolean("aperture.previewBlur")
 private var previewRendered=false

 @JvmStatic fun render(renderer:GameRenderer,aboveGui:Boolean) {
  RenderSystem.assertOnRenderThread()
  val minecraft:Minecraft?=Minecraft.getInstance()
  if (minecraft==null || !minecraft.isGameLoadFinished() || !Aperture.instance.initialized) return
  if (minecraft.gui.overlay() is LoadingOverlay) { ShaderHotReload.invalidate();return }
  ShaderHotReload.poll()
  val window=renderer.gameRenderState().windowRenderState
  if (window.isMinimized || window.guiScale<=0 || window.width<=0 || window.height<=0) return
  val target=renderer.mainRenderTarget()
  if (target.width<=0 || target.height<=0 || target.colorTextureView==null) return
  val scale=window.guiScale.toFloat()
  val canvas=Render2D(window.width/scale,window.height/scale,scale)
  try {
   var drewPreview=false
   if (aboveGui) {
    Aperture.instance.eventBus.post(EventRender2D(canvas))
    if (preview) drewPreview=drawPreview(canvas)
   } else Aperture.instance.eventBus.post(EventBackdrop2D(canvas))
   canvas.submit(target)
   if (drewPreview && !previewRendered) {
    previewRendered=true
    org.slf4j.LoggerFactory.getLogger("Aperture").info("Aperture preview rendered")
   }
  } finally { canvas.finish() }
 }

 private fun drawPreview(canvas:Render2D):Boolean {
  if (previewGlass) return drawGlassPreview(canvas)
  val width=min(420f,canvas.width*0.72f)
  val height=min(240f,canvas.height*0.66f)
  if (width<20f || height<20f) return false
  if (previewBlur) canvas.blur((canvas.width-width)*0.5f,(canvas.height-height)*0.5f,width,height,18f,4f)
  else canvas.glass((canvas.width-width)*0.5f,(canvas.height-height)*0.5f,width,height,18f,GlassMaterial.regular,4f)
  return true
 }

 private fun drawGlassPreview(canvas:Render2D):Boolean {
  val width=min(224f,canvas.width-20f)
  if (width<136f || canvas.height<84f) return false
  val height=68f
  val control=50f
  val panel=width-control-10f
  canvas.translate((canvas.width-width)*0.5f,(canvas.height-height)*0.5f) {
   glass(0f,0f,panel,height,22f,GlassMaterial.regular)
   glass(panel+10f,(height-control)*0.5f,control,control,25f,GlassMaterial.clear,2f)
   stroke(panel+10f+(control-14f)*0.5f,(height-14f)*0.5f,14f,14f,7f,1.5f,0xd9ffffff.toInt())
   circle(panel+10f+control*0.5f,height*0.5f,2.1f,0xe6ffffff.toInt())
  }
  return true
 }

 @JvmStatic fun close() {
  RenderSystem.assertOnRenderThread()
  try { ShaderHotReload.close() } finally {
   try { GlassRenderer.close() } finally { ShapeBatch.close() }
  }
 }
}
