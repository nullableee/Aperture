package why.nully.cry.client.appkit.views

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.core.config.Appearance
import why.nully.cry.client.core.config.GlassPreference
import why.nully.cry.client.graphics.animation.MotionClock
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.MotionSpringStyle
import why.nully.cry.client.graphics.animation.UiMotion
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.graphics.rendering.text.MsdfText
import why.nully.cry.client.graphics.rendering.text.MsdfWeight
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal enum class LockAction(val top:Int,val bottom:Int) {
 singleplayer(0xff5ce4c1.toInt(),0xff078b79.toInt()),multiplayer(0xff69b8ff.toInt(),0xff3564cb.toInt()),
 realms(0xffba96fa.toInt(),0xff7252bc.toInt()),options(0xffa8b7c8.toInt(),0xff58677c.toInt()),
 quit(0xffff9878.toInt(),0xffd85659.toInt()),vanilla(0xffa2d96d.toInt(),0xff4a844e.toInt())
}

internal data class LockScreenLayout(val width:Float,val height:Float,val scale:Float,val progress:Float) {
 val dock=PanelRect((width-255f*scale)*.5f,height-(52f+6f*progress)*scale,255f*scale,47f*scale)
 val dateY=height*.112f-7f*scale*progress
 val clockY=dateY+33f*scale
 val identityY=height-69f*scale
 fun tile(action:LockAction)=PanelRect(dock.x+(7f+40f*action.ordinal+(if (action.ordinal>=3) 2f else 0f))*scale,dock.y+4f*scale,39f*scale,39f*scale)
 fun hit(x:Float,y:Float)=if (progress<.7f) null else LockAction.entries.firstOrNull { tile(it).contains(x,y) }
 fun crop(sourceW:Int,sourceH:Int):PanelRect {
  val ratio=(width/height.coerceAtLeast(1f))/(sourceW.toFloat()/sourceH)
  val zoom=if (UiMotion.reduced) 1f else 1f+.036f*progress
  val w=min(1f,ratio)/zoom;val h=min(1f,1f/ratio)/zoom
  return PanelRect((1f-w)*.5f,(1f-h)*.5f,w,h)
 }
 companion object {
  fun fit(w:Float,h:Float,progress:Float)=LockScreenLayout(w,h,minOf(1.7f,h/380f,(w-5f).coerceAtLeast(1f)/255f),progress.coerceIn(0f,1f))
 }
}

internal class LockScreenView {
 private val clock=MotionClock()
 private val entrance=MotionSpring.preset(0f,MotionSpringStyle.smooth,.63f)
 private val hovers=LockAction.entries.associateWith { MotionSpring.preset(0f,MotionSpringStyle.snappy,.25f) }
 private var layout:LockScreenLayout?=null
 var hovered:LockAction?=null
  private set
 val ready get()=(layout?.progress ?: 0f)>=.7f

 fun frame(width:Int,height:Int,x:Float,y:Float,revealed:Boolean,now:Long=System.nanoTime(),focus:LockAction?=null):LockScreenLayout {
  val dt=clock.tick(now).coerceAtMost(.1f)
  entrance.step(if (revealed) 1f else 0f,dt)
  val l=LockScreenLayout.fit(width.toFloat(),height.toFloat(),entrance.progress)
  layout=l;hovered=l.hit(x,y)
  val selected=focus ?: hovered
  for ((a,spring) in hovers) spring.step(if (a==selected) 1f else 0f,dt)
  return l
 }
 fun hit(x:Float,y:Float)=layout?.hit(x,y)

