package why.nully.cry.client.graphics.rendering.shapes

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.buffers.GpuBuffer
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.pipeline.RenderPassLayout
import net.minecraft.resources.Identifier
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.rendering.shaders.ShaderHotReload
import java.nio.ByteOrder
import java.util.EnumMap

internal object StrokeBatch {
 private val layouts=EnumMap<GpuFormat,RenderPassLayout>(GpuFormat::class.java)
 private val format=VertexFormat.builder(1)
  .addAttribute("clipBox",GpuFormat.RGBA32_FLOAT)
  .addAttribute("strokeSize",GpuFormat.RGBA32_FLOAT)
  .addAttribute("geometry",GpuFormat.RGBA32_FLOAT)
  .addAttribute("directions",GpuFormat.RGBA32_FLOAT)
  .addAttribute("style",GpuFormat.RG32_FLOAT)
  .addAttribute("color",GpuFormat.RGBA8_UNORM).build()
 private val shader=Identifier.fromNamespaceAndPath("aperture","core/analytic_stroke")
 private val pipeline=RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("aperture","pipeline/analytic_stroke"))
  .withVertexShader(shader).withFragmentShader(shader).withVertexBinding(0,format)
  .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP).withCull(false)
  .withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)).build()

 fun draw(target:RenderTarget,viewportWidth:Float,viewportHeight:Float,items:List<StrokeDraw>,clip:ClipRect?) {
  if (items.isEmpty() || viewportWidth<=0f || viewportHeight<=0f || !viewportWidth.isFinite() || !viewportHeight.isFinite()) return
  RenderSystem.assertOnRenderThread()
  val view=target.colorTextureView ?: return
  val w=view.getWidth(0);val h=view.getHeight(0)
  if (w<=0 || h<=0) return
  val scissor=clip?.pixels(w,h,viewportWidth,viewportHeight)
  if (scissor!=null && (scissor.width<=0 || scissor.height<=0)) return
  val sx=2f/viewportWidth;val sy=2f/viewportHeight
  val px=viewportWidth/w;val py=viewportHeight/h
  val encoder=RenderSystem.getDevice().createCommandEncoder()
  val mapped=encoder.transientMemory().allocateGpuMapped(items.size.toLong()*format.vertexSize,4L,GpuBuffer.USAGE_VERTEX)
  val slice=mapped.slice()
  mapped.use {
   val data=it.data().order(ByteOrder.nativeOrder())
   for (s in items) {
    val hw=s.width*0.5f;val hh=s.height*0.5f
    data.putFloat((s.x+hw)*sx-1f).putFloat(1f-(s.y+hh)*sy)
    data.putFloat((hw+px)*sx).putFloat((hh+py)*sy)
    data.putFloat(hw).putFloat(hh).putFloat(px).putFloat(py)
    data.putFloat(s.ax).putFloat(s.ay).putFloat(s.bx).putFloat(s.by)
    data.putFloat(s.startX).putFloat(s.startY).putFloat(s.endX).putFloat(s.endY)
    data.putFloat(s.halfWidth).putFloat(s.kind)
    val color=s.color
    data.put((color ushr 16).toByte()).put((color ushr 8).toByte()).put(color.toByte()).put((color ushr 24).toByte())
   }
  }
  val layout=layouts.getOrPut(view.texture().format) { RenderPassLayout.simple("Aperture strokes",view.texture().format,1) }
  encoder.createRenderPass({ "Aperture strokes" },layout,view).use { pass ->
   pass.setPipeline(ShaderHotReload.pipeline(pipeline,pass.activeSubpass()))
   if (scissor!=null) pass.enableScissor(scissor.x,h-scissor.y-scissor.height,scissor.width,scissor.height)
   pass.setVertexBuffer(0,slice)
   pass.draw(4,items.size,0,0)
  }
 }

 fun close() { layouts.clear() }
}
