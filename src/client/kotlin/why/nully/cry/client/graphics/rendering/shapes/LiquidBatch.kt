package why.nully.cry.client.graphics.rendering.shapes

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.buffers.GpuBuffer
import com.mojang.renderpearl.api.pipeline.BindGroupLayout
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.pipeline.RenderPassLayout
import com.mojang.renderpearl.api.pipeline.UniformType
import com.mojang.renderpearl.api.textures.FilterMode
import net.minecraft.resources.Identifier
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.rendering.shaders.ShaderHotReload
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.EnumMap

internal object LiquidBatch {
 private var backdrop:TextureTarget?=null
 private val retired=HashSet<TextureTarget>()
 private val layouts=EnumMap<GpuFormat,RenderPassLayout>(GpuFormat::class.java)
 private val format=VertexFormat.builder(1)
  .addAttribute("clipBox",GpuFormat.RGBA32_FLOAT)
  .addAttribute("geometry",GpuFormat.RGBA32_FLOAT)
  .addAttribute("extent",GpuFormat.RG32_FLOAT)
  .addAttribute("colorTop",GpuFormat.RGBA8_UNORM)
  .addAttribute("colorBottom",GpuFormat.RGBA8_UNORM)
  .addAttribute("colorRim",GpuFormat.RGBA8_UNORM)
  .addAttribute("opacity",GpuFormat.R32_FLOAT).build()
 private val resources=BindGroupLayout.builder().withUniform("Backdrop",UniformType.COMBINED_IMAGE_SAMPLER).build()
 private val shader=Identifier.fromNamespaceAndPath("aperture","core/liquid_lens")
 private val pipeline=RenderPipeline.builder()
  .withLocation(Identifier.fromNamespaceAndPath("aperture","pipeline/liquid_lens"))
  .withVertexShader(shader).withFragmentShader(shader)
  .withBindGroupLayout(resources).withVertexBinding(0,format).withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
  .withCull(false).withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)).build()

 private fun snapshot(w:Int,h:Int,format:GpuFormat):TextureTarget {
  val previous=backdrop
  if (previous!=null && previous.width==w && previous.height==h && previous.colorTexture?.format==format) return previous
  val next=TextureTarget("Aperture | Liquid backdrop",w,h,format,null)
  backdrop=next
  if (previous!=null) {
   retired.add(previous)
   RenderSystem.queueFencedTask { if (retired.remove(previous)) previous.destroyBuffers() }
  }
  return next
 }

 fun draw(target:RenderTarget,w:Float,h:Float,items:List<LiquidDraw>,clip:ClipRect?):Boolean {
  if (items.isEmpty() || !w.isFinite() || !h.isFinite() || w<=0f || h<=0f) return false
  RenderSystem.assertOnRenderThread()
  val view=target.colorTextureView ?: return false
  val pw=view.getWidth(0);val ph=view.getHeight(0)
  if (pw<=0 || ph<=0) return false
  val scissor=clip?.pixels(pw,ph,w,h)
  if (scissor!=null && (scissor.width<=0 || scissor.height<=0)) return false
  val sx=2f/w;val sy=2f/h
  val source=target.colorTexture ?: return false
  val copy=snapshot(pw,ph,source.format)
  val encoder=RenderSystem.getDevice().createCommandEncoder()
  encoder.copyTextureToTexture(source,checkNotNull(copy.colorTexture),0,0,0,0,0,pw,ph)
  val mapped=encoder.transientMemory().allocateGpuMapped(items.size.toLong()*format.vertexSize,4L,GpuBuffer.USAGE_VERTEX)
  val slice=mapped.slice()
  mapped.use {
   val data=it.data().order(ByteOrder.nativeOrder())
   for (item in items) {
    val ex=item.extentX+2f*w/pw;val ey=item.extentY+2f*h/ph
    data.putFloat(item.centerX*sx-1f).putFloat(1f-(item.y+item.height*0.5f)*sy)
    data.putFloat(ex*sx).putFloat(ey*sy)
    data.putFloat(item.width*0.5f).putFloat(item.height*0.5f).putFloat(item.morph).putFloat(item.skew)
    data.putFloat(ex).putFloat(ey)
    rgba(data,item.top);rgba(data,item.bottom);rgba(data,item.rim);data.putFloat(item.opacity)
   }
  }
  val sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
  val layout=layouts.getOrPut(view.texture().format) { RenderPassLayout.simple("Aperture | Liquid selection",view.texture().format,1) }
  encoder.createRenderPass({ "Aperture | Liquid selection" },layout,view).use { pass ->
   pass.setPipeline(ShaderHotReload.pipeline(pipeline,pass.activeSubpass()))
   pass.setUniform("Backdrop",checkNotNull(copy.colorTextureView),sampler)
   if (scissor!=null) pass.enableScissor(scissor.x,ph-scissor.y-scissor.height,scissor.width,scissor.height)
   pass.setVertexBuffer(0,slice)
   pass.draw(4,items.size,0,0)
  }
  return true
 }

 private fun rgba(data:ByteBuffer,color:Int) {
  data.put((color ushr 16).toByte()).put((color ushr 8).toByte()).put(color.toByte()).put((color ushr 24).toByte())
 }

 fun close() {
  backdrop?.destroyBuffers();backdrop=null
  for (target in retired) target.destroyBuffers()
  retired.clear();layouts.clear()
 }
}
