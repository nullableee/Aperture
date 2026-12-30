package why.nully.cry.client.appkit.views

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.core.config.Appearance
import why.nully.cry.client.core.config.GlassPreference
import why.nully.cry.client.graphics.animation.MotionClock
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.MotionSpringStyle
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.graphics.rendering.text.MsdfText
import why.nully.cry.client.graphics.rendering.text.MsdfWeight
import kotlin.math.min

internal enum class LockAction { singleplayer,multiplayer,realms,options,quit,vanilla }

internal data class LockScreenLayout(val width:Float,val height:Float,val scale:Float,val progress:Float) {
 val dock=PanelRect((width-380f*scale)*0.5f,height*0.60f+(1f-progress)*22f*scale,380f*scale,68f*scale)
 val clockY=height*(0.43f-0.18f*progress)
 fun tile(action:LockAction)=PanelRect(dock.x+(8f+61f*action.ordinal)*scale,dock.y+8f*scale,59f*scale,52f*scale)
 fun hit(x:Float,y:Float)=if (progress<0.7f) null else LockAction.entries.firstOrNull { tile(it).contains(x,y) }
 companion object {
  fun fit(w:Float,h:Float,progress:Float)=LockScreenLayout(w,h,min(1f,min((w-10f).coerceAtLeast(1f)/380f,h.coerceAtLeast(1f)/320f)),progress.coerceIn(0f,1f))
 }
}

internal class LockScreenView {
 private val clock=MotionClock()
 private val entrance=MotionSpring.preset(0f,MotionSpringStyle.smooth,0.65f)
 private val hovers=LockAction.entries.associateWith { MotionSpring.preset(0f,MotionSpringStyle.snappy,0.23f) }
 private var layout:LockScreenLayout?=null
 var hovered:LockAction?=null
  private set
 val ready:Boolean get()=(layout?.progress ?: 0f)>=0.7f

 fun frame(width:Int,height:Int,x:Float,y:Float,revealed:Boolean,now:Long=System.nanoTime()) {
  val dt=clock.tick(now).coerceAtMost(0.1f)
  entrance.step(if (revealed) 1f else 0f,dt)
  layout=LockScreenLayout.fit(width.toFloat(),height.toFloat(),entrance.progress)
  hovered=layout?.hit(x,y)
  for ((action,spring) in hovers) spring.step(if (action==hovered) 1f else 0f,dt)
 }

 fun hit(x:Float,y:Float)=layout?.hit(x,y)
 fun paint(c:Render2D,time:String,date:String,hint:String,escape:String,labels:Map<LockAction,String>,focus:LockAction?,appearance:Appearance,glass:GlassPreference,status:String?,available:(LockAction)->Boolean) {
  val l=layout ?: LockScreenLayout.fit(c.width,c.height,entrance.progress)
  val s=l.scale;val p=l.progress;val w=c.width;val h=c.height
  val dark=appearance==Appearance.dark
  wallpaper(c,dark)
  centered(c,date,w*0.5f,l.clockY-43f*s,14f*s,w-10f,0xeaffffff.toInt(),MsdfWeight.medium)
  centered(c,time,w*0.5f,l.clockY,76f*s-13f*s*p,w-10f,0xffffffff.toInt(),MsdfWeight.light)
  if (p<0.999f) centered(c,hint,w*0.5f,h*0.79f,10f*s,w-12f,alpha(0xdfffffff.toInt(),1f-p),MsdfWeight.medium)
  if (p>0.001f) {
   val d=l.dock
   val base=GlassMaterial.clear.copy(tint=if (dark) 0x30374c68 else 0x30b3cde3,clarity=0.46f,opacity=p,
    refraction=7f*s,bevel=14f*s,dispersion=0.18f,shadow=0.17f)
   c.refreshBackdrop()
   c.glass(d.x,d.y,d.w,d.h,22f*s,if (glass==GlassPreference.liquid) base else base.frosted())
   for (action in LockAction.entries) {
    val r=l.tile(action)
    val enabled=available(action)
    val a=p*if (enabled) 1f else 0.35f
    val hover=if (enabled) hovers.getValue(action).progress else 0f
    if (hover>0f) c.roundedRect(r.x,r.y,r.w,r.h,12f*s,alpha(0x32ffffff,p*hover))
    if (focus==action) c.stroke(r.x,r.y,r.w,r.h,12f*s,0.85f*s,alpha(0xe4d6e8ff.toInt(),p))
    val cx=r.x+r.w*0.5f;val cy=r.y+19f*s
    icon(c,action,cx,cy,14f*s,alpha(0xfff3f8ff.toInt(),a))
    centered(c,labels.getValue(action),cx,r.y+39f*s,8.5f*s,r.w-5f*s,alpha(0xffeef3ff.toInt(),a),MsdfWeight.medium)
   }
   if (status!=null) centered(c,status,w*0.5f,d.bottom+11f*s,9f*s,w-8f,alpha(0xdfffffff.toInt(),p),MsdfWeight.medium)
  }
  centered(c,escape,w*0.5f,h-13f*s,8.5f*s,w-8f,0xbfffffff.toInt(),MsdfWeight.medium)
 }

