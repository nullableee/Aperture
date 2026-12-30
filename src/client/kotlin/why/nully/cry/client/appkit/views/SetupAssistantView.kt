package why.nully.cry.client.appkit.views

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.core.config.Appearance
import why.nully.cry.client.core.config.AppearancePreference
import why.nully.cry.client.core.config.BlurPreference
import why.nully.cry.client.core.config.GlassPreference
import why.nully.cry.client.graphics.animation.MotionClock
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.MotionSpringStyle
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.graphics.materials.GlassMaterial
import kotlin.math.roundToInt
import why.nully.cry.client.graphics.rendering.text.MsdfText
import why.nully.cry.client.graphics.rendering.text.MsdfWeight
import kotlin.math.min

internal enum class SetupTarget(val preference:AppearancePreference?=null,val glass:GlassPreference?=null) {
 system(AppearancePreference.system),dark(AppearancePreference.dark),light(AppearancePreference.light),
 frosted(glass=GlassPreference.frosted),liquid(glass=GlassPreference.liquid),blurSlider,backButton,continueButton;

 fun selected(theme:AppearancePreference,material:GlassPreference)=preference==theme || glass==material
}

internal enum class SetupStage(val choices:List<SetupTarget>,val actions:List<SetupTarget>) {
 appearance(listOf(SetupTarget.system,SetupTarget.dark,SetupTarget.light),listOf(SetupTarget.continueButton)),
 material(listOf(SetupTarget.frosted,SetupTarget.liquid),listOf(SetupTarget.backButton,SetupTarget.continueButton)),
 blur(listOf(SetupTarget.blurSlider),listOf(SetupTarget.backButton,SetupTarget.continueButton));

 val targets=choices+actions
}

internal data class SetupLabels(val title:String,val subtitle:String,val system:String,val light:String,val dark:String,val continueText:String,
 val error:String,val preview:String,val material:String,val materialSubtitle:String,val frosted:String,val liquid:String,val back:String,val done:String,val step:String,
 val blur:String,val blurSubtitle:String)

internal data class SetupLayout(val x:Float,val y:Float,val scale:Float,val stage:SetupStage) {
 fun rect(x:Float,y:Float,w:Float,h:Float)=PanelRect(this.x+x*scale,this.y+y*scale,w*scale,h*scale)
 fun target(value:SetupTarget):PanelRect=when (value) {
  SetupTarget.system -> rect(25f,99f,137f,112f)
  SetupTarget.dark -> rect(178f,99f,137f,112f)
  SetupTarget.light -> rect(331f,99f,137f,112f)
  SetupTarget.frosted -> rect(25f,99f,213f,110f)
  SetupTarget.liquid -> rect(255f,99f,213f,110f)
  SetupTarget.blurSlider -> rect(86f,187f,321f,27f)
  SetupTarget.backButton -> rect(124.5f,237f,112f,25f)
  SetupTarget.continueButton -> rect(if (stage==SetupStage.appearance) 190.5f else 256.5f,237f,112f,25f)
 }
 fun hit(x:Float,y:Float)=stage.targets.firstOrNull { target(it).contains(x,y) }
 fun blurFraction(px:Float):Float? {
  if (stage!=SetupStage.blur || !px.isFinite()) return null
  val track=rect(105f,198f,283f,5f)
  return ((px-track.x)/track.w).coerceIn(0f,1f)
 }
 companion object {
  const val width=493f
  const val height=288f
  fun fit(w:Float,h:Float,stage:SetupStage,offset:Float=0f):SetupLayout {
   val s=min(1f,min((w-12f).coerceAtLeast(1f)/width,(h-12f).coerceAtLeast(1f)/height))
   val margin=((h-height*s)*0.5f).coerceAtLeast(0f)
   return SetupLayout((w-width*s)*0.5f,margin+(offset*s).coerceIn(-margin,margin),s,stage)
  }
 }
}

