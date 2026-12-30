package why.nully.cry.client.graphics.rendering

import java.util.Collections
import net.minecraft.world.phys.Vec3
import kotlin.math.sqrt

internal data class Vertex3D(val x:Float,val y:Float,val z:Float)
internal data class Line3D(val a:Vertex3D,val b:Vertex3D,val direction:Vertex3D,val color:Int,val width:Float)
internal data class Quad3D(val a:Vertex3D,val b:Vertex3D,val c:Vertex3D,val d:Vertex3D,val colorA:Int,val colorB:Int,val colorC:Int,val colorD:Int)
internal class Frame3D(val lines:List<Line3D>,val quads:List<Quad3D>)

/** One extraction callback only. Positions are absolute world coordinates; colors are ARGB. */
class Render3D private constructor(val camera:Vec3) {
 private val owner=Thread.currentThread()
 private var open=true
 private var count=0
 private var lines:ArrayList<Line3D>?=null
 private var quads:ArrayList<Quad3D>?=null

 private fun active(color:Int):Boolean {
  check(Thread.currentThread()===owner && open) { "Render3D is only valid during frame extraction" }
  return count<MAX_PRIMITIVES && color ushr 24!=0
 }

 private fun relative(p:Vec3):Vertex3D? {
  val x=(p.x-camera.x).toFloat()
  val y=(p.y-camera.y).toFloat()
  val z=(p.z-camera.z).toFloat()
  return if (x.isFinite() && y.isFinite() && z.isFinite()) Vertex3D(x,y,z) else null
 }

 /** A depth-tested segment; width uses vanilla screen-space line units. Returns false if not queued. */
 fun line(from:Vec3,to:Vec3,color:Int,width:Float=1f):Boolean {
  if (!active(color) || !width.isFinite() || width<=0f) return false
  val a=relative(from) ?: return false
  val b=relative(to) ?: return false
  val dx=b.x.toDouble()-a.x
  val dy=b.y.toDouble()-a.y
  val dz=b.z.toDouble()-a.z
  val len=sqrt(dx*dx+dy*dy+dz*dz)
  if (len==0.0) return false
  val normal=Vertex3D((dx/len).toFloat(),(dy/len).toFloat(),(dz/len).toFloat())
  (lines ?: ArrayList<Line3D>().also { lines=it }).add(Line3D(a,b,normal,color,width))
  count++
  return true
 }

 /** Four coplanar corners in perimeter order; straight-alpha ARGB, depth-tested against the world. */
 fun quad(p0:Vec3,p1:Vec3,p2:Vec3,p3:Vec3,color:Int):Boolean=
  gradientQuad(p0,p1,p2,p3,color,color,color,color)

 /** A planar quad with per-vertex straight-alpha colors. Repeat the last corner for a triangle. */
 fun gradientQuad(p0:Vec3,p1:Vec3,p2:Vec3,p3:Vec3,c0:Int,c1:Int,c2:Int,c3:Int):Boolean {
  if (!active(c0 or c1 or c2 or c3)) return false
  val a=relative(p0) ?: return false
  val b=relative(p1) ?: return false
  val c=relative(p2) ?: return false
  val d=relative(p3) ?: return false
  (quads ?: ArrayList<Quad3D>().also { quads=it }).add(Quad3D(a,b,c,d,c0,c1,c2,c3))
  count++
  return true
 }

 companion object {
  const val MAX_PRIMITIVES=16_384

  // Transfer ownership only after all listeners return. Retaining a canvas cannot mutate the published frame.
  @JvmName("extract")
  internal fun extract(camera:Vec3,record:(Render3D)->Unit):Frame3D? {
   val canvas=Render3D(camera)
   try { record(canvas) } finally { canvas.open=false }
   if (canvas.count==0) return null
   return Frame3D(canvas.lines?.let { Collections.unmodifiableList(it) }.orEmpty(),
    canvas.quads?.let { Collections.unmodifiableList(it) }.orEmpty())
  }
 }
}
