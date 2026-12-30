package why.nully.cry.client.appkit.controls

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.appkit.views.ClickGuiFrame

internal object ModuleIcons {
 private enum class Icon(val top:Int,val bottom:Int,val glass:Int) {
  window(0xff63c5ff.toInt(),0xff0752c9.toInt(),0xc82f91e4.toInt()),
  island(0xff626c82.toInt(),0xff171c29.toInt(),0xc8283949.toInt()),
  lens(0xff86deda.toInt(),0xff237fa9.toInt(),0xa851c4ce.toInt()),
  spatial(0xffb5a5ff.toInt(),0xff5634b2.toInt(),0xb57b64ce.toInt())
 }

 private fun icon(id:String)=when (id) {
  "clickgui" -> Icon.window
  "dynamic_island" -> Icon.island
  "glasspreview" -> Icon.lens
  "spatial_glass" -> Icon.spatial
  else -> null
 }

 @JvmStatic fun draw(f:ClickGuiFrame,r:PanelRect,id:String,radius:Float,stroke:Float):Boolean {
  val icon=icon(id) ?: return false
  val k=minOf(r.w,r.h)/32f
  if (!k.isFinite() || k<=0f) return false
  val ox=r.x+(r.w-32f*k)*.5f;val oy=r.y+(r.h-32f*k)*.5f
  fun rect(x:Float,y:Float,w:Float,h:Float)=PanelRect(ox+x*k,oy+y*k,w*k,h*k)
  fun box(x:Float,y:Float,w:Float,h:Float,rad:Float,c:Int)=f.fill(rect(x,y,w,h),rad*k,c)
  fun rim(x:Float,y:Float,w:Float,h:Float,rad:Float,t:Float,c:Int)=f.stroke(rect(x,y,w,h),rad*k,t*k,c)
  fun gradient(x:Float,y:Float,w:Float,h:Float,rad:Float,a:Int,b:Int)=f.gradient(rect(x,y,w,h),rad*k,a,b)
  fun glass(x:Float,y:Float,w:Float,h:Float,rad:Float) {
   val p=rect(x,y,w,h)
   val style=f.colors.choiceGlass
   f.glass(p,rad*k,style.copy(tint=icon.glass,opacity=.85f,clarity=if (style.refraction>0f) .64f else 0f,refraction=minOf(style.refraction,4f*k),bevel=minOf(style.bevel,6f*k),adaptiveContrast=.12f,shadow=0f))
  }
  val white=0xfff5f8ff.toInt()
  f.gradient(r,radius,icon.top,icon.bottom)
  f.stroke(r,radius,stroke,0x68ffffff)
  when (icon) {
   Icon.window -> {
    box(5f,8f,22f,18f,4f,0x40063878)
    glass(5f,6f,22f,19f,4f)
    rim(5f,6f,22f,19f,4f,1.1f,0xb5ffffff.toInt())
    box(7.5f,8.5f,17f,5f,1.6f,0xb5edf7ff.toInt())
    for (i in 0..2) box(9f+3f*i,10f,1.7f,1.7f,.85f,intArrayOf(0xffff645c.toInt(),0xffffc650.toInt(),0xff5bd58b.toInt())[i])
    box(7.8f,15f,5.3f,7.4f,1.6f,0x82eaf5ff.toInt())
    box(15f,15.2f,9f,2.4f,1.2f,white)
    box(15f,19.5f,6.7f,2.1f,1.05f,0xb5ffffff.toInt())
   }
   Icon.island -> {
    glass(4.5f,9f,23f,14f,7f)
    box(6f,11f,20f,10f,5f,0xff12151c.toInt())
    rim(6f,11f,20f,10f,5f,.6f,0x70bbd1df)
    box(8.6f,14.4f,3.2f,3.2f,1.6f,0xff49e6bf.toInt())
    for (i in 0..4) {
     val h=floatArrayOf(2.4f,4.7f,6.2f,4f,2.4f)[i]
     box(15f+i*1.65f,16f-h*.5f,1.15f,h,.58f,white)
    }
   }
   Icon.lens -> {
    box(5.5f,7f,19.5f,20f,9.5f,0x40406a8b)
    glass(5.5f,5f,21f,21f,10.5f)
    rim(5.5f,5f,21f,21f,10.5f,1.2f,0xc0eaffff.toInt())
    gradient(9f,8.5f,14f,14f,7f,0x8be4ffff.toInt(),0x1042a7c8)
    rim(10f,9.5f,12f,12f,6f,.85f,0x68ffffff)
    box(21.3f,5.6f,1.5f,8.1f,.75f,white)
    box(18f,8.9f,8.1f,1.5f,.75f,white)
   }
   Icon.spatial -> {
    gradient(10f,5f,17f,16f,4f,0xa0e8d8ff.toInt(),0x706b54c8)
    rim(10f,5f,17f,16f,4f,.9f,0x92e3dcff.toInt())
    glass(5f,10f,19f,17f,4.5f)
    rim(5f,10f,19f,17f,4.5f,1.1f,0xc2ece4ff.toInt())
    box(8f,14f,13f,3f,1.5f,0xa8eff1ff.toInt())
    for (i in 0..2) box(8f+4.65f*i,19f,3.4f,4.4f,1.15f,white)
   }
  }
  return true
 }
}
