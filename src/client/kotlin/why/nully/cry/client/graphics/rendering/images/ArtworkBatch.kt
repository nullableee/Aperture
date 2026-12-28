package why.nully.cry.client.graphics.rendering.images

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.platform.NativeImage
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
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.resources.Identifier
import why.nully.cry.client.appkit.activity.media.MediaArtwork
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.rendering.shaders.ShaderHotReload
import java.nio.ByteOrder
import java.util.EnumMap

internal object ArtworkBatch {
 private data class Key(val id:String,val width:Int,val height:Int)
 private class Page(val texture:GpuTexture,val view:GpuTextureView):AutoCloseable {
  override fun close() { try { view.close() } finally { texture.close() } }
 }
 private const val maxPages=8
 private const val maxRetired=16
 private val pages=LinkedHashMap<Key,Page>(maxPages+1,0.75f,true)
 private val retired=HashSet<Page>()
 private val layouts=EnumMap<GpuFormat,RenderPassLayout>(GpuFormat::class.java)
 private val format=VertexFormat.builder(1)
  .addAttribute("clipBox",GpuFormat.RGBA32_FLOAT)
  .addAttribute("imageSize",GpuFormat.RGBA32_FLOAT)
  .addAttribute("uvBox",GpuFormat.RGBA32_FLOAT)
  .addAttribute("style",GpuFormat.RG32_FLOAT).build()
 private val layout=BindGroupLayout.builder().withUniform("Artwork",UniformType.COMBINED_IMAGE_SAMPLER).build()
 private val shader=Identifier.fromNamespaceAndPath("aperture","core/artwork")
 private val pipeline=RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("aperture","pipeline/artwork"))
  .withVertexShader(shader).withFragmentShader(shader).withBindGroupLayout(layout)
  .withVertexBinding(0,format).withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
  .withCull(false).withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)).build()

 private fun page(image:MediaArtwork):Page? {
  val key=Key(image.id,image.width,image.height)
  pages[key]?.let { return it }
  if (retired.size>=maxRetired || !ArtworkDraw.valid(image)) return null
  val device=RenderSystem.getDevice()
  val next=NativeImage(image.width,image.height,false).use { native ->
   ArtworkDraw.premultiply(image.rgba,native.pixelBytes)
   val texture=device.createTexture("Aperture | Artwork",GpuTexture.USAGE_COPY_DST or GpuTexture.USAGE_TEXTURE_BINDING,
    GpuFormat.RGBA8_UNORM,image.width,image.height,1,1)
   try {
    native.writeToGpuTexture(device.createCommandEncoder(),texture)
    Page(texture,device.createTextureView(texture))
   } catch (error:Throwable) { texture.close();throw error }
  }
  pages[key]=next
  if (pages.size>maxPages) {
   val entries=pages.entries.iterator()
   val oldest=entries.next().value
   entries.remove()
   retire(oldest)
  }
  return next
 }

 fun draw(target:RenderTarget,w:Float,h:Float,item:ArtworkDraw,clip:ClipRect?) {
  RenderSystem.assertOnRenderThread()
  val view=target.colorTextureView ?: return
  val pw=view.getWidth(0);val ph=view.getHeight(0)
  if (pw<=0 || ph<=0 || w<=0f || h<=0f || !w.isFinite() || !h.isFinite()) return
  val scissor=clip?.pixels(pw,ph,w,h)
  if (scissor!=null && (scissor.width<=0 || scissor.height<=0)) return
  val page=page(item.image) ?: return
  val px=w/pw;val py=h/ph
  val hw=item.width*0.5f;val hh=item.height*0.5f
  val sx=2f/w;val sy=2f/h
  val encoder=RenderSystem.getDevice().createCommandEncoder()
  val mapped=encoder.transientMemory().allocateGpuMapped(format.vertexSize.toLong(),4L,GpuBuffer.USAGE_VERTEX)
  val slice=mapped.slice()
  mapped.use {
   val data=it.data().order(ByteOrder.nativeOrder())
   data.putFloat((item.x+hw)*sx-1f).putFloat(1f-(item.y+hh)*sy)
   data.putFloat((hw+px)*sx).putFloat((hh+py)*sy)
   data.putFloat(hw).putFloat(hh).putFloat(px).putFloat(py)
   for (v in item.crop) data.putFloat(v)
   data.putFloat(item.radius).putFloat(item.alpha)
  }
  val passLayout=layouts.getOrPut(view.texture().format) { RenderPassLayout.simple("Aperture artwork",view.texture().format,1) }
  encoder.createRenderPass({ "Aperture | Artwork" },passLayout,view).use { pass ->
   pass.setPipeline(ShaderHotReload.pipeline(pipeline,pass.activeSubpass()))
   pass.setUniform("Artwork",page.view,RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
   if (scissor!=null) pass.enableScissor(scissor.x,ph-scissor.y-scissor.height,scissor.width,scissor.height)
   pass.setVertexBuffer(0,slice)
   pass.draw(4,1,0,0)
  }
 }

 private fun retire(page:Page) {
  retired.add(page)
  RenderSystem.queueFencedTask { if (retired.remove(page)) page.close() }
 }

 fun invalidate() {
  for (page in pages.values) retire(page)
  pages.clear()
 }

 fun close() {
  for (page in pages.values) page.close()
  for (page in retired) page.close()
  pages.clear();retired.clear();layouts.clear()
 }
}