internal class SetupAssistantView(initial:AppearancePreference,material:GlassPreference,system:Appearance) {
 private val clock=MotionClock()
 private val entrance=MotionSpring.preset(0f,MotionSpringStyle.smooth,0.28f)
 private val appearance=MotionSpring.preset(if (initial.resolve(system)==Appearance.dark) 1f else 0f,MotionSpringStyle.smooth,0.35f)
 private val choices=(SetupStage.appearance.choices+SetupStage.material.choices).associateWith {
  MotionSpring.preset(if (it.selected(initial,material)) 1f else 0f,MotionSpringStyle.snappy,0.22f)
 }
 private var stage=SetupStage.appearance
 private val sliderHold=MotionSpring.preset(0f,MotionSpringStyle.snappy,0.22f)
 private var selectedMaterial=material
 private var selectedAppearance=initial.resolve(system)
 private var selectedBlur=BlurPreference.DEFAULT
 private var layout:SetupLayout?=null
 private var systemDark=system==Appearance.dark
 private var hovered:SetupTarget?=null

 fun switchStage(value:SetupStage) {
  if (stage==value) return
  stage=value;layout=null;hovered=null
  sliderHold.snap(0f)
  entrance.snap(0.65f)
 }

 fun frame(width:Int,height:Int,x:Float,y:Float,value:AppearancePreference,material:GlassPreference,blur:Float,dragging:Boolean,system:Appearance) {
  val dt=clock.tick().coerceAtMost(0.1f)
  systemDark=system==Appearance.dark
  selectedAppearance=value.resolve(system);selectedMaterial=material;selectedBlur=blur
  sliderHold.step(if (dragging) 1f else 0f,dt)
  entrance.step(1f,dt)
  appearance.step(if (value.resolve(system)==Appearance.dark) 1f else 0f,dt)
  for ((target,spring) in choices) spring.step(if (target.selected(value,material)) 1f else 0f,dt)
  layout=SetupLayout.fit(width.toFloat(),height.toFloat(),stage,(1f-entrance.progress)*7f)
  hovered=layout?.hit(x,y)
 }

 fun hit(x:Float,y:Float)=layout?.hit(x,y)
 fun blurFraction(x:Float)=layout?.blurFraction(x)