 fun paint(c:Render2D,time:String,date:String,hint:String,labelFor:(LockAction)->String,focus:LockAction?,appearance:Appearance,glass:GlassPreference,status:String?,available:(LockAction)->Boolean) {
  val l=layout ?: LockScreenLayout.fit(c.width,c.height,entrance.progress)
  val s=l.scale;val p=l.progress;val cx=l.width*.5f
  val lock=(1f-p*1.6f).coerceIn(0f,1f)
  if (lock>.002f) {
   val shade=alpha(0x390c1520,lock)
   c.gradientRect(0f,0f,c.width,l.clockY+78f*s,shade,shade,0x000c1520,0x000c1520)
   c.shadow(cx-155f*s,l.dateY-35f*s,310f*s,l.clockY-l.dateY+78f*s,48f*s,42f*s,alpha(0xa60c1520.toInt(),lock),2f)
   centered(c,date,cx,l.dateY,13.5f*s,l.width*.85f,alpha(0xffffffff.toInt(),lock),MsdfWeight.medium,true)
   centered(c,time,cx,l.clockY,59f*s,l.width*.88f,alpha(0xfffbfbfd.toInt(),lock),MsdfWeight.light,true)
   val y=l.identityY+8f*s*p
   seal(c,cx,y,14f*s,lock)
   centered(c,"Aperture",cx,y+24f*s,11.5f*s,l.width*.9f,alpha(0xffffffff.toInt(),lock),MsdfWeight.semibold,true)
   centered(c,hint,cx,y+40f*s,8.5f*s,l.width*.87f,alpha(0xfff0f3f6.toInt(),lock),MsdfWeight.regular,true)
  }
  val opacity=((p-.24f)/.76f).coerceIn(0f,1f)
  if (opacity<=.001f) return
  val d=l.dock
  val base=GlassMaterial.clear.copy(tint=if (appearance==Appearance.dark) 0x4c263441 else 0x53c6d3db,clarity=.52f,opacity=opacity,
   refraction=4.5f*s,bevel=8f*s,dispersion=.08f,shadow=.24f,gloss=.48f,thickness=.63f)
  c.refreshBackdrop()
  c.glass(d.x,d.y,d.w,d.h,13f*s,if (glass==GlassPreference.liquid) base else base.frosted())
  c.stroke(d.x,d.y,d.w,d.h,13f*s,.65f*s,alpha(0x58ffffff,opacity),4f)
  val split=d.x+127.5f*s
  c.line(split,d.y+10f*s,split,d.bottom-10f*s,.65f*s,alpha(0x64ffffff,opacity))
  for (action in LockAction.entries) {
   val r=l.tile(action)
   val enabled=available(action)
   val hover=if (enabled) hovers.getValue(action).progress else 0f
   val size=(31f+3f*hover)*s;val x=r.x+r.w*.5f;val y=r.y+r.h*.5f-3f*s*hover
   val a=opacity*if (enabled) 1f else .43f
   val radius=size*.265f
   c.shadow(x-size*.5f,y-size*.5f+1.5f*s,size,size,radius,1.9f*s,alpha(0x5e000000,a))
   c.gradientRect(x-size*.5f,y-size*.5f,size,size,alpha(action.top,a),alpha(action.top,a),alpha(action.bottom,a),alpha(action.bottom,a),radius,4f)
   c.stroke(x-size*.5f,y-size*.5f,size,size,radius,.65f*s,alpha(0x70ffffff,a),4f)
   if (focus==action) c.stroke(x-size*.5f-1.6f*s,y-size*.5f-1.6f*s,size+3.2f*s,size+3.2f*s,radius+1.6f*s,1.1f*s,alpha(0xffd6eeff.toInt(),opacity),4f)
   glyph(c,action,x,y,size/32f,a)
  }
  val selected=focus ?: hovered ?: return
  val r=l.tile(selected)
  val label=status ?: labelFor(selected)
  val fs=8.5f*s;val face=MsdfText.opticalFace(fs,MsdfWeight.medium)
  val width=(MsdfText.measure(label,fs,face)+14f*s).coerceAtMost(l.width-4f*s)
  val x=(r.x+r.w*.5f-width*.5f).coerceIn(2f*s,(l.width-width-2f*s).coerceAtLeast(2f*s))
  val y=d.y-26f*s
  c.roundedRect(x,y,width,17f*s,6f*s,alpha(0xe92b3038.toInt(),opacity))
  centered(c,label,x+width*.5f,y+8.5f*s,fs,width-8f*s,alpha(0xffffffff.toInt(),opacity),MsdfWeight.medium)
 }

