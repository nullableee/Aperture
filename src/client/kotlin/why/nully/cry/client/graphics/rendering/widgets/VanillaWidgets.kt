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
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.materials.GlassDraw
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.materials.GlassPanel
import why.nully.cry.client.graphics.rendering.shapes.LiquidDraw
import java.util.function.Consumer
import kotlin.math.*

internal object VanillaWidgets {
 enum class Kind { button, highlighted, disabled, checkbox, checkboxHighlighted, checked, checkedHighlighted, slider }
 data class Palette(val top:Int,val bottom:Int,val rim:Int)
 data class SliderLayout(val start:Float,val end:Float,val thumb:Float,val trackY:Float,val radius:Float,val labelBottom:Int)
 data class SliderPose(val center:Float,val pressure:Float,val deformation:Float)
 class SliderMotion {
  private val lead=MotionSpring(response=.10f)
  private val trail=MotionSpring(response=.24f)
  private val press=MotionSpring(response=.16f)
  private var last=0L
  private var start=Float.NaN
  private var end=Float.NaN

  fun sample(layout:SliderLayout,pressed:Boolean,now:Long):SliderPose {
   val reset=last==0L || now<last || now-last>500_000_000L || start!=layout.start || end!=layout.end
   val dt=if (reset) 0f else ((now-last)*1e-9f).coerceIn(0f,.05f)
   if (reset) { lead.snap(layout.thumb);trail.snap(layout.thumb);press.snap(if (pressed) 1f else 0f) }
   start=layout.start;end=layout.end;last=now
   val pressure=press.step(if (pressed) 1f else 0f,dt).coerceIn(0f,1f)
   if (!pressed && pressure<.01f) {
    lead.snap(layout.thumb);trail.snap(layout.thumb)
    return SliderPose(layout.thumb,0f,0f)
   }
   val a=lead.step(layout.thumb,dt);val b=trail.step(layout.thumb,dt)
   return SliderPose(a.coerceIn(start,end),pressure,tanh((a-b)/7f)*pressure)
  }
 }
 private enum class Part { all, body, track, accent }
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
  val labelBottom=y+min(10,height-9)
  val railHeight=y+height-labelBottom
  return SliderLayout(start,end,thumb,labelBottom+railHeight*.5f,min(3.75f,(railHeight-1f)*.5f),labelBottom)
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

 @JvmStatic fun slider(graphics:GuiGraphicsExtractor,x:Int,y:Int,width:Int,height:Int,value:Double,active:Boolean,highlighted:Boolean,alpha:Float,motion:SliderMotion,pressed:Boolean):Boolean {
  val layout=sliderLayout(x,y,width,height,value) ?: return false
  val amount=Math.round(alpha.coerceIn(0f,1f)*255f)
  val state=motion.sample(layout,active && pressed,System.nanoTime())
  if (amount>0) sliderLayers(graphics.pose(),graphics.scissorStack.peek(),x,y,width,height,layout,state,AppearanceStore.current==Appearance.light,active,highlighted,amount,AppearanceStore.glassPreference,graphics.guiRenderState::addGuiElement)
  WidgetLabels.mark(graphics,x,y,width,height)
  return true
 }

 @JvmStatic fun sliderLayers(pose:Matrix3x2fc,scissor:ScreenRectangle?,x:Int,y:Int,width:Int,height:Int,layout:SliderLayout,state:SliderPose,light:Boolean,active:Boolean,highlighted:Boolean,alpha:Int,material:GlassPreference,emit:Consumer<GuiElementRenderState>) {
  if (alpha !in 1..255) return
  val hot=active && highlighted
  val base=element(pose,scissor,x,y,width,height,Kind.slider,light,active,hot,alpha,layout) as? Element ?: return
  val body=base.copy(part=Part.body)
  val panel=glassPanel(base.pose,base.rectangle,x,y,width,height,Kind.slider,light,active,hot,alpha,material)
  emit.accept(if (panel==null) body else Marker(panel,body))
  emit.accept(base.copy(part=Part.track))
  val knob=base.copy(part=Part.accent,sliderPose=state)
  val lens=if (active && state.pressure>.01f) droplet(base.pose,base.rectangle,x,y,width,height,layout,state,alpha) else null
  emit.accept(if (lens==null) knob else LiquidMarker(lens.first,lens.second,knob))
 }

 @JvmStatic fun droplet(pose:Matrix3x2fc,bounds:ScreenRectangle,x:Int,y:Int,width:Int,height:Int,layout:SliderLayout,state:SliderPose,alpha:Int):Pair<LiquidDraw,ClipRect>? {
  val scale=pose.m00()
  if (!scale.isFinite() || scale<=0f || !pose.m11().isFinite() || !pose.m01().isFinite() || !pose.m10().isFinite() || abs(pose.m11()-scale)>1e-5f || abs(pose.m01())>1e-5f || abs(pose.m10())>1e-5f ||
   !pose.m20().isFinite() || !pose.m21().isFinite() || alpha !in 1..255 || !validBox(x,y,width,height) || width<20 || height<17 ||
   !state.center.isFinite() || !state.pressure.isFinite() || !state.deformation.isFinite() || state.pressure<=.01f) return null
  val shape=knobShape(x,width,layout,state)
  val item=shape.copy(centerX=shape.centerX*scale+pose.m20(),y=shape.y*scale+pose.m21(),width=shape.width*scale,height=shape.height*scale,opacity=alpha/255f)
  val clip=ClipRect(bounds.left().toFloat(),bounds.top().toFloat(),bounds.right().toFloat(),bounds.bottom().toFloat())
  if (clip.empty || !item.centerX.isFinite() || !item.y.isFinite() || !item.width.isFinite() || !item.height.isFinite()) return null
  return item to clip
 }

