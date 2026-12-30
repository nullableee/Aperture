package why.nully.cry.client.graphics.rendering.widgets

import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.state.gui.GuiElementRenderState
import net.minecraft.resources.Identifier
import org.joml.Matrix3x2f
import org.joml.Matrix3x2fc
import why.nully.cry.client.core.config.Appearance
import why.nully.cry.client.core.config.AppearanceStore
import why.nully.cry.client.core.config.GlassPreference
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.materials.GlassDraw
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.materials.GlassPanel
import kotlin.math.*

internal object VanillaWidgets {
 enum class Kind { button, highlighted, disabled, checkbox, checkboxHighlighted, checked, checkedHighlighted, slider }
 data class Palette(val top:Int,val bottom:Int,val rim:Int)
 data class SliderLayout(val start:Float,val end:Float,val thumb:Float,val trackY:Float,val radius:Float,val labelBottom:Int)
 private enum class Part { all, body, accent }
 private data class Point(val x:Float,val y:Float)
 private val directions=Array(24) {
  val a=-(1+it/6+(it%6)/5.0)*PI*.5
  Point(cos(a).toFloat(),sin(a).toFloat())
 }

 @JvmStatic fun kind(sprite:Identifier):Kind? {
  if (sprite.namespace!="minecraft") return null
  return when(sprite.path) {
   "widget/button","widget/realms_button" -> Kind.button
   "widget/button_highlighted","widget/realms_button_highlighted" -> Kind.highlighted
   "widget/button_disabled","widget/realms_button_disabled" -> Kind.disabled
   "widget/checkbox" -> Kind.checkbox
   "widget/checkbox_highlighted" -> Kind.checkboxHighlighted
   "widget/checkbox_selected" -> Kind.checked
   "widget/checkbox_selected_highlighted" -> Kind.checkedHighlighted
   else -> null
  }
 }

 @JvmStatic fun palette(light:Boolean,active:Boolean,highlighted:Boolean)=when {
  !active -> if (light) Palette(0xff454b55.toInt(),0xff353b45.toInt(),0xff686e79.toInt()) else Palette(0xff373c45.toInt(),0xff2b3038.toInt(),0xff505663.toInt())
  highlighted -> if (light) Palette(0xff3e70a8.toInt(),0xff285589.toInt(),0xffa5d0ff.toInt()) else Palette(0xff416598.toInt(),0xff294873.toInt(),0xff8ebcff.toInt())
  else -> if (light) Palette(0xff626d7f.toInt(),0xff49566b.toInt(),0xff99a8bd.toInt()) else Palette(0xff525763.toInt(),0xff333741.toInt(),0xff767e8d.toInt())
 }

 @JvmStatic fun validBox(x:Int,y:Int,width:Int,height:Int)=width>=4 && height>=4 && x.toLong()+width<=Int.MAX_VALUE && y.toLong()+height<=Int.MAX_VALUE

 @JvmStatic fun sliderLayout(x:Int,y:Int,width:Int,height:Int,value:Double):SliderLayout? {
  if (!validBox(x,y,width,height) || width<20 || height<17 || !value.isFinite()) return null
  val start=x+4f;val end=x+width-4f
  val thumb=start+(value.coerceIn(0.0,1.0)*(width-8)).toInt()
  return SliderLayout(start,end,thumb,y+height-4f,3.5f,y+height-8)
 }

 @JvmStatic fun sprite(graphics:GuiGraphicsExtractor?,pipeline:GuiPipeline,sprite:Identifier,x:Int,y:Int,width:Int,height:Int,tint:Int):Boolean {
  val kind=kind(sprite) ?: return false
  if (pipeline!=GuiPipeline.TEXTURED || (tint and 0xffffff)!=0xffffff || !validBox(x,y,width,height)) return false
  val checkbox=kind==Kind.checkbox || kind==Kind.checkboxHighlighted || kind==Kind.checked || kind==Kind.checkedHighlighted
  if (checkbox && (width<9 || height<9)) return false
  if (graphics==null) return false
  add(graphics,x,y,width,height,kind,kind!=Kind.disabled,kind==Kind.highlighted || kind==Kind.checkboxHighlighted || kind==Kind.checkedHighlighted,tint ushr 24,null)
  if (!checkbox) WidgetLabels.mark(graphics,x,y,width,height)
  return true
 }

