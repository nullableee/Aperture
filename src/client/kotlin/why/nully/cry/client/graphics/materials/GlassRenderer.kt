package why.nully.cry.client.graphics.materials

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.buffers.GpuBuffer
import com.mojang.renderpearl.api.buffers.GpuBufferSlice
import com.mojang.renderpearl.api.commands.CommandEncoder
import com.mojang.renderpearl.api.pipeline.BindGroupLayout
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.pipeline.RenderPassLayout
import com.mojang.renderpearl.api.pipeline.UniformType
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.renderer.RenderPassLayouts
import net.minecraft.resources.Identifier
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.rendering.shaders.ShaderHotReload
import java.nio.ByteOrder
import java.util.Optional
import java.util.function.Supplier
import kotlin.math.max
import kotlin.math.min

data class GlassPanel(val draw:GlassDraw,val clip:ClipRect?)

object GlassRenderer {
 private val sample=BindGroupLayout.builder().withUniform("Backdrop",UniformType.COMBINED_IMAGE_SAMPLER).build()
 private val surface=BindGroupLayout.builder()
  .withUniform("Sharp",UniformType.COMBINED_IMAGE_SAMPLER)
  .withUniform("Soft",UniformType.COMBINED_IMAGE_SAMPLER)
  .withUniform("GlassData",UniformType.UNIFORM_BUFFER).build()
 private val screen=Identifier.fromNamespaceAndPath("minecraft","core/screentriangle")
 private val down=pipeline("kawase_down",false)
 private val up=pipeline("kawase_up",false)
 private val composite=pipeline("liquid_glass_surface",true)
 private val filterLabel=Supplier { "Aperture | Kawase" }
 private val panelLabel=Supplier { "Aperture | Glass" }
 private var captured: RenderTarget?=null
 private var sharp: TextureTarget?=null
 private val pyramid=ArrayList<TextureTarget>(4)
 private var targetLayout: RenderPassLayout=RenderPassLayouts.COLOR_ONLY

 private fun id(name: String)=Identifier.fromNamespaceAndPath("aperture",name)

 private fun pipeline(name: String,glass: Boolean): RenderPipeline {
  return RenderPipeline.builder().withLocation(id("pipeline/$name"))
   .withVertexShader(if (glass) id("core/liquid_glass_surface") else screen)
   .withFragmentShader(id("core/$name")).withBindGroupLayout(if (glass) surface else sample)
   .withPrimitiveTopology(if (glass) PrimitiveTopology.TRIANGLE_STRIP else PrimitiveTopology.TRIANGLES)
   .withColorTargetState(if (glass) ColorTargetState(BlendFunction.TRANSLUCENT) else ColorTargetState.DEFAULT)
   .withCull(false).build()
 }

 private fun resize(width: Int,height: Int,format: GpuFormat) {
  val old=sharp
  if (old!=null && old.width==width && old.height==height && old.colorTexture?.format==format) return
  close()
  try {
   sharp=TextureTarget("Aperture | Sharp",width,height,format,null)
   targetLayout=if (format==GpuFormat.RGBA8_UNORM) RenderPassLayouts.COLOR_ONLY
    else RenderPassLayout.simple("Aperture | Glass surface",format)
   var w=width
   var h=height
   while (pyramid.size<4 && (w>1 || h>1)) {
    w=(w+1)/2; h=(h+1)/2
    pyramid+=TextureTarget("Aperture | Pyramid ${pyramid.size}",w,h,GpuFormat.RGBA8_UNORM,null)
   }
  } catch (error: Throwable) {
   close()
   throw error
  }
 }

 fun beginFrame(target: RenderTarget) {
  RenderSystem.assertOnRenderThread()
  captured=null
  val source=target.colorTexture ?: return
  if (target.width<=0 || target.height<=0) return
  resize(target.width,target.height,source.format)
  val snapshot=checkNotNull(sharp)
  val encoder=RenderSystem.getDevice().createCommandEncoder()
  encoder.copyTextureToTexture(source,checkNotNull(snapshot.colorTexture),0,0,0,0,0,target.width,target.height)
  var input=checkNotNull(snapshot.colorTextureView)
  for (i in pyramid.indices) {
   val next=checkNotNull(pyramid[i].colorTextureView)
   filter(encoder,input,next,down); input=next
  }
  for (i in pyramid.size-2 downTo 0) {
   val next=checkNotNull(pyramid[i].colorTextureView)
   filter(encoder,input,next,up); input=next
  }
  captured=target
 }

