package why.nully.cry.client.graphics.animation

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

internal class GlassTilt {
 private var since=0L
 private var tracking=false
 private var camera=false
 private var lastYaw=0.0
 private var lastPitch=0.0
 private val horizontal=Axis()
 private val vertical=Axis()

 val x:Float get()=horizontal.value.toFloat()
 val y:Float get()=vertical.value.toFloat()

 fun reset() {
  tracking=false
  horizontal.reset()
  vertical.reset()
 }

 fun sample(now:Long,grabbed:Boolean,a:Double,b:Double) {
  if (!a.isFinite() || !b.isFinite()) { reset();return }
  val elapsed=now-since
  if (!tracking || grabbed!=camera || elapsed<0L || elapsed>250_000_000L) {
   reset()
   tracking=true
   camera=grabbed
   since=now
   lastYaw=a
   lastPitch=b
   return
  }
  if (elapsed==0L) return
  since=now
  val dt=elapsed*1e-9
  var tx=a
  var ty=b
  if (grabbed) {
   val yaw=Math.IEEEremainder(a-lastYaw,360.0)
   val pitch=b-lastPitch
   lastYaw=a
   lastPitch=b
   if (abs(yaw)>75.0 || abs(pitch)>55.0) { horizontal.reset();vertical.reset();return }
   tx=-yaw/(145.0*dt)
   ty=-pitch/(110.0*dt)
  }
  tx=tx.coerceIn(-1.0,1.0)
  ty=ty.coerceIn(-1.0,1.0)
  val norm=sqrt(tx*tx+ty*ty).coerceAtLeast(1.0)
  val rate=if (grabbed) 19.0 else 15.0
  val decay=exp(-rate*dt)
  horizontal.step(tx/norm,rate,dt,decay)
  vertical.step(ty/norm,rate,dt,decay)
 }

 private class Axis {
  var value=0.0
   private set
  private var speed=0.0

  fun reset() { value=0.0;speed=0.0 }

  fun step(target:Double,rate:Double,dt:Double,decay:Double) {
   val offset=value-target
   val impulse=(speed+rate*offset)*dt
   value=target+(offset+impulse)*decay
   speed=(speed-rate*impulse)*decay
  }
 }
}
