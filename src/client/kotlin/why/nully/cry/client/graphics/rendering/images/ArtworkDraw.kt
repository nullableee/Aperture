package why.nully.cry.client.graphics.rendering.images

import why.nully.cry.client.appkit.activity.media.MediaArtwork
import java.nio.ByteBuffer

internal data class ArtworkDraw(val image:MediaArtwork,val x:Float,val y:Float,val width:Float,val height:Float,val radius:Float,val alpha:Float) {
 val crop:FloatArray
  get() {
   val sx=(width.toDouble()*image.height/(height.toDouble()*image.width)).coerceAtMost(1.0).toFloat()
   val sy=(height.toDouble()*image.width/(width.toDouble()*image.height)).coerceAtMost(1.0).toFloat()
   return floatArrayOf((1f-sx)*0.5f,(1f-sy)*0.5f,(1f+sx)*0.5f,(1f+sy)*0.5f)
  }

 companion object {
  const val maxDimension=512
  fun valid(image:MediaArtwork):Boolean=image.id.isNotBlank() && image.id.length<=256 &&
   image.width in 1..maxDimension && image.height in 1..maxDimension &&
   image.rgba.size==image.width*image.height*4

  fun create(image:MediaArtwork,x:Float,y:Float,width:Float,height:Float,radius:Float,alpha:Float):ArtworkDraw? {
   if (!valid(image) || width<=0f || height<=0f || alpha<=0f || !listOf(x,y,width,height,radius,alpha,x+width,y+height).all(Float::isFinite)) return null
   return ArtworkDraw(image,x,y,width,height,radius.coerceIn(0f,minOf(width,height)*0.5f),alpha.coerceAtMost(1f))
  }

  fun premultiply(rgba:ByteArray,target:ByteBuffer) {
   require(rgba.size%4==0 && target.remaining()>=rgba.size)
   for (i in rgba.indices step 4) {
    val a=rgba[i+3].toInt() and 255
    for (j in 0..2) target.put((((rgba[i+j].toInt() and 255)*a+127)/255).toByte())
    target.put(rgba[i+3])
   }
  }
 }
}
