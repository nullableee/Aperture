package why.nully.cry.client.appkit.controls

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.appkit.views.ClickGuiFrame
import why.nully.cry.client.appkit.views.blend
import why.nully.cry.client.appkit.views.opacity
import why.nully.cry.client.graphics.animation.MotionEase
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.MotionTween
import why.nully.cry.client.graphics.animation.UiMotion
import kotlin.math.min

internal data class SliderThumbPose(val press:Float=0f,val deformation:Float=0f)

internal class SliderThumbMotion {
 private val press=MotionTween(0f,0.18f,MotionEase.outCubic)
 private val shear=MotionSpring(0f,0.18f,1f,0.004f,0.025f)
 private var previous=0f
 private var wasHeld=false

 fun reset() {
  press.snap(0f);shear.snap(0f);previous=0f;wasHeld=false
 }

 fun step(fraction:Float,held:Boolean,dt:Float,reduced:Boolean=UiMotion.reduced):SliderThumbPose {
  val value=if (fraction.isFinite()) fraction.coerceIn(0f,1f) else previous
  val time=if (dt.isFinite()) dt.coerceIn(0f,0.06f) else 0f
  val deformation=if (held && wasHeld && !reduced && time>0f) ((value-previous)/(time*2.7f)).coerceIn(-1f,1f) else 0f
  previous=value;wasHeld=held
  val progress=press.step(if (held) 1f else 0f,time,reduced).coerceIn(0f,1f)
  return SliderThumbPose(progress,shear.step(deformation,time,reduced).coerceIn(-1f,1f)*progress)
 }
}

internal object SettingsControls {
 private val thumb=0xfffdfdfe.toInt()

 private fun valid(r:PanelRect)=r.x.isFinite() && r.y.isFinite() && r.w.isFinite() && r.h.isFinite() && r.w>0f && r.h>0f
 private fun unit(v:Float)=if (v.isFinite()) v.coerceIn(0f,1f) else 0f
 private fun middle(r:PanelRect)=r.y+r.h*0.5f
 private fun sliderInset(r:PanelRect)=min(r.h*0.5f,r.w*0.49f)
 private fun sliderSpan(r:PanelRect)=r.w-2f*sliderInset(r)

 fun toggle(f:ClickGuiFrame,r:PanelRect,on:Float,hot:Float,ink:Int=f.colors.controlAccent) {
  if (!valid(r)) return
  ClickSymbols.toggle(f,r.x,r.y,r.w,r.h,unit(on),unit(hot),ink)
 }

 fun fraction(r:PanelRect,x:Float):Float {
  if (!valid(r) || !x.isFinite()) return 0f
  return unit((x-r.x-sliderInset(r))/sliderSpan(r))
 }

 fun slider(f:ClickGuiFrame,r:PanelRect,fraction:Float,hot:Float,ink:Int=f.colors.controlAccent,motion:SliderThumbPose=SliderThumbPose()) {
  if (!valid(r)) return
  val t=unit(fraction)
  val alpha=(ink ushr 24)/255f
  val hover=unit(hot)
  val h=min(r.h*0.86f,2f*sliderInset(r))
  val w=h*0.38f
  val kh=h*0.70f
  val railH=h*0.52f
  val start=r.x+sliderInset(r)
  val span=sliderSpan(r)
  val y=middle(r)
  val x=start+span*t
  val radius=sliderInset(r)
  surface(f,r,radius,hover,alpha)
  val rail=PanelRect(start,y-railH*.5f,span,railH)
  f.fill(rail,railH*.5f,opacity(blend(f.colors.controlTrack,f.colors.controlWellHot,hover*0.22f),alpha))
  if (t>0f) {
   val progress=PanelRect(rail.x,rail.y,rail.w*t,railH)
   f.fill(progress,min(railH,progress.w)*0.5f,ink)
  }
  val press=unit(motion.press)
  val lensW=w+h*0.58f*press
  val lensH=kh+h*0.22f*press
  if (press<1f) {
   val knob=PanelRect(x-w*0.5f,y-kh*0.5f,w,kh)
   f.shadow(knob,w*0.5f,w*0.12f,opacity(0x50000000,alpha*(1f-press)))
   f.gradient(knob,w*0.5f,opacity(blend(thumb,0xffffffff.toInt(),hover),alpha*(1f-press)),opacity(0xffdce6f1.toInt(),alpha*(1f-press)))
  }
  if (press>0f) {
   val top=if (f.colors.light) 0x70ffffff else 0x45f7fcff
   val bottom=if (f.colors.light) 0x24d4e4f7 else 0x18425870
   val rim=if (f.colors.light) 0xe5ffffff.toInt() else 0xcdf5f9ff.toInt()
   f.liquidSelection(x,y-lensH*0.5f,lensW,lensH,motion.deformation,top,bottom,rim,alpha*press)
  }
 }

 private fun surface(f:ClickGuiFrame,r:PanelRect,radius:Float,hot:Float,alpha:Float) {
  val style=f.colors.choiceGlass
  val m=min(r.w,r.h)
  f.glass(r,radius,style.copy(opacity=style.opacity*alpha,refraction=min(style.refraction,m*.25f),bevel=min(style.bevel,m*.32f)))
  f.fill(r,radius,opacity(blend(f.colors.controlWell,f.colors.controlWellHot,unit(hot)),alpha*.4f))
  f.stroke(r,radius,min(.45f,m*.05f),opacity(f.colors.controlStroke,alpha))
 }

 private fun button(f:ClickGuiFrame,r:PanelRect,hot:Float,ink:Int)=surface(f,r,min(5f,min(r.w,r.h)*.32f),hot,(ink ushr 24)/255f)

 fun shortcut(f:ClickGuiFrame,r:PanelRect,label:String,hot:Float,ink:Int=f.colors.ink) {
  if (!valid(r)) return
  button(f,r,hot,ink)
  val pad=min(3.2f,r.w*0.18f)
  f.label(label,r.x+pad,middle(r),min(0.84f,r.h*0.067f),r.w-2f*pad,ink,centered=true,lineCenter=true)
 }

 fun choice(f:ClickGuiFrame,r:PanelRect,label:String,hot:Float,ink:Int=f.colors.ink) {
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
  f.stroke(r,radius,min(0.5f,min(r.h,r.w)*0.08f),f.colors.swatchStroke)
 }

 fun color(f:ClickGuiFrame,r:PanelRect,argb:Int,hot:Float,ink:Int=f.colors.ink) {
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
    val mark=if (colors[i]==selected) f.colors.controlAccent else f.colors.swatchHover
    f.stroke(s.inset(-ring),min(4.5f,d*0.28f+ring),ring*0.75f,mark)
   }
   swatch(f,s,colors[i])
  }
  return cells
 }
}
