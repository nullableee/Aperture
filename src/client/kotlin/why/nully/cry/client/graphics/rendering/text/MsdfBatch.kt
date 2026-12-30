package why.nully.cry.client.graphics.rendering.text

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
import net.minecraft.client.gui.render.TextureSetup
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.rendering.shaders.ShaderHotReload
import java.nio.ByteOrder
import java.util.EnumMap

internal object MsdfBatch {
 private class Page(val atlas:MsdfAtlas,val texture:GpuTexture,val view:GpuTextureView):AutoCloseable {
  override fun close() { try { view.close() } finally { texture.close() } }
 }
 private val pages=EnumMap<MsdfFace,Page>(MsdfFace::class.java)
 private val retired=HashSet<Page>()
 private val layouts=EnumMap<GpuFormat,RenderPassLayout>(GpuFormat::class.java)
 private val format=VertexFormat.builder(1)
  .addAttribute("clipBox",GpuFormat.RGBA32_FLOAT).addAttribute("uvBox",GpuFormat.RGBA32_FLOAT)
  .addAttribute("field",GpuFormat.RG32_FLOAT).addAttribute("tint",GpuFormat.RGBA8_UNORM).build()
 private val layout=BindGroupLayout.builder().withUniform("Atlas",UniformType.COMBINED_IMAGE_SAMPLER).build()
 private fun id(name:String)=Identifier.fromNamespaceAndPath("aperture",name)
 private val pipeline=RenderPipeline.builder().withLocation(id("pipeline/msdf_text"))
  .withVertexShader(id("core/msdf_text")).withFragmentShader(id("core/msdf_text"))
  .withBindGroupLayout(layout).withVertexBinding(0,format).withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
  .withCull(false).withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)).build()

 private fun page(face:MsdfFace,atlas:MsdfAtlas):Page {
  val current=pages[face]
  if (current?.atlas===atlas) return current
  val device=RenderSystem.getDevice()
  val next=MsdfText.open(face,"png").use { stream ->
   NativeImage.read(stream).use { image ->
    require(image.width==atlas.width && image.height==atlas.height) { "MSDF texture size does not match metrics for $face" }
    val texture=device.createTexture("Aperture | "+face.asset,GpuTexture.USAGE_COPY_DST or GpuTexture.USAGE_TEXTURE_BINDING,
     GpuFormat.RGBA8_UNORM,image.width,image.height,1,1)
    try {
     image.writeToGpuTexture(device.createCommandEncoder(),texture)
     Page(atlas,texture,device.createTextureView(texture))
    } catch (e:Throwable) { texture.close();throw e }
   }
  }
  pages[face]=next
  if (current!=null) retire(current)
  return next
 }

 internal fun nativeTexture(face:MsdfFace,atlas:MsdfAtlas):TextureSetup {
  RenderSystem.assertOnRenderThread()
  return TextureSetup.singleTexture(page(face,atlas).view,RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
 }

 fun draw(target:RenderTarget,w:Float,h:Float,face:MsdfFace,runs:List<TextRun>,clip:ClipRect?) {
  RenderSystem.assertOnRenderThread()
  val view=target.colorTextureView ?: return
  val pw=view.getWidth(0);val ph=view.getHeight(0)
  if (w<=0 || h<=0 || pw<=0 || ph<=0 || runs.isEmpty()) return
  val scissor=clip?.pixels(pw,ph,w,h)
  if (scissor!=null && (scissor.width<=0 || scissor.height<=0)) return
  val bounds=clip ?: ClipRect(0f,0f,w,h)
  val atlas=MsdfText.atlas(face)
  val encoder=RenderSystem.getDevice().createCommandEncoder()
  val n=runs.sumOf { it.text.length.toLong() }
  if (n==0L) return
  val mapped=encoder.transientMemory().allocateGpuMapped(n*format.vertexSize,4L,GpuBuffer.USAGE_VERTEX)
  val slice=mapped.slice()
  var count=0
  mapped.use {
   val data=it.data().order(ByteOrder.nativeOrder())
   for (run in runs) {
    val bias=(run.weight*atlas.pixelsPerEm/atlas.range).coerceIn(0f,0.22f)
    val edge=atlas.edge-bias
    atlas.layout(run.text,run.size) { glyph,pen,baseline ->
     val x=run.x+pen;val y=run.y+baseline
     val l=x+glyph.left*run.size;val t=y+glyph.top*run.size
     val r=x+glyph.right*run.size;val b=y+glyph.bottom*run.size
     if (r>bounds.left && l<bounds.right && b>bounds.top && t<bounds.bottom) {
      data.putFloat(2f*l/w-1f).putFloat(1f-2f*t/h).putFloat(2f*r/w-1f).putFloat(1f-2f*b/h)
      data.putFloat(glyph.u0).putFloat(glyph.v0).putFloat(glyph.u1).putFloat(glyph.v1)
      data.putFloat(atlas.range).putFloat(edge)
      val c=run.color
      data.put((c ushr 16).toByte()).put((c ushr 8).toByte()).put(c.toByte()).put((c ushr 24).toByte())
      ++count
     }
    }
   }
  }
  if (count==0) return
  val page=page(face,atlas)
  val passLayout=layouts.getOrPut(view.texture().format) { RenderPassLayout.simple("Aperture text",view.texture().format,1) }
  encoder.createRenderPass({ "Aperture | MSDF" },passLayout,view).use { pass ->
   pass.setPipeline(ShaderHotReload.pipeline(pipeline,pass.activeSubpass()))
   pass.setUniform("Atlas",page.view,RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
   if (scissor!=null) pass.enableScissor(scissor.x,ph-scissor.y-scissor.height,scissor.width,scissor.height)
   pass.setVertexBuffer(0,slice)
   pass.draw(4,count,0,0)
  }
 }

 private fun retire(page:Page) {
  retired.add(page)
  RenderSystem.queueFencedTask { if (retired.remove(page)) page.close() }
 }

 fun invalidate() {
  for (page in pages.values) retire(page)
  pages.clear();MsdfText.resources(null)
 }
 fun close() {
  for (page in pages.values) page.close()
  for (page in retired) page.close()
  retired.clear();pages.clear();layouts.clear();MsdfText.resources(null)
 }
}
