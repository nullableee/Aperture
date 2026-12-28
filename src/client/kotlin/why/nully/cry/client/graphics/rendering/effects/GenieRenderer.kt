package why.nully.cry.client.graphics.rendering.effects

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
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
import java.nio.ByteOrder
import java.util.EnumMap
import kotlin.math.abs
import kotlin.math.max

internal object GenieRenderer {
 private var captured:TextureTarget?=null
 private val retired=HashSet<TextureTarget>()
 private val layouts=EnumMap<GpuFormat,RenderPassLayout>(GpuFormat::class.java)
 private val resources=BindGroupLayout.builder().withUniform("Window",UniformType.COMBINED_IMAGE_SAMPLER)
  .withUniform("GenieData",UniformType.UNIFORM_BUFFER).build()
 private val shader=Identifier.fromNamespaceAndPath("aperture","core/genie")
 private val pipeline=RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("aperture","pipeline/genie"))
  .withVertexShader(shader).withFragmentShader(shader)
  .withBindGroupLayout(resources).withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
  .withCull(false).withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)).build()

 private val islandShader=Identifier.fromNamespaceAndPath("aperture","core/genie_islands")
 private val islandPipeline=RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("aperture","pipeline/genie_islands"))
  .withVertexShader(islandShader).withFragmentShader(islandShader)
  .withBindGroupLayout(resources).withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
  .withCull(false).withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)).build()

 private fun snapshot(w:Int,h:Int,format:GpuFormat):TextureTarget {
  val previous=captured
  if (previous!=null && previous.width==w && previous.height==h && previous.colorTexture?.format==format) return previous
  val next=TextureTarget("Aperture | Genie source",w,h,format,null)
  captured=next
  if (previous!=null) {
   retired.add(previous)
   RenderSystem.queueFencedTask { if (retired.remove(previous)) previous.destroyBuffers() }
  }
  return next
 }

 fun draw(target:RenderTarget,w:Float,h:Float,item:GenieDraw,clip:ClipRect?,capture:(RenderTarget)->Unit) {
  RenderSystem.assertOnRenderThread()
  val view=target.colorTextureView ?: return
  val source=target.colorTexture ?: return
  val pw=view.getWidth(0);val ph=view.getHeight(0)
  if (pw<=0 || ph<=0 || w<=0f || h<=0f) return
  val scissor=clip?.pixels(pw,ph,w,h)
  if (scissor!=null && (scissor.width<=0 || scissor.height<=0)) return
  val device=RenderSystem.getDevice()
  val image=snapshot(pw,ph,source.format)
  device.createCommandEncoder().copyTextureToTexture(source,checkNotNull(image.colorTexture),0,0,0,0,0,pw,ph)
  capture(image)
  val encoder=device.createCommandEncoder()
  val alignment=device.deviceInfo.limits().minUniformOffsetAlignment().toLong()
  val multiple=item.islands.isNotEmpty()
  val data=encoder.transientMemory().allocateGpuMapped(if (multiple) 256L else 80L,alignment,GpuBuffer.USAGE_UNIFORM).use { memory ->
   val b=memory.data().order(ByteOrder.nativeOrder())
   b.putFloat(item.x).putFloat(item.y).putFloat(item.width).putFloat(item.height)
   b.putFloat(w).putFloat(h).putFloat(item.radius).putFloat(item.power)
   b.putFloat(item.targetX).putFloat(item.targetY).putFloat(item.targetWidth).putFloat(item.targetHeight)
   val padding=3.5f*item.shadowSigma+abs(item.shadowOffset)+2f*max(w/pw,h/ph)
   b.putFloat(item.progress).putFloat(item.shadowSigma).putFloat(item.shadowOffset).putFloat(padding)
   val c=item.shadowColor
   b.putFloat((c ushr 16 and 255)/255f).putFloat((c ushr 8 and 255)/255f).putFloat((c and 255)/255f).putFloat((c ushr 24)/255f)
   if (multiple) {
    b.putFloat(item.islands.size.toFloat()).putFloat(0f).putFloat(0f).putFloat(0f)
    for (i in 0 until 5) {
     val part=item.islands.getOrNull(i)
     if (part==null) repeat(4) { b.putFloat(0f) }
     else b.putFloat(part.x+part.width*0.5f-item.width*0.5f).putFloat(part.y+part.height*0.5f-item.height*0.5f).putFloat(part.width*0.5f).putFloat(part.height*0.5f)
    }
    for (i in 0 until 5) {
     val part=item.islands.getOrNull(i)
     b.putFloat(part?.radius ?: 0f).putFloat(part?.power?.coerceIn(2f,8f) ?: 2f).putFloat(0f).putFloat(0f)
    }
   }
   memory.slice()
  }
  val sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
  val layout=layouts.getOrPut(view.texture().format) { RenderPassLayout.simple("Aperture | Genie",view.texture().format,1) }
  encoder.createRenderPass({ "Aperture | Genie" },layout,view).use { pass ->
   pass.setPipeline(ShaderHotReload.pipeline(if (multiple) islandPipeline else pipeline,pass.activeSubpass()))
   pass.setUniform("Window",checkNotNull(image.colorTextureView),sampler)
   pass.setUniform("GenieData",data)
   if (scissor!=null) pass.enableScissor(scissor.x,ph-scissor.y-scissor.height,scissor.width,scissor.height)
   pass.draw(194,1,0,0)
  }
 }

 fun close() {
  captured?.destroyBuffers();captured=null
  for (target in retired) target.destroyBuffers()
  retired.clear();layouts.clear()
 }
}
