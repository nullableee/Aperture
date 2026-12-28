package why.nully.cry.client.graphics.rendering.shapes

internal data class LiquidDraw(val centerX:Float,val y:Float,val width:Float,val height:Float,val amount:Float,val skew:Float,
 val top:Int,val bottom:Int,val rim:Int,val opacity:Float=1f) {
 val morph:Float get()=amount*(2f-amount)
 val radius:Float get()=minOf(width,height)*0.5f
 val gap:Float get()=minOf(width*0.54f,radius*1.52f)*morph
 val extentX:Float get()=width*0.5f+gap+radius*0.12f*morph
 val extentY:Float get()=height*0.5f+radius*0.12f*morph
}