 fun paint(canvas:Render2D,labels:SetupLabels,focus:SetupTarget?,error:Boolean) {
  val dark=appearance.progress
  val backdropTop=blend(0xffe6edf7.toInt(),0xff171c29.toInt(),dark)
  val backdropBottom=blend(0xffcbd9ed.toInt(),0xff0a0c12.toInt(),dark)
  canvas.gradientRect(0f,0f,canvas.width,canvas.height,backdropTop,backdropTop,backdropBottom,backdropBottom)
  val l=layout ?: SetupLayout.fit(canvas.width,canvas.height,stage)
  val f=Surface(canvas,l,entrance.progress)
  val panel=blend(0xfff8f9fc.toInt(),0xff24262c.toInt(),dark)
  val edge=blend(0xffe2e5eb.toInt(),0xff3d4048.toInt(),dark)
  val title=blend(0xff181b22.toInt(),0xfff5f6fa.toInt(),dark)
  val subtle=blend(0xff626976.toInt(),0xffb5b8c2.toInt(),dark)
  f.shadow(0f,0f,SetupLayout.width,SetupLayout.height,16f,15f,0x33101930)
  f.fill(0f,0f,SetupLayout.width,SetupLayout.height,16f,panel)
  f.stroke(0f,0f,SetupLayout.width,SetupLayout.height,16f,0.65f,edge)
  f.gradient(229.5f,19f,34f,34f,10f,0xffa5d0ff.toInt(),0xff326dda.toInt(),0xff3054b5.toInt(),0xff7da7eb.toInt())
  f.stroke(229.5f,19f,34f,34f,10f,0.55f,0x88ffffff.toInt())
  if (stage==SetupStage.appearance) {
   f.arc(246.5f,36f,9f,1.1f,-0.75f,4.35f,0xfff5f8ff.toInt())
   f.arc(246.5f,36f,5.5f,1.1f,0.6f,4.35f,0xfff5f8ff.toInt())
   f.circle(246.5f,36f,1.6f,0xffffffff.toInt())
  } else if (stage==SetupStage.blur) {
   for(i in 0..2) {
    val y=29.5f+6.5f*i
    f.fill(236.5f,y,20f,1.3f,0.65f,0xffdcecff.toInt())
    f.circle(242f+5f*i,y+0.65f,2.2f,0xfff5f8ff.toInt())
   }
  } else {
   f.fill(237.5f,29f,14f,14f,5f,0x55ffffff)
   f.stroke(237.5f,29f,14f,14f,5f,0.85f,0xffe6f4ff.toInt())
   f.fill(242.5f,34f,14f,14f,5f,0x66ffffff)
   f.stroke(242.5f,34f,14f,14f,5f,0.85f,0xffe6f4ff.toInt())
  }
  val first=stage==SetupStage.appearance
  val last=stage==SetupStage.blur
  f.text(when(stage) {
   SetupStage.appearance -> labels.title
   SetupStage.material -> labels.material
   SetupStage.blur -> labels.blur
  },246.5f,68f,16f,300f,title,MsdfWeight.semibold)
  f.text(when(stage) {
   SetupStage.appearance -> labels.subtitle
   SetupStage.material -> labels.materialSubtitle
   SetupStage.blur -> labels.blurSubtitle
  },246.5f,85f,9.3f,294f,subtle)
  if (first) {
   option(f,SetupTarget.system,25f,systemDark,labels.system,labels.preview,choices.getValue(SetupTarget.system).progress,title,subtle,focus)
   option(f,SetupTarget.dark,178f,true,labels.dark,labels.preview,choices.getValue(SetupTarget.dark).progress,title,subtle,focus)
   option(f,SetupTarget.light,331f,false,labels.light,labels.preview,choices.getValue(SetupTarget.light).progress,title,subtle,focus)
  } else if (!last) {
   glassOption(f,SetupTarget.frosted,25f,labels.frosted,choices.getValue(SetupTarget.frosted).progress,title,subtle,focus)
   glassOption(f,SetupTarget.liquid,255f,labels.liquid,choices.getValue(SetupTarget.liquid).progress,title,subtle,focus)
  } else blurOption(f,dark,title,subtle,focus)
  if (error) f.text(labels.error,246.5f,222f,8.5f,300f,blend(0xffb32624.toInt(),0xffffada9.toInt(),dark))
  if (!first) {
   val back=SetupTarget.backButton
   if (focus==back) f.stroke(122f,234.5f,117f,30f,10f,1.15f,0xff77baff.toInt())
   val fill=if (hovered==back) blend(0xffe0e5ef.toInt(),0xff444852.toInt(),dark) else blend(0xffedf0f6.toInt(),0xff34373e.toInt(),dark)
   f.fill(124.5f,237f,112f,25f,8f,fill)
   f.stroke(124.5f,237f,112f,25f,8f,0.65f,edge)
   f.text(labels.back,180.5f,249.5f,10.5f,100f,title,MsdfWeight.medium)
  }
  val button=SetupTarget.continueButton
  val x=if (first) 190.5f else 256.5f
  if (focus==button) f.stroke(x-2.5f,234.5f,117f,30f,10f,1.15f,0xff77baff.toInt())
  val a=if (hovered==button) 0xff438fff.toInt() else 0xff0879ef.toInt()
  val b=if (hovered==button) 0xff256ee9.toInt() else 0xff0868db.toInt()
  f.gradient(x,237f,112f,25f,8f,a,a,b,b)
  f.text(if (last) labels.done else labels.continueText,x+56f,249.5f,10.5f,100f,0xffffffff.toInt(),MsdfWeight.medium)
  f.text(labels.step,246.5f,274f,8.5f,150f,subtle)
 }