 private fun wallpaper(c:Render2D,dark:Boolean) {
  val w=c.width;val h=c.height
  c.gradientRect(0f,0f,w,h,if (dark) 0xff10213e.toInt() else 0xff30557b.toInt(),if (dark) 0xff42567c.toInt() else 0xff82b3ca.toInt(),0xff122743.toInt(),0xff081a2e.toInt())
  val wide=w*1.72f;val tall=h*1.18f
  c.gradientRect(-w*0.57f,h*0.17f,wide,tall,0xff122c49.toInt(),0xff53768f.toInt(),0xff3f5b87.toInt(),0xff080f28.toInt(),min(wide,tall)*0.5f,2f)
  c.gradientRect(w*0.27f,h*0.35f,wide,tall,0xff8f8cae.toInt(),0xff5476a1.toInt(),0xff203157.toInt(),0xff1a2e59.toInt(),min(wide,tall)*0.5f,2f)
  c.gradientRect(-w*0.39f,h*0.66f,wide,tall,0xff35687a.toInt(),0xff57779c.toInt(),0xff112837.toInt(),0xff0e252a.toInt(),min(wide,tall)*0.5f,2f)
  c.gradientRect(0f,0f,w,h,0x36050c1d,0x10050c1d,0x64050c1d,0x26050c1d)
 }

 private fun centered(c:Render2D,value:String,x:Float,y:Float,size:Float,max:Float,color:Int,weight:MsdfWeight) {
  if (max<=0f || size<=0f) return
  val face=MsdfText.opticalFace(size,weight)
  val nominal=MsdfText.measure(value,size,face)
  val actual=if (nominal>max) size*max/nominal else size
  val width=MsdfText.measure(value,actual,face)
  c.text(value,x-width*0.5f,y-MsdfText.lineHeight(actual,face)*0.5f,actual,color,face)
 }

 private fun icon(c:Render2D,action:LockAction,x:Float,y:Float,size:Float,color:Int) {
  val k=size/16f
  fun line(a:Float,b:Float,u:Float,v:Float)=c.line(x+a*k,y+b*k,x+u*k,y+v*k,1.35f*k,color)
  fun box(a:Float,b:Float,w:Float,h:Float,r:Float=1.5f)=c.stroke(x+a*k,y+b*k,w*k,h*k,r*k,1.35f*k,color)
  fun ring(a:Float,b:Float,r:Float)=c.arc(x+a*k,y+b*k,r*k,1.35f*k,0f,6.283185f,color)
  when (action) {
   LockAction.singleplayer -> { box(-7f,-5f,14f,10f);line(-3f,1f,3f,1f);line(0f,-2f,0f,4f) }
   LockAction.multiplayer -> { ring(-3.7f,-3f,2.4f);ring(3.7f,-3f,2.4f);box(-7f,1f,6.5f,5f);box(.5f,1f,6.5f,5f) }
   LockAction.realms -> { ring(0f,0f,7f);line(-6.5f,0f,6.5f,0f);c.stroke(x-3f*k,y-7f*k,6f*k,14f*k,3f*k,1.05f*k,color) }
   LockAction.options -> { ring(0f,0f,5.1f);ring(0f,0f,2.1f);for (i in 0..7) {
    val a=i*Math.PI/4;val u=kotlin.math.cos(a).toFloat();val v=kotlin.math.sin(a).toFloat()
    line(5.3f*u,5.3f*v,7.3f*u,7.3f*v)
   } }
   LockAction.quit -> { c.arc(x,y,6.5f*k,1.35f*k,-0.95f,5.05f,color);line(0f,-8f,0f,-1f) }
   LockAction.vanilla -> { box(-7f,-6f,14f,12f,2f);line(-7f,-2f,7f,-2f);line(-4f,-4f,-3f,-4f) }
  }
 }

 private fun alpha(color:Int,amount:Float)=((color ushr 24)*amount.coerceIn(0f,1f)).toInt().shl(24) or (color and 0xffffff)
}
