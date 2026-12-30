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
import why.nully.cry.client.core.config.AppearanceStore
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
 private val mixSample=BindGroupLayout.builder().withUniform("Backdrop",UniformType.COMBINED_IMAGE_SAMPLER)
  .withUniform("Original",UniformType.COMBINED_IMAGE_SAMPLER).withUniform("BlurData",UniformType.UNIFORM_BUFFER).build()
 private val surface=BindGroupLayout.builder()
  .withUniform("Sharp",UniformType.COMBINED_IMAGE_SAMPLER)
  .withUniform("Soft",UniformType.COMBINED_IMAGE_SAMPLER)
  .withUniform("GlassData",UniformType.UNIFORM_BUFFER).build()
 private val screen=Identifier.fromNamespaceAndPath("minecraft","core/screentriangle")
 private val down=pipeline("kawase_down",false)
 private val up=pipeline("kawase_up",false)
 private val mixPipeline=pipeline("kawase_mix",false,mixSample)
 private val composite=pipeline("liquid_glass_surface",true)
 private val filterLabel=Supplier { "Aperture | Kawase" }
 private val panelLabel=Supplier { "Aperture | Glass" }
 private var captured: RenderTarget?=null
 private var sharp: TextureTarget?=null
 private val pyramid=ArrayList<TextureTarget>(GlassBlurPlan.MAX_LEVELS)
 private val mixed=HashMap<Int,TextureTarget>()
 private val retired=HashSet<TextureTarget>()
 private var blurPlan:GlassBlurPlan?=null
 private var blurred:GpuTextureView?=null
 private var targetLayout: RenderPassLayout=RenderPassLayouts.COLOR_ONLY

 private fun id(name: String)=Identifier.fromNamespaceAndPath("aperture",name)

 private fun pipeline(name:String,glass:Boolean,layout:BindGroupLayout=if (glass) surface else sample):RenderPipeline {
  return RenderPipeline.builder().withLocation(id("pipeline/$name"))
   .withVertexShader(if (glass) id("core/liquid_glass_surface") else screen)
   .withFragmentShader(id("core/$name")).withBindGroupLayout(layout)
   .withPrimitiveTopology(if (glass) PrimitiveTopology.TRIANGLE_STRIP else PrimitiveTopology.TRIANGLES)
   .withColorTargetState(if (glass) ColorTargetState(BlendFunction.TRANSLUCENT) else ColorTargetState.DEFAULT)
   .withCull(false).build()
 }

 private fun resize(width: Int,height: Int,format: GpuFormat) {
  val old=sharp
  if (old!=null && old.width==width && old.height==height && old.colorTexture?.format==format) return
  releaseTargets(true)
  try {
   sharp=TextureTarget("Aperture | Sharp",width,height,format,null)
   targetLayout=if (format==GpuFormat.RGBA8_UNORM) RenderPassLayouts.COLOR_ONLY
    else RenderPassLayout.simple("Aperture | Glass surface",format)
   var w=width
   var h=height
   while (pyramid.size<GlassBlurPlan.MAX_LEVELS && (w>1 || h>1)) {
    w=(w+1)/2; h=(h+1)/2
    pyramid+=TextureTarget("Aperture | Pyramid ${pyramid.size}",w,h,GpuFormat.RGBA8_UNORM,null)
   }
  } catch (error: Throwable) {
   releaseTargets(false)
   throw error
  }
 }

 private fun retire(target:TextureTarget) {
  retired.add(target)
  RenderSystem.queueFencedTask { if (retired.remove(target)) target.destroyBuffers() }
 }

 fun beginFrame(target: RenderTarget) {
  RenderSystem.assertOnRenderThread()
  endFrame()
  val source=target.colorTexture ?: return
  if (target.width<=0 || target.height<=0) return
  resize(target.width,target.height,source.format)
  val snapshot=checkNotNull(sharp)
  val encoder=RenderSystem.getDevice().createCommandEncoder()
  encoder.copyTextureToTexture(source,checkNotNull(snapshot.colorTexture),0,0,0,0,0,target.width,target.height)
  captured=target
 }

 private fun backdrop(encoder:CommandEncoder,clear:GpuTextureView,plan:GlassBlurPlan):GpuTextureView {
  if (plan.levels==0) return clear
  if (plan.sameKernel(blurPlan)) return checkNotNull(blurred)
  var input=clear
  for (i in 0 until plan.levels) {
   val next=checkNotNull(pyramid[i].colorTextureView)
   filter(encoder,input,next,down);input=next
  }
  for (i in plan.levels-2 downTo 0) {
   val level=pyramid[i]
   val next=if (i==plan.levels-2 && plan.blend<1f) {
    val result=mixed.getOrPut(i) { TextureTarget("Aperture | Kawase mix $i",level.width,level.height,GpuFormat.RGBA8_UNORM,null) }
    val view=checkNotNull(result.colorTextureView)
    mixLevels(encoder,input,checkNotNull(level.colorTextureView),view,plan.blend)
    view
   } else checkNotNull(level.colorTextureView).also { filter(encoder,input,it,up) }
   input=next
  }
  blurPlan=plan;blurred=input
  return input
 }

 private fun mixLevels(encoder:CommandEncoder,source:GpuTextureView,original:GpuTextureView,destination:GpuTextureView,weight:Float) {
  val device=RenderSystem.getDevice()
  val alignment=device.deviceInfo.limits().minUniformOffsetAlignment().toLong()
  val data=encoder.transientMemory().allocateGpuMapped(16L,alignment,GpuBuffer.USAGE_UNIFORM).use { memory ->
   memory.data().order(ByteOrder.nativeOrder()).putFloat(weight).putFloat(0f).putFloat(0f).putFloat(0f)
   memory.slice()
  }
  val sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
  encoder.createRenderPass(filterLabel,RenderPassLayouts.COLOR_ONLY,destination,Optional.empty()).use { pass ->
   pass.setPipeline(ShaderHotReload.pipeline(mixPipeline,pass.activeSubpass()))
   pass.setUniform("Backdrop",source,sampler);pass.setUniform("Original",original,sampler);pass.setUniform("BlurData",data)
   pass.draw(3,1,0,0)
  }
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
  val dest=target.colorTextureView ?: return false
  val device=RenderSystem.getDevice()
  val encoder=device.createCommandEncoder()
  val alignment=device.deviceInfo.limits().minUniformOffsetAlignment().toLong()
  val multiplier=AppearanceStore.blurMultiplier
  val data=panels.map { panel ->
   val plan=GlassBlurPlan.of(panel.draw.blurMultiplier ?: multiplier,pyramid.size)
   val slice=prepare(encoder,alignment,target,viewWidth,viewHeight,panel.draw,panel.clip,plan.weight) ?: return false
   plan to slice
  }
  if (data.isEmpty()) return true
  val sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
  val pipeline=ShaderHotReload.pipeline(composite,targetLayout.subpass(0))
  var start=0
  while (start<data.size) {
   val plan=data[start].first
   var end=start+1
   while (end<data.size && plan.sameKernel(data[end].first)) end++
   val soft=backdrop(encoder,clear,plan)
   encoder.createRenderPass(panelLabel,targetLayout,dest,Optional.empty()).use { pass ->
    pass.setPipeline(pipeline)
    pass.setUniform("Sharp",clear,sampler);pass.setUniform("Soft",soft,sampler)
    for (i in start until end) {
     pass.setUniform("GlassData",data[i].second)
     pass.draw(4,1,0,0)
    }
   }
   start=end
  }
  return true
 }

 private fun prepare(encoder:CommandEncoder,alignment:Long,target:RenderTarget,viewWidth:Float,viewHeight:Float,glass:GlassDraw,clip:ClipRect?,blurWeight:Float):GpuBufferSlice? {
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
  return encoder.transientMemory().allocateGpuMapped(144L,alignment,GpuBuffer.USAGE_UNIFORM).use { memory ->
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
   b.putFloat(blurWeight).putFloat(style.thickness).putFloat(0f).putFloat(0f)
   memory.slice()
  }
 }

 fun endFrame() { captured=null;blurPlan=null;blurred=null }

 private fun releaseTargets(fenced:Boolean) {
  endFrame()
  fun release(target:TextureTarget) { if (fenced) retire(target) else target.destroyBuffers() }
  for (level in pyramid) release(level)
  for (level in mixed.values) release(level)
  sharp?.let(::release)
  mixed.clear();pyramid.clear();sharp=null
 }

 fun close() {
  releaseTargets(false)
  for (target in retired) target.destroyBuffers()
  retired.clear()
 }
}