 private fun blurOption(f:Surface,dark:Float,title:Int,subtle:Int,focus:SetupTarget?) {
  f.gradient(96f,99f,301f,75f,9f,0xff33476d.toInt(),0xffb491ac.toInt(),0xff735e9b.toInt(),0xff578ba5.toInt())
  for(i in 0..6) {
   val x=107f+40f*i
   f.fill(x,108f,18f,57f,7f,if (i%2==0) 0xffc7adc9.toInt() else 0xff739eae.toInt())
  }
  f.circle(158f,136f,23f,0xffb1d5ed.toInt())
  f.circle(333f,136f,24f,0xff6d71b1.toInt())
  val palette=GuiPalette.of(selectedAppearance,selectedMaterial)
  f.canvas.refreshBackdrop()
  f.glass(139f,112f,215f,47f,16f,palette.paletteGlass,selectedBlur)
  f.stroke(139f,112f,215f,47f,16f,0.65f,0x66ffffff)
  f.text((selectedBlur*100f).roundToInt().toString()+"%",246.5f,185f,11f,100f,title,MsdfWeight.medium)
  f.glass(86f,190f,321f,21f,10.5f,palette.choiceGlass,selectedBlur)
  f.stroke(86f,190f,321f,21f,10.5f,.65f,palette.controlStroke)
  if (focus==SetupTarget.blurSlider) f.stroke(85f,189f,323f,23f,11.5f,1.1f,0xff77baff.toInt())
  val x=105f;val width=283f;val progress=(selectedBlur-BlurPreference.MIN)/(BlurPreference.MAX-BlurPreference.MIN)
  val center=x+width*progress
  f.fill(x,198f,width,5f,2.5f,blend(0xffc9ced8.toInt(),0xff50545d.toInt(),dark))
  if (center>x) f.fill(x,198f,center-x,5f,2.5f,0xff1683ff.toInt())
  val held=sliderHold.progress
  if (held>0.001f) f.droplet(center,200.5f,18f+held*15f,13f+held*5f,held,0xe6f7fbff.toInt(),0x9996c7f7.toInt(),0x77ffffff)
  else {
   f.shadow(center-7f,193.5f,14f,14f,7f,2f,0x33000000)
   f.circle(center,200.5f,7f,0xfff5f7fb.toInt())
  }
  f.text("0%",105f,215f,8f,60f,subtle)
  f.text("200%",388f,215f,8f,60f,subtle)
 }

 private fun option(f:Surface,target:SetupTarget,x:Float,dark:Boolean,label:String,placeholder:String,progress:Float,title:Int,subtle:Int,focus:SetupTarget?) {
  val hover=hovered==target
  val active=progress.coerceIn(0f,1f)
  if (hover) f.fill(x,99f,137f,112f,9f,0x119091a0)
  f.stroke(x+0.5f,99.5f,136f,89f,8f,1.1f,blend(0x446e778b,0xff1683ff.toInt(),active))
  if (focus==target) f.stroke(x-2f,97f,141f,94f,10f,1f,0xff74b7ff.toInt())
  preview(f,x+4f,103f,129f,82f,dark,placeholder)
  val cy=199f
  f.text(label,x+68.5f,cy,10.7f,120f,if (active>0.5f) title else subtle,MsdfWeight.medium)
  if (active>0.001f) {
   val cx=x+122f
   f.circle(cx,176.5f,7f,opacity(0xff1683ff.toInt(),active))
   f.line(cx-2.8f,176.5f,cx-0.8f,178.5f,1.1f,opacity(0xffffffff.toInt(),active))
   f.line(cx-0.8f,178.5f,cx+3f,174.8f,1.1f,opacity(0xffffffff.toInt(),active))
  }
 }