 private fun seal(c:Render2D,x:Float,y:Float,r:Float,a:Float) {
  c.circle(x,y,r,alpha(0xba233b46.toInt(),a))
  c.arc(x,y,r-.55f*r/14f,.8f*r/14f,0f,6.283185f,alpha(0x89e2edef.toInt(),a))
  val k=r*.56f
  for (i in 0..5) {
   val angle=i*1.0471976f-.26f
   c.line(x+cos(angle)*k,y+sin(angle)*k,x+cos(angle+1.37f)*k*.44f,y+sin(angle+1.37f)*k*.44f,k*.23f,alpha(0xffedf5f3.toInt(),a))
  }
 }

 private fun glyph(c:Render2D,action:LockAction,x:Float,y:Float,k:Float,a:Float) {
  val fg=alpha(0xfff7fcff.toInt(),a);val ink=alpha(action.bottom,a)
  fun line(ax:Float,ay:Float,bx:Float,by:Float,t:Float=1.5f,col:Int=fg)=c.line(x+ax*k,y+ay*k,x+bx*k,y+by*k,t*k,col)
  fun box(ax:Float,ay:Float,w:Float,h:Float,r:Float=0f,col:Int=fg)=c.roundedRect(x+ax*k,y+ay*k,w*k,h*k,r*k,col)
  fun dot(ax:Float,ay:Float,r:Float,col:Int=fg)=c.circle(x+ax*k,y+ay*k,r*k,col)
  when (action) {
   LockAction.singleplayer -> {
    box(-10f,-6f,20f,12f,5.6f);line(-6.9f,0f,-2.1f,0f,1.55f,ink);line(-4.5f,-2.4f,-4.5f,2.4f,1.55f,ink)
    dot(3f,1.2f,1.2f,ink);dot(5.8f,-1.2f,1.2f,ink)
   }
   LockAction.multiplayer -> {
    box(-9f,-7f,15f,10f,4.6f,alpha(0xbde0eeff.toInt(),a));line(-5.4f,1.7f,-7.2f,4.6f,2f,alpha(0xbde0eeff.toInt(),a))
    box(-4f,-1.4f,14f,9f,4.2f);line(6.6f,6f,8.4f,8.6f,1.7f)
   }
   LockAction.realms -> {
    dot(.4f,-.5f,6.1f);dot(8.7f,-7.8f,.9f)
    line(-8.8f,4.6f,8.8f,-4.6f,2.8f,ink);line(-8.8f,5.8f,8.8f,-3.4f,1.45f)
   }
   LockAction.options -> {
    for (i in 0..7) {
     val v=i*.7853982f;line(5.1f*cos(v),5.1f*sin(v),7.8f*cos(v),7.8f*sin(v),2.75f)
    }
    c.arc(x,y,5.5f*k,3.8f*k,0f,6.283185f,fg)
   }
   LockAction.quit -> { c.arc(x,y+.4f*k,6.7f*k,2.1f*k,-.9f,4.94f,fg);line(0f,-8.6f,0f,-.5f,2.1f) }
   LockAction.vanilla -> {
    box(-7f,-7f,4.8f,4.8f);box(2.2f,-7f,4.8f,4.8f);box(-2.2f,-2.2f,4.4f,6.9f)
    box(-4.6f,.2f,2.5f,6.4f);box(2.1f,.2f,2.5f,6.4f)
   }
  }
 }

 private fun centered(c:Render2D,value:String,x:Float,y:Float,size:Float,max:Float,color:Int,weight:MsdfWeight,shadow:Boolean=false) {
  if (max<=0f || size<=0f) return
  val face=MsdfText.opticalFace(size,weight);val nominal=MsdfText.measure(value,size,face)
  val actual=if (nominal>max) size*max/nominal else size
  val left=x-MsdfText.measure(value,actual,face)*.5f;val top=y-MsdfText.lineHeight(actual,face)*.5f
  if (shadow) c.text(value,left,top+actual*.035f,actual,((color ushr 24)*.46f).toInt() shl 24,face)
  c.text(value,left,top,actual,color,face)
 }
 private fun alpha(color:Int,amount:Float)=((color ushr 24)*amount.coerceIn(0f,1f)).toInt().shl(24) or (color and 0xffffff)
}
