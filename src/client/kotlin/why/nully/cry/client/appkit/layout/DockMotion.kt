package why.nully.cry.client.appkit.layout

import why.nully.cry.client.graphics.animation.UiMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.tanh

internal class DockMotion {
 private class Track {
  var position=0.0
   private set
  private var velocity=0.0

  fun snap(target:Float):Float {
   position=target.toDouble()
   velocity=0.0
   return target
  }

  fun step(target:Float,limit:Float,response:Float,dt:Float):Float {
   if (UiMotion.reduced) return snap(target)
   if (dt<=0f) return position.toFloat()
   val omega=2.0*PI/response
   val elapsed=dt.toDouble()
   val displacement=position-target
   val tangent=velocity+omega*displacement
   val decay=exp(-omega*elapsed)
   position=target+decay*(displacement+tangent*elapsed)
   velocity=decay*(velocity-omega*tangent*elapsed)
   if (position<0.0) { position=0.0;velocity=maxOf(velocity,0.0) }
   if (position>limit) { position=limit.toDouble();velocity=minOf(velocity,0.0) }
   if (abs(position-target)<1e-5 && abs(velocity)<1e-5) return snap(target)
   return position.toFloat()
  }
 }

 private val lead=Track()
 private val trail=Track()
 private var ready=false

 data class Pose(val center:Float,val deformation:Float)

 @JvmOverloads fun step(index:Int,count:Int,pitch:Float,height:Float,dt:Float,drag:Float?=null):Pose {
  val limit=(count-1).coerceAtLeast(0).toFloat()
  val selected=index.toFloat().coerceIn(0f,limit)
  val pointer=drag?.takeIf { it.isFinite() }?.coerceIn(0f,limit)
  val target=pointer ?: selected
  if (!ready) {
   lead.snap(selected)
   trail.snap(selected)
   ready=true
  }
  val a=lead.step(target,limit,if (pointer!=null) 0.095f else 0.24f,dt)
  val b=trail.step(target,limit,if (pointer!=null) 0.27f else 0.43f,dt)
  val center=(a*0.78f+b*0.22f).coerceIn(0f,limit)
  val lag=(a-b)*pitch/maxOf(height*0.36f,0.001f)
  return Pose(center,tanh(lag))
 }
}
