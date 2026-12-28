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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.EnumMap

object ShapeBatch {
 private val layouts=EnumMap<GpuFormat,RenderPassLayout>(GpuFormat::class.java)
 private val format=VertexFormat.builder(1)
  .addAttribute("clipBox",GpuFormat.RGBA32_FLOAT)
  .addAttribute("shapeSize",GpuFormat.RGBA32_FLOAT)
  .addAttribute("edgeStyle",GpuFormat.RGB32_FLOAT)
  .addAttribute("colorTL",GpuFormat.RGBA8_UNORM)
  .addAttribute("colorTR",GpuFormat.RGBA8_UNORM)
  .addAttribute("colorBR",GpuFormat.RGBA8_UNORM)
  .addAttribute("colorBL",GpuFormat.RGBA8_UNORM)
  .addAttribute("colorEdge",GpuFormat.RGBA8_UNORM)
  .build()
 private val shader=Identifier.fromNamespaceAndPath("aperture","core/shape")
 private val pipeline=RenderPipeline.builder()
  .withLocation(Identifier.fromNamespaceAndPath("aperture","pipeline/shape"))
  .withVertexShader(shader).withFragmentShader(shader)
  .withVertexBinding(0,format).withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
  .withCull(false).withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
  .build()

 fun draw(target: RenderTarget,viewportWidth: Float,viewportHeight: Float,shapes: List<ShapeDraw>,clip: ClipRect?=null) {
  if (shapes.isEmpty() || !viewportWidth.isFinite() || !viewportHeight.isFinite() || viewportWidth<=0f || viewportHeight<=0f) return
  RenderSystem.assertOnRenderThread()
  val view=target.colorTextureView ?: return
  val w=view.getWidth(0);val h=view.getHeight(0)
  if (w<=0 || h<=0) return
  val scissor=clip?.pixels(w,h,viewportWidth,viewportHeight)
  if (scissor!=null && (scissor.width<=0 || scissor.height<=0)) return
  val sx=2f/viewportWidth;val sy=2f/viewportHeight
  val px=viewportWidth/w;val py=viewportHeight/h
  val encoder=RenderSystem.getDevice().createCommandEncoder()
  val mapped=encoder.transientMemory().allocateGpuMapped(shapes.size.toLong()*format.vertexSize,4L,GpuBuffer.USAGE_VERTEX)
  val slice=mapped.slice()
  var count=0
  mapped.use {
   val data=it.data().order(ByteOrder.nativeOrder())
   for (s in shapes) {
    if (!s.x.isFinite() || !s.y.isFinite() || !s.width.isFinite() || !s.height.isFinite() || s.width<=0f || s.height<=0f) continue
    val hw=s.width*0.5f;val hh=s.height*0.5f
    val sigma=s.sigma
    val padX=px+s.shadowExtent;val padY=py+s.shadowExtent
    if (s.x>viewportWidth+padX || s.y>viewportHeight+padY || s.x+s.width < -padX || s.y+s.height < -padY) continue
    data.putFloat((s.x+hw)*sx-1f).putFloat(1f-(s.y+hh)*sy)
    data.putFloat((hw+padX)*sx).putFloat((hh+padY)*sy)
    data.putFloat(hw).putFloat(hh).putFloat(padX).putFloat(padY)
    data.putFloat(finiteClamp(s.radius,0f,minOf(hw,hh),0f))
    data.putFloat(finiteClamp(s.power,2f,8f,2f))
    data.putFloat(if (sigma>0f) -sigma else finiteClamp(s.strokeWidth,0f,minOf(hw,hh),0f))
    rgba(data,s.topLeft);rgba(data,s.topRight);rgba(data,s.bottomRight);rgba(data,s.bottomLeft);rgba(data,s.strokeColor)
    ++count
   }
  }
  if (count==0) return
  val layout=layouts.getOrPut(view.texture().format) { RenderPassLayout.simple("Aperture shapes",view.texture().format,1) }
  encoder.createRenderPass({ "Aperture shapes" },layout,view).use { pass ->
   pass.setPipeline(ShaderHotReload.pipeline(pipeline,pass.activeSubpass()))
   if (scissor!=null) pass.enableScissor(scissor.x,h-scissor.y-scissor.height,scissor.width,scissor.height)
   pass.setVertexBuffer(0,slice)
   pass.draw(4,count,0,0)
  }
 }

 private fun finiteClamp(value: Float,low: Float,high: Float,fallback: Float)=if (value.isFinite()) value.coerceIn(low,high) else fallback

 private fun rgba(data: ByteBuffer,color: Int) {
  data.put((color ushr 16).toByte()).put((color ushr 8).toByte()).put(color.toByte()).put((color ushr 24).toByte())
 }

 fun close() { layouts.clear() }
}
