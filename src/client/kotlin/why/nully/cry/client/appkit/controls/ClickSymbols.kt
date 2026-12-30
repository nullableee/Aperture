package why.nully.cry.client.appkit.controls

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.appkit.views.ClickGuiFrame
import why.nully.cry.client.appkit.views.ClickTarget
import why.nully.cry.client.appkit.views.blend
import why.nully.cry.client.appkit.views.opacity
import why.nully.cry.client.core.functions.Category
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

internal object ClickSymbols {
 fun section(f:ClickGuiFrame,x:Float,y:Float,c:Category?,ink:Int,size:Float=10f) {
  val k=size/10f
  fun box(a:Float,b:Float,w:Float,h:Float,r:Float=0.55f)=f.fill(PanelRect(x+a*k,y+b*k,w*k,h*k),r*k,ink)
  fun ring(a:Float,b:Float,w:Float,h:Float,r:Float)=f.stroke(PanelRect(x+a*k,y+b*k,w*k,h*k),r*k,1.08f*k,ink)
  fun path(a:Float,b:Float,c:Float,d:Float)=line(f,x+a*k,y+b*k,x+c*k,y+d*k,1.02f*k,ink)
  when (c) {
   null -> for (i in 0..3) box((i%2)*5.5f+0.15f,(i/2)*5.5f+0.15f,4.2f,4.2f,1.1f)
   Category.hud -> {
    ring(0.35f,0.65f,9.3f,6.65f,1.3f)
    box(4.44f,7.15f,1.12f,1.65f);box(2.6f,8.65f,4.8f,1.0f)
   }
   Category.userInterface -> {
    ring(0.35f,0.8f,9.3f,8.4f,1.4f)
    box(3.35f,1.15f,1.05f,7.6f);box(1.35f,2.1f,1.15f,0.8f);box(1.35f,3.8f,1.15f,0.8f)
   }
   Category.visual -> {
    path(5f,0.65f,5f,9.35f);path(0.65f,5f,9.35f,5f)
    path(2.15f,2.15f,7.85f,7.85f);path(7.85f,2.15f,2.15f,7.85f)
    box(3.75f,3.75f,2.5f,2.5f,1.25f)
   }
   Category.world -> {
    ring(0.3f,0.3f,9.4f,9.4f,4.7f);ring(2.9f,0.55f,4.2f,8.9f,2.1f)
    box(0.8f,4.5f,8.4f,1.0f)
   }
   Category.utility -> {
    box(0.4f,2.15f,9.2f,1f);box(0.4f,6.85f,9.2f,1f)
    box(2.4f,0.8f,1.9f,3.7f,0.8f);box(6.1f,5.5f,1.9f,3.7f,0.8f)
   }
  }
 }

 fun dock(f:ClickGuiFrame,x:Float,y:Float,c:Category?,ink:Int,size:Float=12f) {
  val k=size/10f
  fun box(a:Float,b:Float,w:Float,h:Float,r:Float=0.6f)=f.fill(PanelRect(x+a*k,y+b*k,w*k,h*k),r*k,ink)
  fun ring(a:Float,b:Float,w:Float,h:Float,r:Float,weight:Float=1.2f)=f.stroke(PanelRect(x+a*k,y+b*k,w*k,h*k),r*k,weight*k,ink)
  fun path(a:Float,b:Float,c:Float,d:Float,weight:Float=1.2f)=line(f,x+a*k,y+b*k,x+c*k,y+d*k,weight*k,ink)
  when (c) {
   null -> for (i in 0..3) box(0.35f+(i%2)*5.05f,0.35f+(i/2)*5.05f,4.2f,4.2f,1f)
   Category.hud -> {
    ring(0.15f,0.55f,9.7f,6.85f,1.3f)
    box(1.7f,2.1f,2.9f,1f);box(1.7f,4f,5.3f,1f);box(4.4f,7.05f,1.2f,1.4f);box(2.5f,8.35f,5f,1.2f)
   }
   Category.userInterface -> {
    ring(0.15f,0.6f,9.7f,8.8f,1.35f)
    box(0.8f,2.55f,8.4f,1f)
    box(3.35f,3.2f,1.0f,5.5f)
   }
   Category.visual -> {
    for (sign in listOf(-1f,1f)) {
     path(0.6f,5f,2.1f,5f+sign*1.95f)
     path(2.1f,5f+sign*1.95f,3.6f,5f+sign*2.85f)
     path(3.6f,5f+sign*2.85f,5f,5f+sign*3f)
     path(5f,5f+sign*3f,6.4f,5f+sign*2.85f)
     path(6.4f,5f+sign*2.85f,7.9f,5f+sign*1.95f)
     path(7.9f,5f+sign*1.95f,9.4f,5f)
    }
    box(3.5f,3.5f,3f,3f,1.5f)
   }
   Category.world -> {
    ring(0.3f,0.3f,9.4f,9.4f,4.7f)
    ring(3.2f,0.7f,3.6f,8.6f,1.8f,0.9f)
    box(0.8f,4.45f,8.4f,1.1f)
   }
   Category.utility -> {
    for (i in 0..2) {
     val cx=1.6f+i*3.4f
     val y0=if (i==1) 6.6f else 3.4f
     box(cx-0.52f,0.5f,1.04f,9f)
     box(cx-1.6f,y0-0.9f,3.2f,1.8f,0.8f)
    }
   }
  }
 }

