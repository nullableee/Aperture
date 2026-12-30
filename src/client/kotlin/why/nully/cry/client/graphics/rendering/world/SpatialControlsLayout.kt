package why.nully.cry.client.graphics.rendering.world

import net.minecraft.world.phys.Vec3
import why.nully.cry.client.graphics.rendering.Render3D
import kotlin.math.*

internal enum class SpatialTile(val x:Double) { island(-.55),appearance(0.0),screenshot(.55) }

internal data class SpatialControlState(
 val island:Boolean,val light:Boolean,val screenshot:Boolean,val islandAvailable:Boolean=true
) {
 fun active(tile:SpatialTile)=when(tile) {
  SpatialTile.island -> island
  SpatialTile.appearance -> light
  SpatialTile.screenshot -> screenshot
 }

 fun available(tile:SpatialTile)=tile==SpatialTile.appearance || islandAvailable
}

internal data class SpatialTileHit(val tile:SpatialTile,val point:Vec3,val distance:Double)

internal object SpatialControlsLayout {
 private const val HALF_W=.245
 private const val HALF_H=.32
 private const val CORNER=.105
 private const val FACE_Z=.037
 const val MAX_REACH=4.0

 fun forward(yaw:Float,pitch:Float):Vec3 {
  val y=Math.toRadians(yaw.toDouble())
  val p=Math.toRadians(pitch.toDouble())
  return Vec3(-sin(y)*cos(p),-sin(p),cos(y)*cos(p))
 }

 /** Intersect the actual rounded tile surfaces, not the surrounding glass or a back face. */
 fun hit(anchor:SpatialGlassAnchor,scale:Double,origin:Vec3,direction:Vec3,reach:Double):SpatialTileHit? {
  if (!scale.isFinite() || scale<=0.0 || !reach.isFinite() || reach<=0.0) return null
  if (!origin.finite() || !direction.finite()) return null
  val length=direction.length()
  if (!length.isFinite() || length<=1e-8) return null
  val ray=direction.scale(1.0/length)
  val denom=ray.dot(anchor.normal)
  if (!denom.isFinite() || denom>=-1e-8) return null
  val plane=anchor.transform(0.0,0.0,FACE_Z*scale)
  val distance=plane.subtract(origin).dot(anchor.normal)/denom
  if (!distance.isFinite() || distance<=1e-6 || distance>min(reach,MAX_REACH)) return null
  val point=origin.add(ray.scale(distance))
  val delta=point.subtract(plane)
  val x=delta.dot(anchor.right)/scale
  val y=delta.dot(anchor.up)/scale
  if (!x.isFinite() || !y.isFinite()) return null
  val tile=SpatialTile.entries.firstOrNull { contains(x-it.x,y) } ?: return null
  return SpatialTileHit(tile,point,distance)
 }

 fun frontFacing(anchor:SpatialGlassAnchor,origin:Vec3)=
  origin.finite() && origin.subtract(anchor.center).dot(anchor.normal)>1e-5

 private fun Vec3.finite()=x.isFinite() && y.isFinite() && z.isFinite()

 private val hitContour=perimeter(0.0,0.0,HALF_W,HALF_H,CORNER)

 private fun contains(x:Double,y:Double):Boolean {
  if (abs(x)>HALF_W || abs(y)>HALF_H) return false
  return hitContour.indices.all { i ->
   val a=hitContour[i];val b=hitContour[(i+1)%hitContour.size]
   (b.x-a.x)*(y-a.y)-(b.y-a.y)*(x-a.x)>=-1e-10
  }
 }

 fun visibleHit(anchor:SpatialGlassAnchor,scale:Double,origin:Vec3,direction:Vec3,reach:Double,
  blocked:(Vec3,Vec3)->Boolean):SpatialTileHit? {
  val hit=hit(anchor,scale,origin,direction,reach) ?: return null
  return hit.takeUnless { blocked(origin,it.point) }
 }

 fun draw(canvas:Render3D,anchor:SpatialGlassAnchor,scale:Double,state:SpatialControlState,hover:SpatialTile?):Boolean {
  val painter=Painter(canvas,anchor,scale)
  for (tile in SpatialTile.entries) {
   val active=state.active(tile)
   val hot=hover==tile && state.available(tile)
   val enabled=state.available(tile)
   val top=when {
    !enabled -> 0x883d4148.toInt()
    active -> if (hot) 0xf0f0f3f6.toInt() else 0xdcd6dde5.toInt()
    hot -> 0xe15d6771.toInt()
    else -> 0xbd414850.toInt()
   }
   val bottom=when {
    !enabled -> 0x88303439.toInt()
    active -> if (hot) 0xe3c6d1dc.toInt() else 0xbfa6b0bd.toInt()
    hot -> 0xc8444d56.toInt()
    else -> 0xab31373e.toInt()
   }
   val edge=if (hot) 0xf4f5f9fc.toInt() else if (active) 0xaaf2f4f6.toInt() else 0x668d969f
   val ink=if (!enabled) 0xff9298a0.toInt() else if (active) 0xff1a2430.toInt() else 0xfff0f2f4.toInt()
   painter.rounded(tile.x,0.0,HALF_W,HALF_H,CORNER,FACE_Z,top,bottom,edge,.008)
   when(tile) {
    SpatialTile.island -> {
     painter.rounded(tile.x,.045,.147,.058,.058,.047,ink)
     // One optical dot makes the capsule recognizable without a label.
     painter.circle(tile.x+.09,.045,.013,.049,if (active) 0xffb5c3d0.toInt() else 0xff454d55.toInt())
    }
    SpatialTile.appearance -> if (state.light) painter.sun(tile.x,.055,ink) else painter.moon(tile.x,.055,ink)
    SpatialTile.screenshot -> painter.camera(tile.x,.055,ink)
   }
   val status=if (!enabled) 0x667c8389 else if (active) 0xff3d6c9b.toInt() else 0x997f8993.toInt()
   painter.rounded(tile.x,-.205,.038,.012,.012,.047,status)
  }
  return painter.complete
 }

