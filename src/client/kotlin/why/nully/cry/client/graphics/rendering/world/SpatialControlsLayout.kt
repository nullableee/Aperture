package why.nully.cry.client.graphics.rendering.world

import net.minecraft.world.phys.Vec3
import why.nully.cry.client.core.config.AppearancePreference
import why.nully.cry.client.graphics.rendering.Render3D
import kotlin.math.*

internal enum class SpatialTile(val x:Double) { island(-.55),appearance(0.0),screenshot(.55) }

internal data class SpatialControlState @JvmOverloads constructor(
 val island:Boolean,val light:Boolean,val screenshot:Boolean,val islandAvailable:Boolean=true,
 val appearancePreference:AppearancePreference=if (light) AppearancePreference.light else AppearancePreference.dark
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
 private const val FACE_Z=SpatialGlassMesh.CORE_Z
 const val MAX_REACH=4.0

 fun forward(yaw:Float,pitch:Float):Vec3 {
  val y=Math.toRadians(yaw.toDouble())
  val p=Math.toRadians(pitch.toDouble())
  return Vec3(-sin(y)*cos(p),-sin(p),cos(y)*cos(p))
 }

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

 private enum class Part { glass,edge,body,ink,accent,status }
 private data class Paint(val tile:SpatialTile?,val part:Part)
 private data class Palette(val top:Int,val bottom:Int,val edge:Int,val ink:Int,val accent:Int,val status:Int)
 internal data class Prepared(val state:SpatialControlState,val hover:SpatialTile?,val faces:List<SpatialGlassMesh.Face>)

 private val darkGeometry by lazy { geometry(AppearancePreference.dark) }
 private val lightGeometry by lazy { geometry(AppearancePreference.light) }
 private val systemGeometry by lazy { geometry(AppearancePreference.system) }

 fun drawPanel(canvas:Render3D,mesh:SpatialGlassMesh,state:SpatialControlState,hover:SpatialTile?):Boolean {
  val prepared=mesh.preparedControls?.takeIf { it.state==state && it.hover==hover } ?: prepare(mesh,state,hover).also {
   mesh.preparedControls=it
  }
  val rim=mesh.drawRim(canvas)
  return mesh.drawFaces(canvas,prepared.faces) && rim
 }

 private fun prepare(mesh:SpatialGlassMesh,state:SpatialControlState,hover:SpatialTile?):Prepared {
  val palettes=SpatialTile.entries.associateWith { tile -> palette(state,tile,hover==tile && state.available(tile)) }
  val geometry=when(state.appearancePreference) {
   AppearancePreference.system -> systemGeometry
   AppearancePreference.light -> lightGeometry
   AppearancePreference.dark -> darkGeometry
  }
  val faces=geometry.map { q ->
   fun color(p:PlanePoint):Int {
    val glass=mesh.coreColor(p)
    val tile=q.paint.tile ?: return glass
    val style=palettes.getValue(tile)
    val body=mix(style.bottom,style.top,((p.y+HALF_H)/(2*HALF_H)).coerceIn(0.0,1.0))
    val under=PlanarMesh.over(body,glass)
    return when(q.paint.part) {
     Part.glass -> glass
     Part.body -> under
     Part.edge -> {
      val dx=abs(p.x-tile.x)-HALF_W+CORNER
      val dy=abs(p.y)-HALF_H+CORNER
      val distance=sqrt(max(dx,0.0).pow(2)+max(dy,0.0).pow(2))+min(max(dx,dy),0.0)-CORNER
      PlanarMesh.over(mix(style.edge,body,(-distance/.008).coerceIn(0.0,1.0)),glass)
     }
     Part.ink -> PlanarMesh.over(style.ink,under)
     Part.accent -> PlanarMesh.over(style.accent,PlanarMesh.over(style.ink,under))
     Part.status -> PlanarMesh.over(style.status,under)
    }
   }
   fun corner(p:PlanePoint)=SpatialGlassMesh.Corner(mesh.corePosition(p),color(p))
   SpatialGlassMesh.Face(corner(q.a),corner(q.b),corner(q.c),corner(q.d))
  }
  return Prepared(state,hover,faces)
 }

 private fun palette(state:SpatialControlState,tile:SpatialTile,hot:Boolean):Palette {
  val active=state.active(tile);val enabled=state.available(tile)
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
  val edge=if(hot) 0xf4f5f9fc.toInt() else if(active) 0xaaf2f4f6.toInt() else 0x668d969f
  val ink=if(!enabled) 0xff9298a0.toInt() else if(active) 0xff1a2430.toInt() else 0xfff0f2f4.toInt()
  val accent=if(active) 0xffb5c3d0.toInt() else 0xff454d55.toInt()
  val status=if(!enabled) 0x667c8389 else if(active) 0xff3d6c9b.toInt() else 0x997f8993.toInt()
  return Palette(top,bottom,edge,ink,accent,status)
 }

 private fun mix(bottom:Int,top:Int,f:Double):Int {
  fun channel(shift:Int)=(((bottom ushr shift and 255)*(1-f)+(top ushr shift and 255)*f).roundToInt() shl shift)
  return channel(24) or channel(16) or channel(8) or channel(0)
 }

 private fun geometry(appearance:AppearancePreference):List<PlanarQuad<Paint>> {
  val regions=ArrayList<PaintRegion<Paint>>()
  regions+=PaintRegion(SpatialGlassMesh.outline(SpatialGlassMesh.CORE_INSET),Paint(null,Part.glass))
  for(tile in SpatialTile.entries) {
   val x=tile.x;val y=.055
   fun region(outline:List<PlanePoint>,part:Part=Part.ink) {
    regions+=PaintRegion(outline,Paint(tile,part))
   }
   region(perimeter(x,0.0,HALF_W,HALF_H,CORNER),Part.edge)
   region(perimeter(x,0.0,HALF_W-.008,HALF_H-.008,CORNER-.008),Part.body)
   when(tile) {
    SpatialTile.island -> {
     region(perimeter(x,.045,.147,.058,.058))
     region(circle(x+.09,.045,.013),Part.accent)
    }
    SpatialTile.appearance -> when(appearance) {
     AppearancePreference.system -> {
      region(rectangle(x,y+.018,.136,.092))
      region(rectangle(x,y+.018,.116,.072),Part.body)
      region(rectangle(x,y-.092,.012,.018))
      region(rectangle(x,y-.119,.069,.012))
     }
     AppearancePreference.light -> {
      region(circle(x,y,.067))
      for(i in 0 until 8) {
       val a=i*PI/4
       region(stroke(x+cos(a)*.09,y+sin(a)*.09,x+cos(a)*.143,y+sin(a)*.143,.018))
      }
     }
     AppearancePreference.dark -> region(moon(x,y))
    }
    SpatialTile.screenshot -> {
     region(perimeter(x,y,.142,.093,.027))
     region(perimeter(x,y,.123,.074,.013),Part.body)
     region(perimeter(x-.064,y+.104,.036,.011,.008))
     region(circle(x,y,.05))
     region(circle(x,y,.033),Part.body)
    }
   }
   region(perimeter(x,-.205,.038,.012,.012),Part.status)
  }
  return PlanarMesh.compose(regions)
 }

 private fun perimeter(x:Double,y:Double,w:Double,h:Double,r:Double):List<PlanePoint> {
  val radius=min(r,min(w,h))
  return buildList {
   for(corner in 0..3) {
    val cx=x+if(corner==0 || corner==3) w-radius else -(w-radius)
    val cy=y+if(corner<2) h-radius else -(h-radius)
    for(i in 0..8) {
     val a=(corner+i/8.0)*PI/2.0
     add(PlanePoint(cx+cos(a)*radius,cy+sin(a)*radius))
    }
   }
  }
 }

 private fun rectangle(x:Double,y:Double,w:Double,h:Double)=listOf(
  PlanePoint(x+w,y+h),PlanePoint(x-w,y+h),PlanePoint(x-w,y-h),PlanePoint(x+w,y-h))

 private fun circle(x:Double,y:Double,r:Double)=List(24) { i ->
  val a=i*PI/12
  PlanePoint(x+cos(a)*r,y+sin(a)*r)
 }

 private fun stroke(x:Double,y:Double,tx:Double,ty:Double,width:Double):List<PlanePoint> {
  val dx=tx-x;val dy=ty-y;val n=sqrt(dx*dx+dy*dy)
  val wx=-dy/n*width*.5;val wy=dx/n*width*.5
  return listOf(PlanePoint(x+wx,y+wy),PlanePoint(x-wx,y-wy),PlanePoint(tx-wx,ty-wy),PlanePoint(tx+wx,ty+wy))
 }

 private fun moon(x:Double,y:Double):List<PlanePoint> {
  val r=.128;val shift=.083;val start=acos(shift/(2*r))
  fun point(i:Int,inner:Boolean):PlanePoint {
   val a=if(inner) PI-start else start
   val theta=a+(2*PI-2*a)*i/20
   return PlanePoint(x+(if(inner) shift else 0.0)+cos(theta)*r,y+sin(theta)*r)
  }
  return (0..20).map { point(it,false) }+(19 downTo 1).map { point(it,true) }
 }
}