 @JvmStatic fun slider(graphics:GuiGraphicsExtractor,x:Int,y:Int,width:Int,height:Int,value:Double,active:Boolean,highlighted:Boolean,alpha:Float):Boolean {
  val layout=sliderLayout(x,y,width,height,value) ?: return false
  add(graphics,x,y,width,height,Kind.slider,active,active && highlighted,Math.round(alpha.coerceIn(0f,1f)*255f),layout)
  WidgetLabels.mark(graphics,x,y,width,height)
  return true
 }

 private fun add(graphics:GuiGraphicsExtractor,x:Int,y:Int,width:Int,height:Int,kind:Kind,active:Boolean,highlighted:Boolean,alpha:Int,layout:SliderLayout?) {
  if (alpha==0) return
  val light=AppearanceStore.current==Appearance.light
  val element=element(graphics.pose(),graphics.scissorStack.peek(),x,y,width,height,kind,light,active,highlighted,alpha,layout) as? Element ?: return
  val panel=glassPanel(element.pose,element.rectangle,x,y,width,height,kind,light,active,highlighted,alpha,AppearanceStore.glassPreference)
  if (panel==null) graphics.guiRenderState.addGuiElement(element)
  else {
   graphics.guiRenderState.addGuiElement(Marker(panel,element.copy(part=Part.body)))
   graphics.guiRenderState.addGuiElement(element.copy(part=Part.accent))
  }
 }

 @JvmStatic fun element(original:Matrix3x2fc,scissor:ScreenRectangle?,x:Int,y:Int,width:Int,height:Int,kind:Kind,light:Boolean,active:Boolean,highlighted:Boolean,alpha:Int,layout:SliderLayout?):GuiElementRenderState? {
  val pose=Matrix3x2f(original)
  val rectangle=if (kind==Kind.slider) {
   val slider=layout ?: return null
   val top=floor(slider.trackY-slider.radius).toInt();val bottom=ceil(slider.trackY+slider.radius).toInt()
   ScreenRectangle(x,top,width,bottom-top)
  } else ScreenRectangle(x,y,width,height)
  val transformed=rectangle.transformMaxBounds(pose)
  val bounds=if (scissor==null) transformed else scissor.intersection(transformed) ?: return null
  return Element(pose,scissor,bounds,x,y,width,height,kind,palette(light,active,highlighted),light,active,highlighted,alpha,layout)
 }

 @JvmStatic fun glassPanel(pose:Matrix3x2fc,bounds:ScreenRectangle,x:Int,y:Int,width:Int,height:Int,kind:Kind,light:Boolean,active:Boolean,highlighted:Boolean,alpha:Int,preference:GlassPreference):GlassPanel? {
  if (kind==Kind.slider) return null
  val scale=pose.m00()
  if (!scale.isFinite() || scale<=0f || !pose.m11().isFinite() || !pose.m01().isFinite() || !pose.m10().isFinite() ||
   abs(pose.m11()-scale)>1e-5f || abs(pose.m01())>1e-5f || abs(pose.m10())>1e-5f ||
   !pose.m20().isFinite() || !pose.m21().isFinite() || !validBox(x,y,width,height) || alpha !in 1..255) return null
  val left=(x+.3f)*scale+pose.m20();val top=(y+.3f)*scale+pose.m21()
  val w=(width-.6f)*scale;val h=(height-.6f)*scale
  if (!left.isFinite() || !top.isFinite() || !w.isFinite() || !h.isFinite() || w<=0f || h<=0f) return null
  val clip=ClipRect(bounds.left().toFloat(),bounds.top().toFloat(),bounds.right().toFloat(),bounds.bottom().toFloat())
  if (clip.empty) return null
  val checked=kind==Kind.checked || kind==Kind.checkedHighlighted
  val color=if (checked) 0xff1465bb.toInt() else palette(light,active,highlighted).bottom
  fun tint(a:Int)=(color and 0xffffff) or (a shl 24)
  val liquid=GlassMaterial.regular.copy(tint=tint(if (checked) 0x92 else if (!active) 0xb0 else if (highlighted) 0x84 else 0x78),saturation=.84f,luminance=.72f,opacity=alpha/255f,clarity=.82f,edge=.27f,
   refraction=(9f*scale).coerceIn(0f,48f),dispersion=.09f,bevel=(8.5f*scale).coerceIn(0f,64f),fresnel=.86f,ambientMix=.1f,adaptiveContrast=.54f,gloss=.66f,shadow=0f,gyro=.3f)
  val material=if (preference==GlassPreference.liquid) liquid else liquid.frosted().copy(tint=tint(if (active) 0x9e else 0xb8),clarity=.15f)
  return GlassPanel(GlassDraw(left,top,w,h,bodyRadius(kind,width,height)*scale,material,2f),clip)
 }