 private fun glassOption(f:Surface,target:SetupTarget,x:Float,label:String,progress:Float,title:Int,subtle:Int,focus:SetupTarget?) {
  val active=progress.coerceIn(0f,1f)
  if (hovered==target) f.fill(x,99f,213f,110f,9f,0x119091a0)
  f.stroke(x+0.5f,99.5f,212f,89f,8f,1.1f,blend(0x446e778b,0xff1683ff.toInt(),active))
  if (focus==target) f.stroke(x-2f,97f,217f,94f,10f,1f,0xff74b7ff.toInt())
  val px=x+4f;val py=103f
  f.gradient(px,py,205f,82f,5f,0xff2e4365.toInt(),0xff6c668b.toInt(),0xff23354c.toInt(),0xff41687d.toInt())
  f.circle(px+40f,py+26f,17f,0xff8babce.toInt())
  f.fill(px+68f,py+12f,17f,56f,7f,0xff769eae.toInt())
  f.fill(px+96f,py+15f,25f,52f,10f,0xffc7adc9.toInt())
  f.circle(px+161f,py+51f,20f,0xff7299c1.toInt())
  val bx=px+26f;val by=py+13f
  val liquid=target==SetupTarget.liquid
  if (liquid) {
   f.shadow(bx,by,153f,56f,20f,5f,0x55101527)
   f.gradient(bx,by,153f,56f,20f,0x75b4cced,0x55cdd5eb,0x442d527b,0x77809ebd)
   f.stroke(bx,by,153f,56f,20f,1f,0x99deecff.toInt())
   f.stroke(bx+1.5f,by+1.5f,150f,53f,19f,0.55f,0x669ec8f4)
   f.gradient(bx+7f,by+4f,139f,7f,6f,0x66ffffff,0x11ffffff,0x00ffffff,0x22ffffff)
   f.gradient(bx+7f,by+45f,139f,6f,5f,0x0016233d,0x0016233d,0x55233051,0x3316233d)
  } else {
   f.shadow(bx,by,153f,56f,20f,4f,0x33101527)
   f.gradient(bx,by,153f,56f,20f,0xf2a4b4c7.toInt(),0xf2b6b4c7.toInt(),0xf28c9aaf.toInt(),0xf29aafc0.toInt())
   f.stroke(bx,by,153f,56f,20f,0.6f,0x55e6e9f4)
  }
  f.arc(px+62f,py+39f,5f,1.1f,0f,6.283f,0xeef7fbff.toInt())
  f.line(px+65.5f,py+42.5f,px+69f,py+46f,1.1f,0xeef7fbff.toInt())
  f.fill(px+80f,py+37f,62f,4f,2f,0xbbe7ecf6.toInt())
  f.text(label,x+106.5f,198f,10.7f,195f,if (active>0.5f) title else subtle,MsdfWeight.medium)
  if (active>0.001f) {
   val cx=x+198f
   f.circle(cx,176.5f,7f,opacity(0xff1683ff.toInt(),active))
   f.line(cx-2.8f,176.5f,cx-0.8f,178.5f,1.1f,opacity(0xffffffff.toInt(),active))
   f.line(cx-0.8f,178.5f,cx+3f,174.8f,1.1f,opacity(0xffffffff.toInt(),active))
  }
 }

 private fun preview(f:Surface,x:Float,y:Float,w:Float,h:Float,dark:Boolean,placeholder:String) {
  val top=if (dark) 0xff283a57.toInt() else 0xffb2d8fa.toInt()
  val bottom=if (dark) 0xff102039.toInt() else 0xff70a9dd.toInt()
  f.gradient(x,y,w,h,5f,top,top,bottom,bottom)
  f.gradient(x+9f,y+14f,111f,61f,6f,
   if (dark) 0xff35383f.toInt() else 0xfff8f9fc.toInt(),
   if (dark) 0xff35383f.toInt() else 0xfff8f9fc.toInt(),
   if (dark) 0xff25272d.toInt() else 0xffe9ebf0.toInt(),
   if (dark) 0xff25272d.toInt() else 0xffe9ebf0.toInt())
  val foreground=if (dark) 0xffaeb2be.toInt() else 0xff78808d.toInt()
  val line=if (dark) 0xff444852.toInt() else 0xffcfd5df.toInt()
  val side=if (dark) 0xff292f3b.toInt() else 0xffdce7f3.toInt()
  f.fill(x+11f,y+16f,32f,57f,4f,side)
  for ((i,c) in listOf(0xffff605c.toInt(),0xffffca42.toInt(),0xff32c751.toInt()).withIndex()) f.circle(x+15.5f+5.4f*i,y+20.5f,1.6f,c)
  f.fill(x+15f,y+26f,24f,6f,2f,if (dark) 0xff454b58.toInt() else 0xffc1d0e1.toInt())
  for (i in 0..3) {
   val dy=y+36f+8f*i
   if (i==1) f.fill(x+13f,dy-1f,28f,6f,2f,if (dark) 0xff326db0.toInt() else 0xff84baef.toInt())
   f.fill(x+16f,dy,4f,4f,1f,if (i==1) 0xffe6f4ff.toInt() else foreground)
   f.fill(x+23f,dy+1f,14f,2f,1f,if (i==1) 0xffe6f4ff.toInt() else line)
  }
  f.fill(x+49f,y+20f,31f,3.8f,1.6f,foreground)
  f.fill(x+49f,y+29f,64f,11f,3f,if (dark) 0xff3e414a.toInt() else 0xffe2e5ec.toInt())
  f.fill(x+49f,y+44f,64f,23f,3f,if (dark) 0xff3e414a.toInt() else 0xffe2e5ec.toInt())
  for (i in 0..1) {
   f.fill(x+53f,y+49f+10f*i,27f,2f,1f,foreground)
   f.fill(x+95f,y+47f+10f*i,14f,6f,3f,if (i==0) 0xff1683ff.toInt() else line)
   f.circle(x+(if (i==0) 105.5f else 98.5f),y+50f+10f*i,2.1f,0xfff5f6fa.toInt())
  }
  val glass=if (dark) 0xf2252730.toInt() else 0xf2f9fbff.toInt()
  f.shadow(x+24f,y+8f,81f,10f,5f,2.5f,0x44132340)
  f.fill(x+24f,y+8f,81f,10f,5f,glass)
  f.stroke(x+24f,y+8f,81f,10f,5f,0.45f,if (dark) 0xff838896.toInt() else 0xffe3e7ed.toInt())
  f.arc(x+30f,y+12.4f,2f,0.55f,0f,6.283f,foreground)
  f.line(x+31.5f,y+14f,x+33f,y+15.4f,0.55f,foreground)
  f.text(placeholder,x+68f,y+13f,4.7f,65f,foreground)
 }

