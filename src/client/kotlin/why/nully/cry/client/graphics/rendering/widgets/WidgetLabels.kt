package why.nully.cry.client.graphics.rendering.widgets

import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.ActiveTextCollector
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.client.gui.TextAlignment
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.gui.screens.LoadingOverlay
import net.minecraft.client.renderer.BindGroupLayouts
import net.minecraft.client.renderer.RenderPassLayouts
import net.minecraft.client.renderer.pipeline.RenderPipelines
import net.minecraft.client.renderer.state.gui.GuiElementRenderState
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FontDescription
import net.minecraft.resources.Identifier
import net.minecraft.util.FormattedCharSequence
import net.minecraft.util.Util
import org.joml.Matrix3x2f
import org.joml.Matrix3x2fc
import why.nully.cry.client.graphics.rendering.text.*
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.*

internal object WidgetLabels {
 private const val size=8.5f
 private const val weight=.009f
 private data class Box(val x:Int,val y:Int,val w:Int,val h:Int)
 private class Scope(widget:AbstractWidget) { val owner=WeakReference(widget);var box:Box?=null }
 private val scopes=WeakHashMap<GuiGraphicsExtractor,Scope>()
 private val pipeline=RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
  .withLocation(Identifier.fromNamespaceAndPath("aperture","pipeline/widget_msdf"))
  .withVertexShader("core/position_tex_color").withFragmentShader(Identifier.fromNamespaceAndPath("aperture","core/widget_msdf"))
  .withShaderDefine("APERTURE_MSDF_RANGE",4).withShaderDefine("APERTURE_MSDF_EDGE",.5f-(weight*48f/4f).coerceIn(0f,.22f))
  .withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS).withBindGroupLayout(BindGroupLayouts.SAMPLER0)
  .withVertexBinding(0,DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
  .withCull(false).withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)).build()
 private val gui=GuiPipeline.of { pipeline }

 @Synchronized @JvmStatic fun begin(graphics:GuiGraphicsExtractor,widget:AbstractWidget) {
  scopes[graphics]=Scope(widget)
 }

 @Synchronized @JvmStatic fun end(graphics:GuiGraphicsExtractor,widget:AbstractWidget) {
  if (scopes[graphics]?.owner?.get()===widget) scopes.remove(graphics)
 }

 @Synchronized @JvmStatic fun mark(graphics:GuiGraphicsExtractor,x:Int,y:Int,width:Int,height:Int) {
  scopes[graphics]?.box=Box(x,y,width,height)
 }

 @Synchronized @JvmStatic fun wrap(graphics:GuiGraphicsExtractor,widget:AbstractWidget,effects:GuiGraphicsExtractor.HoveredTextEffects,delegate:ActiveTextCollector):ActiveTextCollector {
  val scope=scopes[graphics] ?: return delegate
  val box=scope.box;scope.box=null
  if (scope.owner.get()!==widget || effects!=GuiGraphicsExtractor.HoveredTextEffects.NONE || box!=Box(widget.x,widget.y,widget.width,widget.height)) return delegate
  return Collector(graphics,delegate)
 }

 private class Collector(val graphics:GuiGraphicsExtractor,val delegate:ActiveTextCollector):ActiveTextCollector {
  override fun defaultParameters()=delegate.defaultParameters()
  override fun defaultParameters(value:ActiveTextCollector.Parameters)=delegate.defaultParameters(value)
  override fun accept(alignment:TextAlignment,x:Int,y:Int,parameters:ActiveTextCollector.Parameters,text:FormattedCharSequence)=delegate.accept(alignment,x,y,parameters,text)
  override fun acceptScrolling(message:Component,center:Int,left:Int,right:Int,top:Int,bottom:Int,parameters:ActiveTextCollector.Parameters) {
   if (!label(graphics,message.visualOrderText,center,left,right,top,bottom,parameters)) delegate.acceptScrolling(message,center,left,right,top,bottom,parameters)
  }
 }

 private data class Glyph(val x:Float,val y:Float,val r:Float,val b:Float,val u0:Float,val v0:Float,val u1:Float,val v1:Float,val color:Int,val face:MsdfFace)

 data class Styled(val text:String,val colors:List<Int>)

 private fun symbolAtlas()=try { MsdfText.atlas(MsdfFace.widgetSymbols).takeIf { it.range==4f && it.edge==.5f && it.pixelsPerEm==48f && it.supports(0xd7) && it.hasInk(0xd7) } } catch (_:Exception) { null }

 @JvmStatic fun styled(sequence:FormattedCharSequence,alpha:Float,face:MsdfFace):Styled? {
  if (!alpha.isFinite()) return null
  val atlas=MsdfText.atlas(face)
  val text=StringBuilder();val colors=ArrayList<Int>()
  val opacity=(alpha.coerceIn(0f,1f)*255f).roundToInt() shl 24
  val accepted=sequence.accept { _,style,cp ->
   val type=Character.getType(cp)
   val source=if (atlas.supports(cp)) atlas else if (cp==0xd7) symbolAtlas() else null
   if (text.length>=512 || Character.isISOControl(cp) || source==null || Character.getDirectionality(cp) in RTL ||
    type==Character.NON_SPACING_MARK.toInt() || type==Character.COMBINING_SPACING_MARK.toInt() || type==Character.ENCLOSING_MARK.toInt() ||
    style.font!=FontDescription.DEFAULT || style.isBold || style.isItalic || style.isUnderlined || style.isStrikethrough || style.isObfuscated ||
    style.clickEvent!=null || style.hoverEvent!=null || style.shadowColor!=null || style.insertion!=null) false
   else {
    text.appendCodePoint(cp)
    if (source.hasInk(cp)) colors+=opacity or (style.color?.value ?: 0xffffff)
    true
   }
  }
  return if (accepted) Styled(text.toString(),colors) else null
 }

 private val RTL=setOf(Character.DIRECTIONALITY_RIGHT_TO_LEFT,Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,Character.DIRECTIONALITY_ARABIC_NUMBER)

 @JvmStatic fun labelLeft(width:Float,left:Int,right:Int,center:Int,seconds:Double):Float {
  val overflow=max(0f,width-(right-left))
  if (overflow<=0f) return center.toFloat().coerceIn(left+width*.5f,right-width*.5f)-width*.5f
  val period=max(overflow*.5,3.0)
  val wave=(sin(PI*.5*cos(2*PI*seconds/period))*.5+.5).toFloat()
  return left-overflow*wave
 }

 private fun label(graphics:GuiGraphicsExtractor,sequence:FormattedCharSequence,center:Int,left:Int,right:Int,top:Int,bottom:Int,parameters:ActiveTextCollector.Parameters):Boolean {
  if (!RenderSystem.isOnRenderThread() || right<=left || bottom<=top) return false
  val minecraft=Minecraft.getInstance()
  if (!minecraft.isGameLoadFinished() || minecraft.gui.overlay() is LoadingOverlay) return false
  val posed=parameters.pose()
  if (abs(posed.m01())>1e-5f || abs(posed.m10())>1e-5f || posed.m00()<=0f || posed.m11()<=0f) return false
  val alpha=parameters.opacity()
  if (!alpha.isFinite()) return false
  if (alpha<=0f) return true
  return try {
   MsdfText.resources(minecraft.resourceManager)
   val face=MsdfText.opticalFace(size)
   val atlas=MsdfText.atlas(face)
   if (atlas.range!=4f || atlas.edge!=.5f || atlas.pixelsPerEm!=48f) return false
   val content=styled(sequence,alpha,face) ?: return false
   val string=content.text;val colors=content.colors
   val fallback=if (0xd7.toChar() in string && !atlas.supports(0xd7)) symbolAtlas() ?: return false else null
   val width=atlas.layout(string,size,fallback,null)
   val height=atlas.lineHeight*size
   if (!width.isFinite() || !height.isFinite() || height<=0f) return false
   val x=labelLeft(width,left,right,center,Util.getMillis()/1000.0)
   val y=(top+bottom-height)*.5f
   val glyphs=ArrayList<Glyph>();var i=0
   atlas.layout(string,size,fallback) { g,pen,baseline ->
    val gx=x+pen;val gy=y+baseline
    glyphs+=Glyph(gx+g.left*size,gy+g.top*size,gx+g.right*size,gy+g.bottom*size,g.u0,g.v0,g.u1,g.v1,colors[i++],if (atlas.supports(g.code)) face else MsdfFace.widgetSymbols)
   }
   if (i!=colors.size) return false
   if (glyphs.isEmpty()) return true
   val clip=parameters.withScissor(left,right,top,bottom).scissor()
   val pose=Matrix3x2f(posed)
   if (RenderSystem.getCompiledPipelineNullable(pipeline,RenderPassLayouts.COLOR_ONLY.subpass(0))==null) return false
   val labels=glyphs.groupBy { it.face }.mapNotNull { (source,run) ->
    val l=floor(run.minOf { it.x }).toInt();val t=floor(run.minOf { it.y }).toInt()
    val r=ceil(run.maxOf { it.r }).toInt();val b=ceil(run.maxOf { it.b }).toInt()
    val transformed=ScreenRectangle(l,t,r-l,b-t).transformMaxBounds(pose)
    val bounds=if (clip==null) transformed else clip.intersection(transformed) ?: return@mapNotNull null
    val texture=MsdfBatch.nativeTexture(source,if (source==face) atlas else fallback ?: return false)
    Label(pose,clip,bounds,texture,run)
   }
   labels.forEach(graphics.guiRenderState::addGuiElement)
   true
  } catch (_:Exception) { false }
 }

 private class Label(val pose:Matrix3x2fc,val clip:ScreenRectangle?,val rectangle:ScreenRectangle,val texture:TextureSetup,val glyphs:List<Glyph>):GuiElementRenderState {
  override fun pipeline()=gui
  override fun textureSetup()=texture
  override fun scissorArea()=clip
  override fun bounds()=rectangle
  override fun buildVertices(out:VertexConsumer) {
   for (g in glyphs) {
    out.addVertexWith2DPose(pose,g.x,g.y).setUv(g.u0,g.v0).setColor(g.color)
    out.addVertexWith2DPose(pose,g.x,g.b).setUv(g.u0,g.v1).setColor(g.color)
    out.addVertexWith2DPose(pose,g.r,g.b).setUv(g.u1,g.v1).setColor(g.color)
    out.addVertexWith2DPose(pose,g.r,g.y).setUv(g.u1,g.v0).setColor(g.color)
   }
  }
 }
}