 private fun bodyRadius(kind:Kind,width:Int,height:Int):Float {
  val checkbox=kind==Kind.checkbox || kind==Kind.checkboxHighlighted || kind==Kind.checked || kind==Kind.checkedHighlighted
  return min(width,height)*(if (checkbox) .28f else if (width<=height*1.25f) .34f else .45f)
 }

 private class Marker(override val panel:GlassPanel,val fallback:Element):GuiElementRenderState by fallback,NativeGlassMarker {
  override fun bounds()=fallback.bounds()
 }

 private data class Element(val pose:Matrix3x2fc,val scissor:ScreenRectangle?,val rectangle:ScreenRectangle,val x:Int,val y:Int,val width:Int,val height:Int,
  val kind:Kind,val palette:Palette,val light:Boolean,val active:Boolean,val highlighted:Boolean,val alpha:Int,val layout:SliderLayout?,val part:Part=Part.all):GuiElementRenderState {
  override fun pipeline()=GuiPipeline.DEFAULT
  override fun textureSetup()=TextureSetup.noTexture()
  override fun scissorArea()=scissor
  override fun bounds()=rectangle

  override fun buildVertices(out:VertexConsumer) {
   if (kind==Kind.slider) {
    val (start,end,thumb,cy,r)=layout ?: return
    val well=if (active) {
     if (light) 0xff77818e.toInt() else 0xff535c69.toInt()
    } else if (light) 0xff5d636d.toInt() else 0xff454b55.toInt()
    rounded(out,start-1.2f,cy-1.2f,end+1.2f,cy+1.2f,1.2f,Palette(well,well,well),0f,alpha,pose)
    if (thumb>start) {
     val blue=if (active) 0xff0a84ff.toInt() else 0xff78889b.toInt()
     rounded(out,start-1.2f,cy-1.2f,thumb+1.2f,cy+1.2f,1.2f,Palette(blue,blue,blue),0f,alpha,pose)
    }
    val knob=if (active) Palette(0xfffafcff.toInt(),0xffe1e9f2.toInt(),if (highlighted) 0xff4b9dff.toInt() else 0xff9caab9.toInt()) else Palette(0xffa8b0bf.toInt(),0xff8893a4.toInt(),0xff707b8c.toInt())
    rounded(out,thumb-r,cy-r,thumb+r,cy+r,r,knob,if (active && highlighted) .65f else .4f,alpha,pose)
    return
   }
   val checked=kind==Kind.checked || kind==Kind.checkedHighlighted
   val paint=if (checked) Palette(0xff3687df.toInt(),0xff1465bb.toInt(),if (highlighted) 0xffc7e4ff.toInt() else 0xff75b6f6.toInt()) else palette
   val size=min(width,height).toFloat()
   rounded(out,x+.3f,y+.3f,x+width-.3f,y+height-.3f,bodyRadius(kind,width,height),paint,.45f,alpha,pose,part!=Part.accent,part!=Part.body)
   if (part==Part.body) return
   if (checked) {
    val cx=x+width*.5f;val cy=y+height*.5f
    line(out,cx-size*.22f,cy,cx-size*.05f,cy+size*.16f,size*.105f,opacity(0xffffffff.toInt(),alpha),pose)
    line(out,cx-size*.05f,cy+size*.16f,cx+size*.25f,cy-size*.18f,size*.105f,opacity(0xffffffff.toInt(),alpha),pose)
   }
  }
 }

