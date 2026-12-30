package why.nully.cry.client.appkit.activity

import why.nully.cry.client.appkit.activity.media.MediaArtwork
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object ScreenshotThumbnail {
 private const val side=256

 // Samples only a bounded thumbnail from the existing vanilla image.
 fun sample(id:String,width:Int,height:Int,pixel:(Int,Int)->Int):MediaArtwork? {
  if (width<=0 || height<=0) return null
  val scale=min(1.0,side.toDouble()/max(width,height))
  val w=(width*scale).roundToInt().coerceIn(1,side)
  val h=(height*scale).roundToInt().coerceIn(1,side)
  val rgba=ByteArray(w*h*4)
  var pos=0
  for (y in 0 until h) for (x in 0 until w) {
   val sx=((2L*x+1L)*width/(2L*w)).toInt().coerceIn(0,width-1)
   val sy=((2L*y+1L)*height/(2L*h)).toInt().coerceIn(0,height-1)
   val argb=pixel(sx,sy)
   rgba[pos++]=(argb ushr 16).toByte()
   rgba[pos++]=(argb ushr 8).toByte()
   rgba[pos++]=argb.toByte()
   rgba[pos++]=(argb ushr 24).toByte()
  }
  return MediaArtwork(id,w,h,rgba)
 }
}

internal class ScreenshotPreviewBuffer {
 data class Ticket(val sequence:Long,val requestedAt:Long)
 private data class Saved(val image:MediaArtwork,val observedAt:Long)
 private var sequence=0L
 private var saved:Saved?=null

 @Synchronized fun request(now:Long)=Ticket(++sequence,now)

 @Synchronized fun accepts(ticket:Ticket,now:Long)=
  ticket.sequence==sequence && now-ticket.requestedAt in 0L until 10_000_000_000L

 @Synchronized fun publish(ticket:Ticket,image:MediaArtwork,now:Long) {
  if (accepts(ticket,now)) saved=Saved(image,now)
 }

 @Synchronized fun current(now:Long):MediaArtwork? {
  val frame=saved ?: return null
  val age=now-frame.observedAt
  if (age<0L) return null
  if (age>=2_500_000_000L) { saved=null;return null }
  return frame.image
 }

 @Synchronized fun clear() { ++sequence;saved=null }
}
