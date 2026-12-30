package why.nully.cry.client.graphics.rendering.world

import net.minecraft.world.phys.Vec3
import why.nully.cry.client.graphics.rendering.Render3D
import java.lang.ref.WeakReference
import kotlin.math.*

/** A single placement, scoped by identity to the level in which the user activated it. */
internal class SpatialGlassSession<L:Any>(level:L) {
 private val levelRef=WeakReference(level)
 private var placement:SpatialGlassAnchor?=null
 private var mesh:SpatialGlassMesh?=null
 private var lastScale=Float.NaN
 private var lastOpacity=Float.NaN

 fun matches(level:L?):Boolean=level!=null && levelRef.get()===level

 fun mesh(level:L,camera:Vec3,yaw:Float,pitch:Float,scale:Float,opacity:Float):SpatialGlassMesh? {
  if (!matches(level)) return null
  val anchor=placement ?: SpatialGlassAnchor.inFrontOf(camera,yaw,pitch).also { placement=it }
  if (camera.distanceToSqr(anchor.center)>32.0*32.0) return null
  if (mesh==null || scale!=lastScale || opacity!=lastOpacity) {
   mesh=SpatialGlassMesh(anchor,scale.toDouble(),opacity.toDouble())
   lastScale=scale;lastOpacity=opacity
  }
  return mesh
 }
}

internal data class SpatialGlassAnchor(val center:Vec3,val right:Vec3,val up:Vec3,val normal:Vec3) {
 fun transform(x:Double,y:Double,z:Double):Vec3=
  center.add(right.scale(x)).add(up.scale(y)).add(normal.scale(z))

 companion object {
  fun inFrontOf(camera:Vec3,yaw:Float,pitch:Float):SpatialGlassAnchor {
   val y=Math.toRadians(yaw.toDouble())
   val p=Math.toRadians(pitch.toDouble())
   val forward=Vec3(-sin(y)*cos(p),-sin(p),cos(y)*cos(p))
   // Yaw stays defined even when the camera is looking directly up/down.
   val right=Vec3(-cos(y),0.0,-sin(y))
   val up=right.cross(forward)
   return SpatialGlassAnchor(camera.add(forward.scale(2.8)),right,up,forward.scale(-1.0))
  }
 }
}

/**
 * Spatial tinted glass approximation. A connected, slightly beveled mesh with interpolated vertex
 * colors; no framebuffer sampling or refraction. Mesh lives in world coordinates and remains
 * depth-tested with vanilla translucent geometry.
 */
internal class SpatialGlassMesh(val anchor:SpatialGlassAnchor,scale:Double,opacity:Double) {
 internal data class Corner(val position:Vec3,val color:Int)
 internal data class Face(val a:Corner,val b:Corner,val c:Corner,val d:Corner)

 private val halfWidth=.94
 private val halfHeight=.57
 private val radius=.205
 private val segments=10
 // Transparent feather, outer wall, polished edge, soft inner bevel, face.
 private val rings=listOf(
  ring(0.0,0.0,scale,opacity,0),
  ring(.006,.002,scale,opacity,1),
  ring(.015,.006,scale,opacity,2),
  ring(.035,.019,scale,opacity,3),
  ring(.068,.024,scale,opacity,4)
 )
 private val center=Corner(anchor.transform(0.0,0.0,.024*scale),glassColor(0.0,0.0,4,opacity))
 internal val faces:List<Face> = buildList {
  for (r in 0 until rings.lastIndex) {
   val outer=rings[r]
   val inner=rings[r+1]
   for (i in outer.indices) {
    val j=(i+1)%outer.size
    add(Face(outer[i],outer[j],inner[j],inner[i]))
   }
  }
  val core=rings.last()
  for (i in core.indices) add(Face(core[i],core[(i+1)%core.size],center,center))
 }

 fun draw(canvas:Render3D):Boolean {
  var complete=true
  for ((a,b,c,d) in faces) {
   if (!canvas.gradientQuad(a.position,b.position,c.position,d.position,a.color,b.color,c.color,d.color)) complete=false
  }
  return complete
 }

 private fun ring(inset:Double,depth:Double,scale:Double,opacity:Double,band:Int):List<Corner> = buildList {
  val r=radius-inset
  // CCW perimeter: each circular corner connects to the next by a tangent straight edge.
  for (corner in 0..3) {
   val cx=if (corner==0 || corner==3) halfWidth-radius else -(halfWidth-radius)
   val cy=if (corner<2) halfHeight-radius else -(halfHeight-radius)
   for (i in 0..segments) {
    val theta=(corner+i.toDouble()/segments)*PI/2.0
    val x=cx+cos(theta)*r
    val y=cy+sin(theta)*r
    add(Corner(anchor.transform(x*scale,y*scale,depth*scale),glassColor(x,y,band,opacity)))
   }
  }
 }

 private fun glassColor(x:Double,y:Double,band:Int,opacity:Double):Int {
  val light=((y/halfHeight+1.0)*.5).coerceIn(0.0,1.0)
  val left=((1.0-x/halfWidth)*.5).coerceIn(0.0,1.0)
  val sheen=(.12+.74*light+.14*left).coerceIn(0.0,1.0)
  // Low saturation, a dark neutral body and a faint silver upper edge.
  val (gray,alpha)=when (band) {
   0 -> 160.0 to 0.0
   1 -> (106.0+94.0*sheen) to (.42+.18*sheen)
   2 -> (128.0+113.0*sheen) to (.47+.32*sheen)
   3 -> (83.0+55.0*sheen) to (.54+.11*sheen)
   else -> (75.0+38.0*light) to (.63-.08*light)
  }
  fun byte(v:Double)=v.roundToInt().coerceIn(0,255)
  return (byte(alpha*opacity*255.0) shl 24) or (byte(gray-4) shl 16) or (byte(gray) shl 8) or byte(gray+4)
 }
}
