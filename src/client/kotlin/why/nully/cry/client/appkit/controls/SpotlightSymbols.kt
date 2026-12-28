package why.nully.cry.client.appkit.controls

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.appkit.views.ClickGuiFrame
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

internal object SpotlightSymbols {
 fun draw(f:ClickGuiFrame,x:Float,y:Float,s:Float,id:String,color:Int) {
  val k=s/12f
  fun box(a:Float,b:Float,w:Float,h:Float,r:Float=0.6f)=f.fill(PanelRect(x+a*k,y+b*k,w*k,h*k),r*k,color)
  fun ring(a:Float,b:Float,w:Float,h:Float,r:Float,weight:Float=1.05f)=f.stroke(PanelRect(x+a*k,y+b*k,w*k,h*k),r*k,weight*k,color)
  fun path(a:Float,b:Float,c:Float,d:Float,weight:Float=1.05f) {
   val n=ceil(max(abs(c-a),abs(d-b))/max(weight*0.4f,0.2f)).toInt().coerceAtLeast(1)
   for (i in 0..n) {
    val t=i.toFloat()/n
    box(a+(c-a)*t-weight*0.5f,b+(d-b)*t-weight*0.5f,weight,weight,weight*0.5f)
   }
  }
  when (id.lowercase()) {
   "more" -> {
    ring(0.9f,0.9f,10.2f,10.2f,5.1f,0.95f)
    for (i in 0..2) box(3.2f+i*2.15f,5.3f,1.3f,1.3f,0.65f)
   }
   "search" -> ClickSymbols.search(f,x,y,color,s)
   "modules","module","grid","apps" -> for (i in 0..3) ring(0.65f+i%2*6f,0.65f+i/2*6f,4.7f,4.7f,1.35f)
   "settings","gear","sliders" -> ClickSymbols.gear(f,x,y,s,color)
   "actions","action","shortcuts","shortcut","bolt","lightning" -> {
    path(6f,0.9f,10.9f,3.8f);path(10.9f,3.8f,6f,6.65f);path(6f,6.65f,1.1f,3.8f);path(1.1f,3.8f,6f,0.9f)
    path(1.1f,7.15f,6f,10.05f);path(6f,10.05f,10.9f,7.15f)
    path(6f,6.65f,6f,7.55f,0.7f)
   }
   "history","recent","clock","time","stopwatch","timer" -> {
    ring(1.1f,1.1f,9.8f,9.8f,4.9f);path(6f,3.15f,6f,6.2f);path(6f,6.2f,8.35f,7.7f)
    if (id=="timer" || id=="stopwatch") box(4.5f,0f,3f,1.0f)
   }
   "calculator","calculate","math","calc" -> {
    ring(1.6f,0.4f,8.8f,11.2f,1.8f)
    box(3.1f,2f,5.8f,1.7f)
    for (i in 0..5) box(3.4f+(i%2)*3.2f,5f+(i/2)*1.95f,1.35f,1.35f,0.45f)
   }
   "convert","conversion","units" -> {
    path(1.1f,3.2f,10.7f,3.2f);path(8.15f,0.9f,10.7f,3.2f);path(10.7f,3.2f,8.15f,5.5f)
    path(10.7f,8.8f,1.1f,8.8f);path(3.65f,6.5f,1.1f,8.8f);path(1.1f,8.8f,3.65f,11.1f)
   }
   "clipboard","copy","document" -> {
    ring(2.4f,2.1f,7.7f,9.2f,1.4f);ring(4.2f,0.4f,4.2f,2.65f,0.9f)
    box(4.05f,5.2f,4.1f,0.75f);box(4.05f,7.45f,3.1f,0.75f)
   }
   else -> ClickSymbols.section(f,x,y,null,color,s)
  }
 }
}
