package why.nully.cry.client.graphics.rendering.shapes

data class ShapeDraw(
 val x: Float,val y: Float,val width: Float,val height: Float,
 val radius: Float=0f,val power: Float=2f,
 val topLeft: Int=-1,val topRight: Int=topLeft,
 val bottomRight: Int=topRight,val bottomLeft: Int=topLeft,
 val strokeWidth: Float=0f,val strokeColor: Int=0,val shadowSigma: Float=0f
) {
 internal val sigma:Float get()=if (shadowSigma.isFinite()) shadowSigma.coerceIn(0f,128f) else 0f
 internal val shadowExtent:Float get()=3.5f*sigma
}
