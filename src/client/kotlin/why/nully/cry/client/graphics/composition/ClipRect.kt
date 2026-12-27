package why.nully.cry.client.graphics.composition

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class PixelClip(val x:Int,val y:Int,val width:Int,val height:Int)

data class ClipRect(val left:Float,val top:Float,val right:Float,val bottom:Float) {
 val empty:Boolean get()=right<=left || bottom<=top

 fun intersect(other:ClipRect)=ClipRect(max(left,other.left),max(top,other.top),min(right,other.right),min(bottom,other.bottom))

 fun pixels(targetWidth:Int,targetHeight:Int,guiWidth:Float,guiHeight:Float):PixelClip {
  if (empty || targetWidth<=0 || targetHeight<=0 || guiWidth<=0f || guiHeight<=0f) return PixelClip(0,0,0,0)
  val sx=targetWidth.toDouble()/guiWidth
  val sy=targetHeight.toDouble()/guiHeight
  val x=floor(left*sx).toInt().coerceIn(0,targetWidth)
  val y=floor(top*sy).toInt().coerceIn(0,targetHeight)
  val endX=ceil(right*sx).toInt().coerceIn(x,targetWidth)
  val endY=ceil(bottom*sy).toInt().coerceIn(y,targetHeight)
  return PixelClip(x,y,endX-x,endY-y)
 }
}
