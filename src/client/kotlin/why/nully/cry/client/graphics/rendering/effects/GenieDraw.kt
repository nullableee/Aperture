package why.nully.cry.client.graphics.rendering.effects

data class GenieIsland(val x:Float,val y:Float,val width:Float,val height:Float,val radius:Float,val power:Float=2f)

internal data class GenieDraw(val x:Float,val y:Float,val width:Float,val height:Float,val radius:Float,val power:Float,
 val targetX:Float,val targetY:Float,val targetWidth:Float,val targetHeight:Float,val progress:Float,
 val shadowSigma:Float,val shadowOffset:Float,val shadowColor:Int,val islands:List<GenieIsland>)
