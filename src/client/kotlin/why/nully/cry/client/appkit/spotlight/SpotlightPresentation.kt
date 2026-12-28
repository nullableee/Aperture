package why.nully.cry.client.appkit.spotlight

import why.nully.cry.client.graphics.animation.MotionEase
import why.nully.cry.client.graphics.animation.UiMotion

internal class SpotlightPresentation(opening:Boolean,now:Long=System.nanoTime()) {
 private var phase=if (opening) 0L else duration
 private var last=now
 var opening=opening
  private set
 val visibility get()=MotionEase.inOutCubic.sample(phase.toFloat()/duration)
 val settled get()=phase==if (opening) duration else 0L

 fun advance(now:Long=System.nanoTime(),reduced:Boolean=UiMotion.reduced):Boolean {
  val elapsed=(now-last).coerceIn(0L,duration)
  if (now>=last) last=now
  if (reduced) phase=if (opening) duration else 0L
  else phase=(phase+if (opening) elapsed else -elapsed).coerceIn(0L,duration)
  return settled
 }

 fun reverse(now:Long=System.nanoTime()) {
  advance(now)
  opening=!opening
 }

 companion object {
  const val duration=190_000_000L
 }
}