 private fun knobShape(x:Int,width:Int,layout:SliderLayout,state:SliderPose):LiquidDraw {
  val p=state.pressure.coerceIn(0f,1f)
  val available=2f*(layout.trackY-layout.labelBottom)
  val h=min(available*.88f,7.5f+2f*p)
  val w=8f+10f*p
  val item=LiquidDraw(state.center,layout.trackY-h*.5f,w,h,p*(.24f+.76f*abs(state.deformation).coerceIn(0f,1f)),state.deformation.coerceIn(-1f,1f),0x382a2e34,0x1611161d,0x806e7680.toInt())
  val extent=min(item.extentX+2.8f,width*.5f)
  return item.copy(centerX=state.center.coerceIn(x+extent,x+width-extent))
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
  if (kind==Kind.slider && layout==null) return null
  val rectangle=ScreenRectangle(x,y,width,height)
  val transformed=rectangle.transformMaxBounds(pose)
  val bounds=if (scissor==null) transformed else scissor.intersection(transformed) ?: return null
  return Element(pose,scissor,bounds,x,y,width,height,kind,palette(light,active,highlighted),light,active,highlighted,alpha,layout)
 }

 @JvmStatic fun glassPanel(pose:Matrix3x2fc,bounds:ScreenRectangle,x:Int,y:Int,width:Int,height:Int,kind:Kind,light:Boolean,active:Boolean,highlighted:Boolean,alpha:Int,preference:GlassPreference):GlassPanel? {
  if (kind==Kind.slider && (width<20 || height<17)) return null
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
   refraction=(9f*scale).coerceIn(0f,48f),dispersion=.09f,bevel=(8.5f*scale).coerceIn(0f,64f),fresnel=.86f,ambientMix=.1f,adaptiveContrast=.54f,gloss=.66f,shadow=0f,gyro=.3f,thickness=.92f)
  val material=if (preference==GlassPreference.liquid) liquid else liquid.frosted().copy(tint=tint(if (active) 0x9e else 0xb8),clarity=.15f)
  return GlassPanel(GlassDraw(left,top,w,h,bodyRadius(kind,width,height)*scale,material,2f),clip)
 }

 private fun bodyRadius(kind:Kind,width:Int,height:Int):Float {
  val checkbox=kind==Kind.checkbox || kind==Kind.checkboxHighlighted || kind==Kind.checked || kind==Kind.checkedHighlighted
  return min(width,height)*(if (checkbox) .28f else if (width<=height*1.25f) .34f else .45f)
 }

 private class LiquidMarker(override val liquid:LiquidDraw,override val clip:ClipRect,val fallback:Element):GuiElementRenderState by fallback,NativeLiquidMarker {
  override fun bounds()=fallback.bounds()
 }

 private class Marker(override val panel:GlassPanel,val fallback:Element):GuiElementRenderState by fallback,NativeGlassMarker {
  override fun bounds()=fallback.bounds()
 }

 private data class Element(val pose:Matrix3x2fc,val scissor:ScreenRectangle?,val rectangle:ScreenRectangle,val x:Int,val y:Int,val width:Int,val height:Int,
  val kind:Kind,val palette:Palette,val light:Boolean,val active:Boolean,val highlighted:Boolean,val alpha:Int,val layout:SliderLayout?,val part:Part=Part.all,val sliderPose:SliderPose?=null):GuiElementRenderState {
  override fun pipeline()=GuiPipeline.DEFAULT
  override fun textureSetup()=TextureSetup.noTexture()
  override fun scissorArea()=scissor
  override fun bounds()=rectangle

  override fun buildVertices(out:VertexConsumer) {
   if (kind==Kind.slider) {
    val slide=layout ?: return
    val (start,end,thumb,cy,r)=slide
    if (part!=Part.accent) rounded(out,x+.3f,y+.3f,x+width-.3f,y+height-.3f,bodyRadius(kind,width,height),palette,.45f,alpha,pose,part!=Part.track,part!=Part.body)
    if (part==Part.body) return
    val well=if (active) {
     if (light) 0xff626e7e.toInt() else 0xff444b57.toInt()
    } else if (light) 0xff626872.toInt() else 0xff393e47.toInt()
    if (part!=Part.accent) {
     val left=start;val right=end
     rounded(out,left,cy-r,right,cy+r,r,Palette(well,well,if (active && highlighted) 0xffa4caff.toInt() else well),if (active && highlighted) .5f else 0f,alpha,pose)
     if (thumb>start) {
      val fillRight=min(right,left+(right-left)*(thumb-start)/(end-start))
      val blue=if (active) 0xff176bd1.toInt() else 0xff616e81.toInt()
      if (fillRight-left>.1f) rounded(out,left,cy-r,fillRight,cy+r,min(r,(fillRight-left)*.5f),Palette(blue,blue,blue),0f,alpha,pose)
     }
    }
    if (part!=Part.track) {
     val state=sliderPose ?: SliderPose(thumb,0f,0f)
     val shape=knobShape(x,width,slide,state)
     val extent=min(shape.width*.5f+shape.gap*.5f,width*.5f)
     val knob=if (active) Palette(0xfffafcff.toInt(),0xffdce6f1.toInt(),0xffbac9da.toInt()) else Palette(0xffa8b0bf.toInt(),0xff8893a4.toInt(),0xff707b8c.toInt())
     rounded(out,shape.centerX-extent,shape.y,shape.centerX+extent,shape.y+shape.height,shape.radius,knob,.35f,alpha,pose)
    }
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
