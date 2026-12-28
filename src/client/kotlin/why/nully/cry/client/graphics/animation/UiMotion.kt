package why.nully.cry.client.graphics.animation

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

object UiMotion {
 @Volatile var reduced=java.lang.Boolean.getBoolean("aperture.reduceMotion")
}

class MotionClock {
 private var last=0L
 private var running=false

 fun tick(now:Long=System.nanoTime()):Float {
  val delta=if (running) now-last else 0L
  last=now
  running=true
  return (delta.coerceAtLeast(0L)*1e-9).toFloat()
 }

 fun reset() { running=false }
}

class MotionCaretBlink {
 private var epoch=0L
 private var last=0L
 private var focused=false

 fun sample(now:Long,active:Boolean,changed:Boolean=false,reduced:Boolean=UiMotion.reduced):Float {
  if (!active) {
   focused=false
   return 0f
  }
  if (!focused || changed || now<last) epoch=now
  focused=true
  last=now
  if (reduced) return 1f
  val t=(now-epoch).coerceAtLeast(0L)%1_120_000_000L
  return when {
   t<380_000_000L -> 1f
   t<580_000_000L -> 1f-smooth((t-380_000_000L)/200_000_000f)
   t<720_000_000L -> 0f
   t<920_000_000L -> smooth((t-720_000_000L)/200_000_000f)
   else -> 1f
  }
 }

 private fun smooth(t:Float)=t*t*(3f-2f*t)
}

enum class MotionSpringStyle(val bounce:Float) {
 smooth(0f),snappy(0.25f),bouncy(0.38f)
}

class MotionSpring @JvmOverloads constructor(initial:Float=0f,response:Float=0.25f,damping:Float=1f,
 private val settleDistance:Float=1e-5f,private val settleSpeed:Float=1e-5f) {
 init {
  require(initial.isFinite() && response.isFinite() && response>0f)
  require(damping.isFinite() && damping>0f)
  require(settleDistance.isFinite() && settleDistance>0f && settleSpeed.isFinite() && settleSpeed>0f)
 }

 private val rate=2.0*PI/response
 private val loss=rate*damping
 private val frequency=rate*sqrt(abs(1.0-damping.toDouble()*damping))
 private val overdamped=damping>1f
 private var position=initial.toDouble()
 private var velocity=0.0
 val value:Float get()=position.toFloat()
 val speed:Float get()=velocity.toFloat()
 val progress:Float get()=value.coerceIn(0f,1f)
 var settled=true
  private set

 fun snap(target:Float):Float {
  require(target.isFinite())
  position=target.toDouble()
  velocity=0.0
  settled=true
  return target
 }

 fun step(target:Float,dt:Float,reduced:Boolean=UiMotion.reduced):Float {
  require(target.isFinite() && dt.isFinite() && dt>=0f)
  val offset=position-target
  if (reduced || offset==0.0 && velocity==0.0) return snap(target)
  settled=false
  if (dt==0f) return value
  val time=dt.toDouble()
  if (overdamped) {
   val slow=-rate*rate/(loss+frequency)
   val fast=-(loss+frequency)
   val first=(velocity-fast*offset)/(slow-fast)
   val second=offset-first
   val x=first*exp(slow*time)
   val y=second*exp(fast*time)
   position=target+x+y
   velocity=slow*x+fast*y
  } else {
   val decay=exp(-loss*time)
   val c=if (frequency==0.0) 1.0 else cos(frequency*time)
   val s=if (frequency==0.0) time else sin(frequency*time)/frequency
   position=target+decay*(offset*c+(velocity+loss*offset)*s)
   velocity=decay*(velocity*c-(loss*velocity+rate*rate*offset)*s)
  }
  if (abs(position-target)<settleDistance && abs(velocity)<settleSpeed) return snap(target)
  return value
 }

 companion object {
  fun withDuration(initial:Float,duration:Float=0.25f,bounce:Float=0f,settleDistance:Float=1e-5f,settleSpeed:Float=1e-5f):MotionSpring {
   require(bounce.isFinite() && bounce>=-1f && bounce<0.9f)
   return MotionSpring(initial,duration,1f-bounce,settleDistance,settleSpeed)
  }

  fun preset(initial:Float,style:MotionSpringStyle,duration:Float=0.25f,settleDistance:Float=1e-5f,settleSpeed:Float=1e-5f)=
   withDuration(initial,duration,style.bounce,settleDistance,settleSpeed)
 }
}

enum class MotionEase {
 linear,outCubic,inOutCubic,outQuint,inOutQuint;

 fun sample(fraction:Float):Float {
  val t=fraction.coerceIn(0f,1f)
  if (this==linear) return t
  val both=this==inOutCubic || this==inOutQuint
  val first=both && t<0.5f
  val u=if (first) 2f*t else if (both) 2f*(1f-t) else 1f-t
  val square=u*u
  val power=if (this==outQuint || this==inOutQuint) square*square*u else square*u
  return if (first) 0.5f*power else if (both) 1f-0.5f*power else 1f-power
 }
}

class MotionTween(initial:Float=0f,private val duration:Float=0.18f,private val ease:MotionEase=MotionEase.outCubic) {
 init { require(initial.isFinite() && duration.isFinite() && duration>=0f) }

 private var origin=initial
 private var goal=initial
 private var elapsed=duration.toDouble()
 var value=initial
  private set
 val progress:Float get()=value.coerceIn(0f,1f)
 val settled:Boolean get()=elapsed>=duration

 fun snap(target:Float):Float {
  require(target.isFinite())
  origin=target
  goal=target
  elapsed=duration.toDouble()
  value=target
  return value
 }

 fun step(target:Float,dt:Float,reduced:Boolean=UiMotion.reduced):Float {
  require(target.isFinite() && dt.isFinite() && dt>=0f)
  if (reduced || duration==0f) return snap(target)
  if (goal!=target) {
   origin=value
   goal=target
   elapsed=0.0
  }
  if (settled) return value
  elapsed+=dt
  if (settled) return snap(target)
  value=origin+(goal-origin)*ease.sample((elapsed/duration).toFloat())
  return value
 }
}