 private data class Point(val x:Double,val y:Double)

 private fun perimeter(x:Double,y:Double,w:Double,h:Double,r:Double):List<Point> {
  val radius=min(r,min(w,h))
  return buildList {
   for (corner in 0..3) {
    val cx=x+if(corner==0 || corner==3) w-radius else -(w-radius)
    val cy=y+if(corner<2) h-radius else -(h-radius)
    for (i in 0..6) {
     val a=(corner+i/6.0)*PI/2.0
     add(Point(cx+cos(a)*radius,cy+sin(a)*radius))
    }
   }
  }
 }

 private class Painter(val canvas:Render3D,val anchor:SpatialGlassAnchor,val scale:Double) {
  var complete=true
   private set

  private fun world(p:Point,z:Double)=anchor.transform(p.x*scale,p.y*scale,z*scale)

  private fun face(a:Point,b:Point,c:Point,d:Point,z:Double,ca:Int,cb:Int=ca,cc:Int=ca,cd:Int=ca) {
   if (!canvas.gradientQuad(world(a,z),world(b,z),world(c,z),world(d,z),ca,cb,cc,cd)) complete=false
  }


  private fun mix(bottom:Int,top:Int,f:Double):Int {
   fun channel(shift:Int)=(((bottom ushr shift and 255)*(1-f)+(top ushr shift and 255)*f).roundToInt() shl shift)
   return channel(24) or channel(16) or channel(8) or channel(0)
  }

  fun rounded(x:Double,y:Double,w:Double,h:Double,r:Double,z:Double,top:Int,bottom:Int=top,edge:Int=top,inset:Double=0.0) {
   val outer=perimeter(x,y,w,h,r)
   val inner=if (inset>0.0) perimeter(x,y,w-inset,h-inset,max(0.0,r-inset)) else outer
   val center=Point(x,y)
   fun fill(p:Point)=mix(bottom,top,((p.y-y+h)/(2*h)).coerceIn(0.0,1.0))
   val core=mix(bottom,top,.5)
   for (i in inner.indices) {
    val j=(i+1)%inner.size
    val a=inner[i];val b=inner[j]
    if (inset>0.0) face(outer[i],outer[j],b,a,z,edge,edge,fill(b),fill(a))
    face(a,b,center,center,z,fill(a),fill(b),core,core)
   }
  }

  fun circle(x:Double,y:Double,r:Double,z:Double,color:Int) {
   val center=Point(x,y)
   fun p(i:Int)=Point(x+cos(i*PI/12)*r,y+sin(i*PI/12)*r)
   for(i in 0 until 24) face(p(i),p(i+1),center,center,z,color)
  }

  private fun stroke(x:Double,y:Double,tx:Double,ty:Double,width:Double,z:Double,color:Int) {
   val dx=tx-x;val dy=ty-y
   val n=sqrt(dx*dx+dy*dy)
   if (n<=1e-8) return
   val wx=-dy/n*width*.5;val wy=dx/n*width*.5
   face(Point(x+wx,y+wy),Point(x-wx,y-wy),Point(tx-wx,ty-wy),Point(tx+wx,ty+wy),z,color)
  }

  fun sun(x:Double,y:Double,ink:Int) {
   circle(x,y,.067,.047,ink)
   for (i in 0 until 8) {
    val a=i*PI/4
    stroke(x+cos(a)*.09,y+sin(a)*.09,x+cos(a)*.143,y+sin(a)*.143,.018,.047,ink)
   }
  }

  fun moon(x:Double,y:Double,ink:Int) {
   val r=.128;val shift=.083
   val start=acos(shift/(2*r))
   fun point(i:Int,inner:Boolean):Point {
    val a=if(inner) PI-start else start
    val theta=a+(2*PI-2*a)*i/16
    return Point(x+(if(inner) shift else 0.0)+cos(theta)*r,y+sin(theta)*r)
   }
   for(i in 0 until 16) face(point(i,false),point(i+1,false),point(i+1,true),point(i,true),.047,ink)
  }

  fun camera(x:Double,y:Double,ink:Int) {
   val outer=perimeter(x,y,.142,.093,.027)
   val inner=perimeter(x,y,.123,.074,.013)
   for(i in outer.indices) {
    val j=(i+1)%outer.size
    face(outer[i],outer[j],inner[j],inner[i],.047,ink)
   }
   rounded(x-.064,y+.104,.036,.012,.008,.047,ink)
   for(i in 0 until 24) {
    fun p(n:Int,r:Double)=Point(x+cos(n*PI/12)*r,y+sin(n*PI/12)*r)
    face(p(i,.05),p(i+1,.05),p(i+1,.033),p(i,.033),.049,ink)
   }
  }
 }
}