 private class Surface(val canvas:Render2D,val l:SetupLayout,val alpha:Float) {
  private val s=l.scale
  private fun color(value:Int)=opacity(value,alpha)
  fun fill(x:Float,y:Float,w:Float,h:Float,r:Float,c:Int) {
   val p=l.rect(x,y,w,h);canvas.squircle(p.x,p.y,p.w,p.h,r*s,color(c))
  }
  fun stroke(x:Float,y:Float,w:Float,h:Float,r:Float,th:Float,c:Int) {
   val p=l.rect(x,y,w,h);canvas.stroke(p.x,p.y,p.w,p.h,r*s,th*s,color(c),4f)
  }
  fun gradient(x:Float,y:Float,w:Float,h:Float,r:Float,tl:Int,tr:Int,br:Int,bl:Int) {
   val p=l.rect(x,y,w,h);canvas.gradientRect(p.x,p.y,p.w,p.h,color(tl),color(tr),color(br),color(bl),r*s,4f)
  }
  fun shadow(x:Float,y:Float,w:Float,h:Float,r:Float,sigma:Float,c:Int) {
   val p=l.rect(x,y,w,h);canvas.shadow(p.x,p.y,p.w,p.h,r*s,sigma*s,color(c),4f)
  }
  fun glass(x:Float,y:Float,w:Float,h:Float,r:Float,style:GlassMaterial,blur:Float) {
   val p=l.rect(x,y,w,h)
   canvas.glass(p.x,p.y,p.w,p.h,r*s,style.copy(opacity=style.opacity*alpha),power=4f,blurMultiplier=blur)
  }
  fun droplet(x:Float,y:Float,w:Float,h:Float,amount:Float,top:Int,bottom:Int,rim:Int) {
   canvas.liquidDroplet(l.x+x*s,l.y+(y-h*0.5f)*s,w*s,h*s,amount*0.18f,0f,top,bottom,rim,alpha)
  }
  fun circle(x:Float,y:Float,r:Float,c:Int)=canvas.circle(l.x+x*s,l.y+y*s,r*s,color(c))
  fun arc(x:Float,y:Float,r:Float,th:Float,start:Float,sweep:Float,c:Int)=canvas.arc(l.x+x*s,l.y+y*s,r*s,th*s,start,sweep,color(c))
  fun line(x1:Float,y1:Float,x2:Float,y2:Float,th:Float,c:Int)=canvas.line(l.x+x1*s,l.y+y1*s,l.x+x2*s,l.y+y2*s,th*s,color(c))
  fun text(value:String,cx:Float,cy:Float,size:Float,max:Float,c:Int,weight:MsdfWeight=MsdfWeight.regular) {
   val face=MsdfText.opticalFace(size,weight)
   val nominal=MsdfText.measure(value,size,face)
   val finalSize=if (nominal>max) size*max/nominal else size
   val px=finalSize*s
   val width=MsdfText.measure(value,px,face)
   val height=MsdfText.lineHeight(px,face)
   val bias=if (weight==MsdfWeight.semibold) 0.007f else 0.009f
   canvas.text(value,l.x+cx*s-width*0.5f,l.y+cy*s-height*0.5f,px,color(c),face,bias)
  }
 }
}