 private fun contour(x0:Float,y0:Float,x1:Float,y1:Float,radius:Float):Array<Point> {
  val r=radius.coerceIn(0f,min(x1-x0,y1-y0)*.5f)
  return Array(24) {
   val corner=it/6
   val cx=if (corner<2) x0+r else x1-r
   val cy=if (corner==0 || corner==3) y0+r else y1-r
   val n=directions[it]
   Point(cx+n.x*r,cy+n.y*r)
  }
 }

 private fun rounded(out:VertexConsumer,x0:Float,y0:Float,x1:Float,y1:Float,radius:Float,paint:Palette,stroke:Float,alpha:Int,pose:Matrix3x2fc,body:Boolean=true,edge:Boolean=true) {
  val extent=min(x1-x0,y1-y0)*.5f
  val r=radius.coerceIn(0f,extent)
  val aa=min(.65f,extent*.22f);val border=min(stroke,extent*.22f);val inset=aa+border
  val outer=contour(x0,y0,x1,y1,r)
  val middle=contour(x0+aa,y0+aa,x1-aa,y1-aa,r-aa)
  val inner=if (border>0f) contour(x0+inset,y0+inset,x1-inset,y1-inset,r-inset) else middle
  val center=Point((x0+x1)*.5f,(y0+y1)*.5f)
  val rim=opacity(paint.rim,alpha);val transparent=paint.rim and 0xffffff;val c=gradient(paint,center.y,y0,y1,alpha)
  for (i in outer.indices) {
   val j=(i+1)%outer.size
   val edgeI=if (border>0f) rim else gradient(paint,middle[i].y,y0,y1,alpha)
   val edgeJ=if (border>0f) rim else gradient(paint,middle[j].y,y0,y1,alpha)
   if (edge) {
    quad(out,outer[i],outer[j],middle[j],middle[i],transparent,transparent,edgeJ,edgeI,pose)
    if (border>0f) quad(out,middle[i],middle[j],inner[j],inner[i],rim,rim,rim,rim,pose)
   }
   if (body) {
    val a=gradient(paint,inner[i].y,y0,y1,alpha);val b=gradient(paint,inner[j].y,y0,y1,alpha)
    quad(out,inner[i],inner[j],center,center,a,b,c,c,pose)
   }
  }
 }

 private fun gradient(p:Palette,y:Float,top:Float,bottom:Float,alpha:Int):Int {
  val f=((y-top)/(bottom-top)).coerceIn(0f,1f)
  var result=0xff000000.toInt()
  for (shift in 0..16 step 8) {
   val a=(p.top ushr shift) and 255;val b=(p.bottom ushr shift) and 255
   result=result or (Math.round(a+(b-a)*f) shl shift)
  }
  return opacity(result,alpha)
 }

 private fun opacity(color:Int,alpha:Int)=(color and 0xffffff) or ((((color ushr 24)*alpha+127)/255) shl 24)

 private fun line(out:VertexConsumer,ax:Float,ay:Float,bx:Float,by:Float,width:Float,color:Int,pose:Matrix3x2fc) {
  val dx=bx-ax;val dy=by-ay;val d=hypot(dx,dy)
  val nx=-dy/d*width*.5f;val ny=dx/d*width*.5f
  quad(out,Point(ax-nx,ay-ny),Point(ax+nx,ay+ny),Point(bx+nx,by+ny),Point(bx-nx,by-ny),color,color,color,color,pose)
 }

 private fun quad(out:VertexConsumer,a:Point,b:Point,c:Point,d:Point,ca:Int,cb:Int,cc:Int,cd:Int,pose:Matrix3x2fc) {
  out.addVertexWith2DPose(pose,a.x,a.y).setColor(ca)
  out.addVertexWith2DPose(pose,b.x,b.y).setColor(cb)
  out.addVertexWith2DPose(pose,c.x,c.y).setColor(cc)
  out.addVertexWith2DPose(pose,d.x,d.y).setColor(cd)
 }
}
