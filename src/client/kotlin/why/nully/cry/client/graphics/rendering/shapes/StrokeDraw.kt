package why.nully.cry.client.graphics.rendering.shapes

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class StrokeDraw(
 val x:Float,val y:Float,val width:Float,val height:Float,
 val ax:Float,val ay:Float,val bx:Float,val by:Float,
 val startX:Float,val startY:Float,val endX:Float,val endY:Float,
 val halfWidth:Float,val kind:Float,val color:Int
) {
 companion object {
  private const val tau=(2.0*PI)
  private fun wrap(angle:Double)=((angle%tau)+tau)%tau

  fun line(x1:Float,y1:Float,x2:Float,y2:Float,width:Float,color:Int):StrokeDraw? {
   if (width<=0f || color ushr 24==0 || !listOf(x1,y1,x2,y2,width).all(Float::isFinite)) return null
   val cap=width.toDouble()*0.5
   val left=minOf(x1,x2).toDouble()-cap;val right=maxOf(x1,x2).toDouble()+cap
   val top=minOf(y1,y2).toDouble()-cap;val bottom=maxOf(y1,y2).toDouble()+cap
   val centerX=(left+right)*0.5;val centerY=(top+bottom)*0.5
   return checked(StrokeDraw(left.toFloat(),top.toFloat(),(right-left).toFloat(),(bottom-top).toFloat(),
    (x1-centerX).toFloat(),(y1-centerY).toFloat(),(x2-centerX).toFloat(),(y2-centerY).toFloat(),0f,0f,0f,0f,cap.toFloat(),0f,color))
  }

  fun arc(cx:Float,cy:Float,radius:Float,width:Float,startAngle:Float,sweep:Float,color:Int):StrokeDraw? {
   if (radius<0f || width<=0f || sweep<=0f || color ushr 24==0 || !listOf(cx,cy,radius,width,startAngle,sweep).all(Float::isFinite)) return null
   val start=wrap(startAngle.toDouble())
   val amount=sweep.toDouble().coerceAtMost(tau)
   val full=sweep>=tau.toFloat()
   val end=start+amount
   val sx=cos(start);val sy=sin(start)
   val ex=cos(end);val ey=sin(end)
   val r=radius.toDouble()
   val cap=width.toDouble()*0.5
   var left=r*minOf(sx,ex);var right=r*maxOf(sx,ex)
   var top=r*minOf(sy,ey);var bottom=r*maxOf(sy,ey)
   fun contains(angle:Double)=full || wrap(angle-start)<=amount
   if (contains(0.0)) right=r
   if (contains(PI*0.5)) bottom=r
   if (contains(PI)) left=-r
   if (contains(PI*1.5)) top=-r
   val midX=(left+right)*0.5;val midY=(top+bottom)*0.5
   val kind=when {
    full -> 3f
    amount<1e-5 -> 4f
    amount<=PI -> 1f
    else -> 2f
   }
   return checked(StrokeDraw((cx+left-cap).toFloat(),(cy+top-cap).toFloat(),(right-left+2*cap).toFloat(),(bottom-top+2*cap).toFloat(),
    (-midX).toFloat(),(-midY).toFloat(),radius,0f,sx.toFloat(),sy.toFloat(),ex.toFloat(),ey.toFloat(),cap.toFloat(),kind,color))
  }

  private fun checked(draw:StrokeDraw):StrokeDraw? {
   val (x,y,w,h)=draw
   return draw.takeIf { w>0f && h>0f && listOf(x,y,w,h,x+w,y+h,it.ax,it.ay,it.bx,it.by,it.startX,it.startY,it.endX,it.endY,it.halfWidth).all(Float::isFinite) }
  }
 }
}