 fun gear(f:ClickGuiFrame,x:Float,y:Float,size:Float,ink:Int) {
  val cx=x+size*0.5f
  val cy=y+size*0.5f
  val d=size*0.66f
  val stroke=size*0.14f
  f.stroke(PanelRect(cx-d*0.5f,cy-d*0.5f,d,d),d*0.5f,size*0.18f,ink)
  for (i in 0..7) {
   val theta=i*kotlin.math.PI.toFloat()*0.25f
   val a=kotlin.math.cos(theta)
   val b=kotlin.math.sin(theta)
   line(f,cx+a*size*0.325f,cy+b*size*0.325f,cx+a*size*0.43f,cy+b*size*0.43f,stroke,ink)
  }
 }

 fun check(f:ClickGuiFrame,x:Float,y:Float,size:Float,ink:Int) {
  val w=size*0.14f
  line(f,x+size*0.12f,y+size*0.52f,x+size*0.4f,y+size*0.79f,w,ink)
  line(f,x+size*0.4f,y+size*0.79f,x+size*0.9f,y+size*0.2f,w,ink)
 }

 fun cycle(f:ClickGuiFrame,x:Float,y:Float,size:Float,ink:Int) {
  val w=size*0.14f
  val a=x+size*0.22f
  val b=x+size*0.5f
  val c=x+size*0.78f
  line(f,a,y+size*0.36f,b,y+size*0.08f,w,ink)
  line(f,b,y+size*0.08f,c,y+size*0.36f,w,ink)
  line(f,a,y+size*0.64f,b,y+size*0.92f,w,ink)
  line(f,b,y+size*0.92f,c,y+size*0.64f,w,ink)
 }

 fun search(f:ClickGuiFrame,x:Float,y:Float,ink:Int,size:Float=9f) {
  val k=size/9f
  val d=6.6f*k
  f.stroke(PanelRect(x,y,d,d),d*0.5f,1.05f*k,ink)
  line(f,x+5.45f*k,y+5.45f*k,x+8.45f*k,y+8.45f*k,1.1f*k,ink)
 }

 fun clearSearch(f:ClickGuiFrame,x:Float,y:Float,s:Float,c:Int) {
  f.fill(PanelRect(x,y,s,s),s*0.5f,c)
  cross(f,x+s*0.32f,y+s*0.32f,s*0.36f,s*0.115f,f.colors.clearCross)
 }

 fun close(f:ClickGuiFrame,x:Float,y:Float,ink:Int)=cross(f,x,y,5f,0.95f,ink)

 private fun cross(f:ClickGuiFrame,x:Float,y:Float,s:Float,w:Float,c:Int) {
  line(f,x,y,x+s,y+s,w,c);line(f,x+s,y,x,y+s,w,c)
 }

 fun windowMark(f:ClickGuiFrame,x:Float,y:Float,s:Float,kind:ClickTarget,c:Int,zoomed:Boolean=false) {
  val w=s*0.16f
  when (kind) {
   ClickTarget.Close -> cross(f,x,y,s,w,c)
   ClickTarget.Minimize -> f.fill(PanelRect(x,y+(s-w)*0.5f,s,w),w*0.5f,c)
   ClickTarget.Zoom -> {
    val a=s*0.45f
    val q=a/4f
    for (i in 0..3) {
     val d=a-(i+0.5f)*q
     val t=q+0.015f
     val z=i*q
     if (zoomed) {
      f.fill(PanelRect(x+s-a,y+a-q-z,d,t),0f,c)
      f.fill(PanelRect(x+a-d,y+s-a+z,d,t),0f,c)
     } else {
      f.fill(PanelRect(x+s-d,y+z,d,t),0f,c)
      f.fill(PanelRect(x,y+s-q-z,d,t),0f,c)
     }
    }
   }
   else -> {}
  }
 }

 fun chevron(f:ClickGuiFrame,x:Float,y:Float,s:Float,forward:Boolean,ink:Int) {
  val a=x+if (forward) s*0.28f else s*0.72f
  val b=x+if (forward) s*0.72f else s*0.28f
  val w=s*0.135f
  line(f,a,y+s*0.08f,b,y+s*0.5f,w,ink)
  line(f,b,y+s*0.5f,a,y+s*0.92f,w,ink)
 }

 fun toggle(f:ClickGuiFrame,x:Float,y:Float,w:Float,h:Float,t:Float,hot:Float,ink:Int) {
  val u=t.coerceIn(0f,1f)
  val v=hot.coerceIn(0f,1f)
  val alpha=(ink ushr 24)/255f
  val off=blend(f.colors.toggleOff,f.colors.toggleOffHot,v)
  val active=blend(ink or 0xff000000.toInt(),0xffe6f0ff.toInt(),v*0.06f)
  f.fill(PanelRect(x,y,w,h),h*0.5f,opacity(blend(off,active,u),alpha))
  val pad=h*0.084f
  val d=h-2f*pad
  val maxLength=w-2f*pad
  if (d<=0f || maxLength<=0f) return
  val length=(w*0.58f).coerceIn(min(d,maxLength),maxLength)
  val thumb=PanelRect(x+pad+(w-2f*pad-length)*u,y+pad,length,d)
  f.shadow(thumb,d*0.5f,h*0.055f,opacity(0x35000000,alpha))
  f.fill(thumb,d*0.5f,opacity(0xfffdfdfe.toInt(),alpha))
 }

 private fun line(f:ClickGuiFrame,x:Float,y:Float,ex:Float,ey:Float,thick:Float,ink:Int) {
  val n=ceil(max(abs(ex-x),abs(ey-y))/max(thick*0.4f,0.2f)).toInt().coerceAtLeast(1)
  for (i in 0..n) {
   val a=i.toFloat()/n
   f.fill(PanelRect(x+(ex-x)*a-thick/2f,y+(ey-y)*a-thick/2f,thick,thick),thick/2f,ink)
  }
 }
}
