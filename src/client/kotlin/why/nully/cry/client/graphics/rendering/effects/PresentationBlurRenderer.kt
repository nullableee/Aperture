package why.nully.cry.client.graphics.rendering.effects

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.buffers.GpuBuffer
import com.mojang.renderpearl.api.pipeline.BindGroupLayout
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

internal object PresentationBlurRenderer {
 private var background:TextureTarget?=null
 private var composed:TextureTarget?=null
 private val retired=HashSet<TextureTarget>()
 private val layouts=EnumMap<GpuFormat,RenderPassLayout>(GpuFormat::class.java)
 private val resources=BindGroupLayout.builder().withUniform("Background",UniformType.COMBINED_IMAGE_SAMPLER)
  .withUniform("Composed",UniformType.COMBINED_IMAGE_SAMPLER).withUniform("BlurData",UniformType.UNIFORM_BUFFER).build()
 private val pipeline=RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("aperture","pipeline/presentation_blur"))
  .withVertexShader(Identifier.fromNamespaceAndPath("minecraft","core/screentriangle"))
  .withFragmentShader(Identifier.fromNamespaceAndPath("aperture","core/presentation_blur"))
  .withBindGroupLayout(resources).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false)
  .withColorTargetState(ColorTargetState.DEFAULT).build()

 private fun retire(target:TextureTarget?) {
  if (target==null) return
  retired.add(target)
  RenderSystem.queueFencedTask { if (retired.remove(target)) target.destroyBuffers() }
 }

 private fun resize(w:Int,h:Int,format:GpuFormat) {
  val old=background
  if (old!=null && old.width==w && old.height==h && old.colorTexture?.format==format && composed!=null) return
  val before=TextureTarget("Aperture | Presentation background",w,h,format,null)
  val after=try { TextureTarget("Aperture | Presentation composition",w,h,format,null) }
   catch (error:Throwable) { before.destroyBuffers();throw error }
  retire(background);retire(composed)
  background=before;composed=after
 }

 fun draw(target:RenderTarget,w:Float,h:Float,clip:ClipRect,step:Float,capture:(RenderTarget)->Unit) {
  RenderSystem.assertOnRenderThread()
  val view=target.colorTextureView ?: return
  val source=target.colorTexture ?: return
  val pw=view.getWidth(0);val ph=view.getHeight(0)
  if (pw<=0 || ph<=0 || w<=0f || h<=0f) return
  val scissor=clip.pixels(pw,ph,w,h)
  if (scissor.width<=0 || scissor.height<=0) return
  resize(pw,ph,source.format)
  val before=checkNotNull(background)
  val after=checkNotNull(composed)
  val device=RenderSystem.getDevice()
  val copy=device.createCommandEncoder()
  copy.copyTextureToTexture(source,checkNotNull(before.colorTexture),0,0,0,0,0,pw,ph)
  copy.copyTextureToTexture(source,checkNotNull(after.colorTexture),0,0,0,0,0,pw,ph)
  capture(after)
  val encoder=device.createCommandEncoder()
  val alignment=device.deviceInfo.limits().minUniformOffsetAlignment().toLong()
  val data=encoder.transientMemory().allocateGpuMapped(16L,alignment,GpuBuffer.USAGE_UNIFORM).use { memory ->
   memory.data().order(ByteOrder.nativeOrder()).putFloat(step/w).putFloat(step/h).putFloat(0f).putFloat(0f)
   memory.slice()
  }
  val layout=layouts.getOrPut(source.format) { RenderPassLayout.simple("Aperture | Presentation blur",source.format) }
  val sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
  encoder.createRenderPass({ "Aperture | Presentation blur" },layout,view).use { pass ->
   pass.setPipeline(ShaderHotReload.pipeline(pipeline,pass.activeSubpass()))
   pass.setUniform("BlurData",data)
   pass.setUniform("Background",checkNotNull(before.colorTextureView),sampler)
   pass.setUniform("Composed",checkNotNull(after.colorTextureView),sampler)
   pass.enableScissor(scissor.x,ph-scissor.y-scissor.height,scissor.width,scissor.height)
   pass.draw(3,1,0,0)
  }
 }

 fun close() {
  background?.destroyBuffers();background=null
  composed?.destroyBuffers();composed=null
  for (target in retired) target.destroyBuffers()
  retired.clear();layouts.clear()
 }
}
