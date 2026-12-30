package why.nully.cry.client.graphics.rendering.world

import kotlin.math.*

internal data class PlanePoint(val x:Double,val y:Double)
internal data class PaintRegion<T>(val outline:List<PlanePoint>,val paint:T)
internal data class PlanarQuad<T>(val a:PlanePoint,val b:PlanePoint,val c:PlanePoint,val d:PlanePoint,val paint:T)

/**
 * Partition coplanar outlines by horizontal bands. The topmost covering region owns each cell.
 * Adjacent bands with identical boundary edges and paint are coalesced into one trapezoid.
 * Shared boundaries stay collinear and interiors disjoint, regardless of quad sorting order.
 */
internal object PlanarMesh {
 private const val EPS=1e-10

 private data class Edge(val a:PlanePoint,val b:PlanePoint,val layer:Int,val id:Int) {
  val low=min(a.y,b.y)
  val high=max(a.y,b.y)
  fun x(y:Double)=when(y) {
   a.y -> a.x
   b.y -> b.x
   else -> a.x+(b.x-a.x)*(y-a.y)/(b.y-a.y)
  }
 }

 private data class Crossing(val mid:Double,val edge:Edge)
 private data class SpanKey(val owner:Int,val left:Int,val right:Int)
 private class Span(val owner:Int,val left:Edge,val right:Edge,val bottom:Double,var top:Double)

 fun <T> compose(regions:List<PaintRegion<T>>):List<PlanarQuad<T>> {
  if (regions.isEmpty()) return emptyList()
  val levels=ArrayList<Double>()
  val edges=ArrayList<Edge>()
  for((layer,region) in regions.withIndex()) {
   val polygon=region.outline
   require(polygon.size>=3 && polygon.all { it.x.isFinite() && it.y.isFinite() })
   for(i in polygon.indices) {
    val a=polygon[i];val b=polygon[(i+1)%polygon.size]
    levels+=a.y
    if (abs(a.y-b.y)>EPS) edges+=Edge(a,b,layer,edges.size)
   }
  }
  // Also cut at crossing edges so their order is constant inside each band.
  for(i in edges.indices) for(j in i+1 until edges.size) {
   val a=edges[i];val b=edges[j]
   val from=max(a.low,b.low);val to=min(a.high,b.high)
   if (to-from<=EPS) continue
   val atFrom=a.x(from)-b.x(from)
   val atTo=a.x(to)-b.x(to)
   if (atFrom*atTo<0.0 && abs(atFrom-atTo)>EPS) {
    levels+=from+(to-from)*atFrom/(atFrom-atTo)
   }
  }
  val ys=ArrayList<Double>()
  for(y in levels.sorted()) if (ys.isEmpty() || y-ys.last()>EPS) ys+=y
  val spans=ArrayList<Span>()
  var previous=emptyMap<SpanKey,Span>()
  for(i in 0 until ys.lastIndex) {
   val bottom=ys[i];val top=ys[i+1];val mid=(bottom+top)*.5
   val crossings=edges.asSequence().filter { mid>it.low && mid<it.high }
    .map { Crossing(it.x(mid),it) }.sortedBy { it.mid }.toList()
   val inside=BooleanArray(regions.size)
   val current=HashMap<SpanKey,Span>()
   for(j in 0 until crossings.lastIndex) {
    val left=crossings[j];val right=crossings[j+1]
    inside[left.edge.layer]=!inside[left.edge.layer]
    if (right.mid-left.mid<=EPS) continue
    val owner=inside.indexOfLast { it }
    if (owner<0) continue
    // Reuse a span only while both exact contours and its paint remain unchanged.
    // Unrelated icon vertices then cannot subdivide the rest of the panel.
    val key=SpanKey(owner,left.edge.id,right.edge.id)
    val span=previous[key]?.also { it.top=top } ?: Span(owner,left.edge,right.edge,bottom,top).also { spans+=it }
    current[key]=span
   }
   previous=current
  }
  return spans.map { s ->
   // A contour crossing can coincide at an endpoint. Clamp minute round-off there only.
   val lb=min(s.left.x(s.bottom),s.right.x(s.bottom));val rb=max(s.left.x(s.bottom),s.right.x(s.bottom))
   val lt=min(s.left.x(s.top),s.right.x(s.top));val rt=max(s.left.x(s.top),s.right.x(s.top))
   PlanarQuad(PlanePoint(lb,s.bottom),PlanePoint(rb,s.bottom),PlanePoint(rt,s.top),PlanePoint(lt,s.top),regions[s.owner].paint)
  }
 }

 /** Composite straight ARGB foreground over straight ARGB background, once in premultiplied space. */
 fun over(foreground:Int,background:Int):Int {
  val f=(foreground ushr 24)/255.0
  val b=(background ushr 24)/255.0
  val a=f+b*(1-f)
  if (a<=0.0) return 0
  fun channel(shift:Int)=
   ((((foreground ushr shift and 255)*f+(background ushr shift and 255)*b*(1-f))/a).roundToInt().coerceIn(0,255) shl shift)
  return ((a*255).roundToInt().coerceIn(0,255) shl 24) or channel(16) or channel(8) or channel(0)
 }
}
