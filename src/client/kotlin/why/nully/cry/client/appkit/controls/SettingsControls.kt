package why.nully.cry.client.appkit.controls

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.appkit.views.ClickGuiFrame
import why.nully.cry.client.appkit.views.blend
import why.nully.cry.client.appkit.views.opacity
import kotlin.math.min

internal object SettingsControls {
 private val accent=0xff0a75df.toInt()
 private val foreground=0xfff3f3f5.toInt()
 private val well=0xff454547.toInt()
 private val wellHot=0xff535355.toInt()
 private val track=0xff5d5d60.toInt()
 private val thumb=0xfffdfdfe.toInt()

 private fun valid(r:PanelRect)=r.x.isFinite() && r.y.isFinite() && r.w.isFinite() && r.h.isFinite() && r.w>0f && r.h>0f
 private fun unit(v:Float)=if (v.isFinite()) v.coerceIn(0f,1f) else 0f
 private fun middle(r:PanelRect)=r.y+r.h*0.5f
 private fun sliderInset(r:PanelRect)=min(r.h*0.5f,r.w*0.49f)
 private fun sliderSpan(r:PanelRect)=r.w-2f*sliderInset(r)

 fun toggle(f:ClickGuiFrame,r:PanelRect,on:Float,hot:Float,ink:Int=accent) {
  if (!valid(r)) return
  ClickSymbols.toggle(f,r.x,r.y,r.w,r.h,unit(on),unit(hot),ink)
 }

 fun fraction(r:PanelRect,x:Float):Float {
  if (!valid(r) || !x.isFinite()) return 0f
  return unit((x-r.x-sliderInset(r))/sliderSpan(r))
 }

 fun slider(f:ClickGuiFrame,r:PanelRect,fraction:Float,hot:Float,ink:Int=accent) {
  if (!valid(r)) return
  val t=unit(fraction)
  val alpha=(ink ushr 24)/255f
  val hover=unit(hot)
  val h=minOf(r.h*0.24f,3.8f,2f*sliderInset(r))
  val d=min(r.h*0.84f,2f*sliderInset(r))
  val start=r.x+sliderInset(r)
  val span=sliderSpan(r)
  val y=middle(r)
  val x=start+span*t
  val rail=PanelRect(start-h*0.5f,y-h*0.5f,span+h,h)
  f.fill(rail,h*0.5f,opacity(blend(track,wellHot,hover*0.22f),alpha))
  if (t>0f) {
   val progress=PanelRect(rail.x,rail.y,span*t+h,h)
   f.fill(progress,h*0.5f,ink)
  }
  val knob=PanelRect(x-d*0.5f,y-d*0.5f,d,d)
  f.shadow(knob,d*0.5f,d*0.095f,opacity(0x50000000,alpha))
  f.fill(knob,d*0.5f,opacity(blend(thumb,0xffffffff.toInt(),hover),alpha))
 }

 private fun button(f:ClickGuiFrame,r:PanelRect,hot:Float,ink:Int) {
  val radius=min(4f,r.h*0.26f)
  val a=(ink ushr 24)/255f
  f.fill(r,radius,opacity(blend(well,wellHot,unit(hot)),a))
  f.stroke(r,radius,min(0.45f,r.h*0.05f),opacity(0x24ffffff,a))
 }

 fun shortcut(f:ClickGuiFrame,r:PanelRect,label:String,hot:Float,ink:Int=foreground) {
  if (!valid(r)) return
  button(f,r,hot,ink)
  val pad=min(3.2f,r.w*0.18f)
  f.label(label,r.x+pad,middle(r),min(0.84f,r.h*0.067f),r.w-2f*pad,ink,centered=true,lineCenter=true)
 }

 fun choice(f:ClickGuiFrame,r:PanelRect,label:String,hot:Float,ink:Int=foreground) {
  if (!valid(r)) return
  button(f,r,hot,ink)
  val icon=min(6f,min(r.h*0.42f,r.w*0.35f))
  val pad=minOf(3.6f,r.h*0.22f,r.w*0.15f)
  val x=r.right-pad-icon
  f.label(label,r.x+pad,middle(r),min(0.84f,r.h*0.067f),x-r.x-2f*pad,ink,lineCenter=true)
  ClickSymbols.cycle(f,x,middle(r)-icon*0.5f,icon,opacity(ink,0.82f))
 }

 private fun swatch(f:ClickGuiFrame,r:PanelRect,argb:Int) {
  if (!valid(r)) return
  val radius=min(3.2f,min(r.h,r.w)*0.27f)
  if ((argb ushr 24)<255) {
   f.fill(r,radius,0xffbababe.toInt())
   val w=r.w*0.5f
   val h=r.h*0.5f
   f.fill(PanelRect(r.x,r.y,w,h),min(radius,min(w,h)*0.5f),0xff737378.toInt())
   f.fill(PanelRect(r.x+w,r.y+h,w,h),min(radius,min(w,h)*0.5f),0xff737378.toInt())
  }
  f.fill(r,radius,argb)
  f.stroke(r,radius,min(0.5f,min(r.h,r.w)*0.08f),0x38ffffff)
 }

 fun color(f:ClickGuiFrame,r:PanelRect,argb:Int,hot:Float,ink:Int=foreground) {
  if (!valid(r)) return
  button(f,r,hot,ink)
  val pad=min(2.2f,min(r.h,r.w)*0.16f)
  swatch(f,r.inset(pad),argb)
 }

 fun paletteRects(r:PanelRect,count:Int):List<PanelRect> {
  if (!valid(r) || count<=0) return emptyList()
  val pitch=r.w/count
  val gap=min(2f,pitch*0.14f)
  return List(count) { i -> PanelRect(r.x+i*pitch+gap*0.5f,r.y,pitch-gap,r.h) }
 }

 fun palette(f:ClickGuiFrame,r:PanelRect,colors:List<Int>,selected:Int,hotIndex:Int=-1):List<PanelRect> {
  val cells=paletteRects(r,colors.size)
  for ((i,cell) in cells.withIndex()) {
   val d=min(cell.w,cell.h)*0.78f
   val s=PanelRect(cell.x+(cell.w-d)*0.5f,cell.y+(cell.h-d)*0.5f,d,d)
   if (colors[i]==selected || hotIndex==i) {
    val ring=min(1.3f,min(cell.w,cell.h)*0.08f)
    val mark=if (colors[i]==selected) accent else 0x58ffffff
    f.stroke(s.inset(-ring),min(4.5f,d*0.28f+ring),ring*0.75f,mark)
   }
   swatch(f,s,colors[i])
  }
  return cells
 }
}
