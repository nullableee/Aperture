package why.nully.cry.client.appkit.spotlight

import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.MotionSpringStyle
import why.nully.cry.client.graphics.animation.UiMotion

internal class SpotlightPresentation(opening:Boolean,now:Long=System.nanoTime()) {
 private val spring=MotionSpring.preset(if (opening) 0f else 1f,MotionSpringStyle.snappy,0.22f,0.0015f,0.06f)
 private var last=now
 var opening=opening
  private set
 val visibility get()=spring.progress
 val scaleProgress get()=spring.value
 val speed get()=spring.speed
 val settled get()=spring.settled && spring.value==if (opening) 1f else 0f

 fun advance(now:Long=System.nanoTime(),reduced:Boolean=UiMotion.reduced):Boolean {
  val elapsed=(now-last).coerceIn(0L,1_000_000_000L)
  if (now>=last) last=now
  val target=if (opening) 1f else 0f
  spring.step(target,(elapsed*1e-9).toFloat(),reduced)
  if (!opening && spring.value<=0f) spring.snap(0f)
  return settled
 }

 fun reverse(now:Long=System.nanoTime()) {
  advance(now)
  opening=!opening
 }
}
