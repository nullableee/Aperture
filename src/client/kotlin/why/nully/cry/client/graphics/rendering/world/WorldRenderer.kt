package why.nully.cry.client.graphics.rendering.world

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.CompareOp
import com.mojang.renderpearl.api.pipeline.DepthStencilState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import meteordevelopment.orbit.IEventBus
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
import net.minecraft.client.renderer.BindGroupLayouts
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.pipeline.RenderPipelines
import net.minecraft.client.renderer.rendertype.RenderSetup
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.resources.Identifier
import net.minecraft.world.phys.Vec3
import why.nully.cry.client.core.events.EventRender3D
import why.nully.cry.client.graphics.rendering.*

internal object WorldRenderer {
 private val opaqueQuads by lazy {
  val pipeline=RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
   .withLocation(Identifier.fromNamespaceAndPath("aperture","pipeline/world_opaque_quads"))
   .withVertexShader("core/position_color").withFragmentShader("core/position_color")
   .withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
   .withVertexBinding(0,DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
   .withCull(false).withColorTargetState(ColorTargetState.DEFAULT)
   .withDepthStencilState(DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL,true)).build()
  RenderType.create("aperture_opaque_quads",RenderSetup.nonOitBuilder(pipeline).createRenderSetup())
 }
 private val key=RenderStateDataKey.create<Frame3D> { "aperture:world_geometry" }
 private val probeOrigin=System.getProperty("aperture.debug.world3d")?.let { raw ->
  val parts=raw.split(',')
  if (parts.size!=3) return@let null
  val xyz=parts.map { it.trim().toDoubleOrNull()?.takeIf(Double::isFinite) ?: return@let null }
  Vec3(xyz[0],xyz[1],xyz[2])
 }

 fun install(bus:IEventBus) {
  LevelExtractionEvents.END_EXTRACTION.register { ctx ->
   val state=ctx.levelState()
   val extra=state as FabricRenderState
   extra.setData(key,null)
   if (state.cameraRenderState.initialized) {
    val frame=Render3D.extract(state.cameraRenderState.pos) { canvas ->
     bus.post(EventRender3D(canvas,ctx.level(),state.worldPartialTicks,state.cameraRenderState.yRot,state.cameraRenderState.xRot))
     probeOrigin?.let { probe(canvas,it) }
    }
    if (frame!=null) extra.setData(key,frame)
   }
  }
  LevelRenderEvents.COLLECT_SUBMITS.register { ctx ->
   val frame=(ctx.levelState() as FabricRenderState).getData(key)
   if (frame!=null) submit(frame,ctx.poseStack(),ctx.submitNodeCollector())
  }
 }

 @JvmName("submit")
 internal fun submit(frame:Frame3D,stack:PoseStack,collector:SubmitNodeCollector) {
  if (frame.quads.isNotEmpty()) {
   val (solid,glass)=frame.quads.partition { q -> (q.colorA and q.colorB and q.colorC and q.colorD) ushr 24==255 }
   if (solid.isNotEmpty()) submitQuads(solid,opaqueQuads,stack,collector)
   if (glass.isNotEmpty()) submitQuads(glass,RenderTypes.debugQuads(),stack,collector)
  }
  if (frame.lines.isNotEmpty()) collector.submitCustomGeometry(stack,RenderTypes.linesTranslucentNoDepthWrite()) { pose,out ->
   for (l in frame.lines) {
    val n=l.direction
    out.vertex(pose,l.a,l.color).setNormal(pose,n.x,n.y,n.z).setLineWidth(l.width)
    out.vertex(pose,l.b,l.color).setNormal(pose,n.x,n.y,n.z).setLineWidth(l.width)
   }
  }
 }

 private fun submitQuads(quads:List<Quad3D>,material:RenderType,stack:PoseStack,collector:SubmitNodeCollector) {
  collector.submitCustomGeometry(stack,material) { pose,out ->
   for (q in quads) {
    out.vertex(pose,q.a,q.colorA);out.vertex(pose,q.b,q.colorB)
    out.vertex(pose,q.c,q.colorC);out.vertex(pose,q.d,q.colorD)
   }
  }
 }

 private fun VertexConsumer.vertex(pose:PoseStack.Pose,p:Vertex3D,color:Int):VertexConsumer=
  addVertex(pose,p.x,p.y,p.z).setColor(color)

 private fun probe(canvas:Render3D,p:Vec3) {
  canvas.line(p,p.add(1.0,0.0,0.0),0xffff6060.toInt(),2f)
  canvas.line(p,p.add(0.0,1.0,0.0),0xff60ff80.toInt(),2f)
  canvas.line(p,p.add(0.0,0.0,1.0),0xff60a0ff.toInt(),2f)
  canvas.quad(p,p.add(0.6,0.0,0.0),p.add(0.6,0.6,0.0),p.add(0.0,0.6,0.0),0x997bbaff.toInt())
 }
}