 private fun filter(encoder: CommandEncoder,source: GpuTextureView,destination: GpuTextureView,pipeline: RenderPipeline) {
  encoder.createRenderPass(filterLabel,RenderPassLayouts.COLOR_ONLY,destination,Optional.empty()).use { pass ->
   pass.setPipeline(ShaderHotReload.pipeline(pipeline,pass.activeSubpass()))
   pass.setUniform("Backdrop",source,RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
   pass.draw(3,1,0,0)
  }
 }

 fun draw(target:RenderTarget,viewWidth:Float,viewHeight:Float,glass:GlassDraw,clip:ClipRect?=null) {
  drawBatch(target,viewWidth,viewHeight,listOf(GlassPanel(glass,clip)))
 }

 fun drawBatch(target:RenderTarget,viewWidth:Float,viewHeight:Float,panels:List<GlassPanel>):Boolean {
  if (captured!==target || viewWidth<=0f || viewHeight<=0f || !viewWidth.isFinite() || !viewHeight.isFinite()) return false
  val clear=sharp?.colorTextureView ?: return false
  val soft=pyramid.firstOrNull()?.colorTextureView ?: clear
  val dest=target.colorTextureView ?: return false
  val device=RenderSystem.getDevice()
  val encoder=device.createCommandEncoder()
  val alignment=device.deviceInfo.limits().minUniformOffsetAlignment().toLong()
  val data=panels.map { prepare(encoder,alignment,target,viewWidth,viewHeight,it.draw,it.clip) ?: return false }
  if (data.isEmpty()) return true
  val sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
  val pipeline=ShaderHotReload.pipeline(composite,targetLayout.subpass(0))
  encoder.createRenderPass(panelLabel,targetLayout,dest,Optional.empty()).use { pass ->
   pass.setPipeline(pipeline)
   pass.setUniform("Sharp",clear,sampler);pass.setUniform("Soft",soft,sampler)
   for (slice in data) {
    pass.setUniform("GlassData",slice)
    pass.draw(4,1,0,0)
   }
  }
  return true
 }

 private fun prepare(encoder:CommandEncoder,alignment:Long,target:RenderTarget,viewWidth:Float,viewHeight:Float,glass:GlassDraw,clip:ClipRect?):GpuBufferSlice? {
  val (x,y,w,h,r,style,power)=glass
  if (!x.isFinite() || !y.isFinite() || !w.isFinite() || !h.isFinite() || !r.isFinite() || !power.isFinite()) return null
  if (w<=0f || h<=0f || style.opacity<=0f) return null
  val pixelX=viewWidth/target.width
  val pixelY=viewHeight/target.height
  val shadowPad=if (style.shadow>0f) style.bevel*1.1f else 0f
  val padX=max(pixelX*1.5f,shadowPad)
  val padY=max(pixelY*1.5f,shadowPad)
  val left=max(0f,max(x-padX,clip?.left ?: 0f))
  val top=max(0f,max(y-padY,clip?.top ?: 0f))
  val right=min(viewWidth,min(x+w+padX,clip?.right ?: viewWidth))
  val bottom=min(viewHeight,min(y+h+padY,clip?.bottom ?: viewHeight))
  if (left>=right || top>=bottom) return null
  return encoder.transientMemory().allocateGpuMapped(128L,alignment,GpuBuffer.USAGE_UNIFORM).use { memory ->
   val b=memory.data().order(ByteOrder.nativeOrder())
   b.putFloat(x).putFloat(y).putFloat(w).putFloat(h)
   b.putFloat(viewWidth).putFloat(viewHeight).putFloat(GlassGyroscope.lightX(style.gyro)).putFloat(GlassGyroscope.lightY(style.gyro))
   b.putFloat(left).putFloat(top).putFloat(right).putFloat(bottom)
   val tint=style.tint
   b.putFloat((tint ushr 16 and 255)/255f).putFloat((tint ushr 8 and 255)/255f)
   b.putFloat((tint and 255)/255f).putFloat((tint ushr 24)/255f)
   b.putFloat(style.saturation).putFloat(style.luminance).putFloat(style.opacity).putFloat(style.clarity)
   b.putFloat(r.coerceIn(0f,min(w,h)*0.5f)).putFloat(power.coerceIn(2f,8f)).putFloat(style.edge).putFloat(style.shadow)
   b.putFloat(style.refraction).putFloat(style.dispersion).putFloat(style.bevel).putFloat(style.fresnel)
   b.putFloat(style.ambientMix).putFloat(style.adaptiveContrast).putFloat(style.gloss).putFloat(style.mode.value)
   memory.slice()
  }
 }

 fun endFrame() { captured=null }

 fun close() {
  captured=null
  for (level in pyramid) level.destroyBuffers()
  pyramid.clear(); sharp?.destroyBuffers(); sharp=null
 }
}
