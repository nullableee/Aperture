package why.nully.cry.client.appkit.views

import net.minecraft.network.chat.Component
import why.nully.cry.client.appkit.controls.ClickSymbols
import why.nully.cry.client.appkit.controls.ModuleIcons
import why.nully.cry.client.appkit.controls.SettingsControls
import why.nully.cry.client.appkit.controls.SliderThumbMotion
import why.nully.cry.client.appkit.controls.SliderThumbPose
import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.settings.BooleanSetting
import why.nully.cry.client.core.settings.ChoiceSetting
import why.nully.cry.client.core.settings.ColorSetting
import why.nully.cry.client.core.settings.FloatSetting
import why.nully.cry.client.core.settings.Setting
import why.nully.cry.client.graphics.animation.MotionClock
import why.nully.cry.client.graphics.animation.MotionEase
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.MotionTween
import why.nully.cry.client.graphics.animation.UiMotion
import why.nully.cry.client.graphics.rendering.Render2D
import java.math.RoundingMode
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

internal class SettingsModal {
 private enum class General { enabled,shortcut }
 private data class Row(val setting:Setting<*>?,val top:Float,val height:Float,val lines:List<String>,val general:General?=null)
 private data class Snapshot(val frame:ClickGuiFrame,val panel:PanelRect,val viewport:PanelRect,val targets:List<ClickTarget>,
  val positions:Map<ClickTarget,PanelRect>,val sliders:Map<ClickTarget.SettingSlider,PanelRect>,val scroll:Float,val maxScroll:Float,val accepting:Boolean)

 private val clock=MotionClock()
 private val choiceMenu=ChoiceMenuView()
 val choiceMenuActive get()=choiceMenu.active
 val choiceMaxScroll get()=choiceMenu.maxScroll
 fun revealChoice(id:String)=choiceMenu.reveal(id)
 fun canScrollChoice(x:Float,y:Float)=choiceMenu.canScroll(x,y)
 private val open=MotionTween(0f,0.22f,MotionEase.outCubic)
 private val scrollSpring=MotionSpring(0f,0.18f)
 private val heightSpring=MotionSpring(0f,0.24f)
 private val enabledSpring=MotionSpring(0f,0.18f)
 private var current:Function?=null
 private val hovers=HashMap<ClickTarget,MotionTween>()
 private val toggles=HashMap<BooleanSetting,MotionSpring>()
 private val sliderMotion=SliderThumbMotion()
 private var movingSlider:FloatSetting?=null
 @Volatile private var snapshot:Snapshot?=null
 var closed=true
  private set
 val active get()=current!=null && !closed
 val targets:List<ClickTarget> get()=if (choiceMenu.active) choiceMenu.targets else snapshot?.targets.orEmpty()
 val maxScroll:Float get()=snapshot?.maxScroll ?: 0f

 fun frame(width:Int,height:Int,pointerX:Float,pointerY:Float,state:ClickGuiState,now:Long=System.nanoTime()) {
  val dt=clock.tick(now).coerceAtMost(0.06f)
  val function=state.settings
  if (function!==current) {
   current=function
   choiceMenu.reset()
   open.snap(0f)
   scrollSpring.snap(0f)
   heightSpring.snap(0f)
   enabledSpring.snap(if (function?.enabled==true) 1f else 0f)
   hovers.clear()
   toggles.clear()
   movingSlider=null
   sliderMotion.reset()
  }
  if (function==null) { snapshot=null;choiceMenu.reset();closed=true;return }
  val closing=state.settingsClosing || state.closing
  val t=open.step(if (closing) 0f else 1f,dt)
  closed=closing && open.settled
  if (closed || width<=8 || height<=8) { snapshot=null;choiceMenu.reset();return }

  val w=260f
  val inset=10f
  val inner=w-inset*2f
  val pad=8f
  val contentW=inner-pad*2f
  val name=Component.translatableWithFallback("key.aperture."+function.id,function.name).string
  val description=Component.translatableWithFallback("aperture.gui."+function.id+".description",function.description).string
  val metrics=ClickGuiFrame(0f,0f,1f,1f)
  val descLines=wrap(metrics,description,0.82f,inner-6f,2)
  val footerH=31f
  val headerH=39f+descLines.size*10.4f
  val minH=headerH+footerH+26f
  val margin=if (min(width,height)<260) 6f else 12f
  val fit=minOf(1f,(width-margin*2f)/w,(height-margin*2f)/minH).coerceAtLeast(0.025f)
  val scale=fit*(if (UiMotion.reduced) 1f else 0.96f+t*0.04f)
  val maxH=min(318f,(height-margin*2f)/fit).coerceAtLeast(minH)
  val controlsW=94f
  fun labelWidth(setting:Setting<*>)=when (setting) {
   is ColorSetting -> contentW
   is FloatSetting -> contentW-116f
   else -> contentW-controlsW-8f
  }
  val rows=ArrayList<Row>(function.settings.size+2)
  val generalH=50f
  rows+=Row(null,0f,24f,emptyList(),General.enabled)
  rows+=Row(null,24f,generalH-24f,emptyList(),General.shortcut)
  val settings=function.settings.filter { it.visible }
  val heldSlider=state.heldSlider?.setting?.takeIf { !closing && state.choiceMenu==null && !choiceMenu.active && it in settings }
  if (heldSlider!=null && heldSlider!==movingSlider) {
   movingSlider=heldSlider
   sliderMotion.reset()
  } else if (movingSlider!=null && settings.none { it===movingSlider }) {
   movingSlider=null
   sliderMotion.reset()
  }
  val groupStart=generalH+19f
  var total=if (settings.isEmpty()) generalH else groupStart
  for (setting in settings) {
   val labelW=labelWidth(setting)
   val lines=wrap(metrics,localized(function,setting,".description",setting.description),0.76f,labelW,2)
   val textH=13f+lines.size*9f
   val rowH=if (setting is ColorSetting) {
    val count=ceil(palette(setting).size/8f).toInt().coerceAtLeast(1)
    textH+12f+count*17f
   } else max(25f,textH+8f)
   rows+=Row(setting,total,rowH,lines)
   total+=rowH
  }
  val bodyLimit=(maxH-headerH-footerH).coerceAtLeast(26f)
  val desiredHeight=min(total,bodyLimit).coerceAtLeast(26f)
  if (heightSpring.value<=0f) heightSpring.snap(desiredHeight)
  val bodyH=heightSpring.step(desiredHeight,dt).coerceIn(26f,bodyLimit)
  val h=headerH+bodyH+footerH
  val f=ClickGuiFrame((width-w*scale)*0.5f,(height-h*scale)*0.5f,scale,t)
  val theme=f.colors
  val ink=theme.ink
  val subdued=theme.modalSubdued
  val accent=theme.modalAccent
  val focusRing=theme.focusRing
  val hairline=theme.modalHairline
  f.dimColor=theme.modalDim
  val panel=PanelRect(0f,0f,w,h)
  val body=PanelRect(inset,headerH,inner,bodyH)
  val mx=(pointerX-f.ox)/scale
  val my=(pointerY-f.oy)/scale
  val focus=ArrayList<ClickTarget>()
  val positions=LinkedHashMap<ClickTarget,PanelRect>()
  val sliders=HashMap<ClickTarget.SettingSlider,PanelRect>()
  val maxScroll=max(0f,total-bodyH)
  val desired=state.settingsScroll.coerceIn(0f,maxScroll)
  val dy=scrollSpring.step(desired,dt).coerceIn(0f,maxScroll)
  val accepting=!closing
  var choiceAnchor:PanelRect?=null

  fun hot(target:ClickTarget,r:PanelRect):Float {
   val inside=accepting && state.choiceMenu==null && !choiceMenu.active && r.contains(mx,my) && f.clip?.contains(mx,my)!=false
   return hovers.getOrPut(target) { MotionTween(0f,0.10f,MotionEase.outCubic) }.step(if (inside) 1f else 0f,dt)
  }
  fun action(target:ClickTarget,r:PanelRect,tracked:Boolean=false,ring:PanelRect=r,radius:Float=5f) {
   focus+=target
   if (tracked) positions[target]=r.copy(y=r.y-body.y+dy)
   if (accepting && (f.clip==null || r.intersects(body))) {
    f.action(target,r)
    if (state.settingsFocus==target) f.stroke(ring,radius,1f,focusRing)
   }
  }
  fun text(s:String,x:Float,y:Float,size:Float,maxW:Float,color:Int=ink,medium:Boolean=false) {
   f.label(s,x,y,size,maxW,color,medium,lineCenter=true)
  }

  f.shadow(panel.copy(y=4f),15f,7f,theme.modalShadow)
  f.glass(panel,15f,theme.modalGlass)
  f.fill(panel,15f,theme.modalFill)
  f.stroke(panel,15f,0.75f,theme.modalStroke)

  val icon=PanelRect(inset+3f,9f,23f,23f)
  if (!ModuleIcons.draw(f,icon,function.id,6f,.55f)) {
   val color=categoryColors[function.category.ordinal%categoryColors.size]
   f.gradient(icon,6f,blend(color,white,0.14f),color)
   f.stroke(icon,6f,0.55f,theme.modalIconStroke)
   ClickSymbols.section(f,icon.x+5.4f,icon.y+5.4f,function.category,white,12.2f)
  }
  val titleX=icon.right+8f
  val titleMax=w-titleX-inset
  text(name,titleX,15f,1.08f,titleMax,ink,true)
  text(tr(function.category.name,function.category.title),titleX,26.8f,0.78f,titleMax,subdued)
  for ((i,line) in descLines.withIndex()) text(line,inset+3f,40f+i*10.4f,0.82f,inner-6f,subdued)

  f.clip=body
  fun group(top:Float,height:Float) {
   val r=PanelRect(body.x,body.y+top-dy,body.w,height)
   if (height>0f && r.intersects(body)) {
    f.fill(r,8f,theme.groupFill)
    f.stroke(r,8f,0.55f,theme.groupStroke)
   }
  }
  group(0f,generalH)
  if (settings.isNotEmpty()) {
   val sectionY=body.y+generalH-dy
   text(tr("settings","Settings"),body.x+pad,sectionY+10.3f,0.8f,contentW,subdued,true)
   group(groupStart,total-groupStart)
  }
  for (row in rows) {
   val r=PanelRect(body.x,body.y+row.top-dy,body.w,row.height)
   val setting=row.setting
   val labelX=r.x+pad
   val mid=r.y+r.h*0.5f
   val visible=r.intersects(body)
   if (visible && row.top>0f && row.top!=groupStart) f.fill(PanelRect(labelX,r.y,r.w-pad*2f,0.5f),0f,hairline)
   if (setting==null) {
    if (row.general==General.enabled) {
     val target=ClickTarget.Toggle(function)
     val control=PanelRect(r.right-pad-23f,mid-6.5f,23f,13f)
     val value=enabledSpring.step(if (function.enabled) 1f else 0f,dt)
     if (visible) {
      text(tr("enabled","Enabled"),labelX,mid,0.88f,contentW-32f)
      SettingsControls.toggle(f,control,value,hot(target,r),accent)
     }
     action(target,r,true,control.copy(x=control.x-1f,y=control.y-1f,w=control.w+2f,h=control.h+2f),7f)
     continue
    }
    val target=ClickTarget.Bind(function)
    val binding=if (state.capturing===function) tr("capture","Press a key") else state.bindings[function].orEmpty().ifBlank { tr("unbound","None") }
    val capW=(f.width(binding,0.83f)+17f).coerceIn(31f,controlsW)
    val cap=PanelRect(r.right-pad-capW,mid-7.5f,capW,15f)
    if (visible) {
     text(tr("shortcut","Keyboard shortcut"),labelX,mid,0.87f,cap.x-labelX-6f)
     SettingsControls.shortcut(f,cap,binding,hot(target,cap),if (state.capturing===function) focusRing else ink)
    }
    action(target,cap,true)
    continue
   }

   if (visible) {
    val labelW=labelWidth(setting)
    val y=if (setting is ColorSetting || row.lines.isNotEmpty()) r.y+8.5f else mid
    text(localized(function,setting,"",setting.label),labelX,y,0.87f,labelW)
    for ((i,line) in row.lines.withIndex()) text(line,labelX,y+10.2f+i*9f,0.76f,labelW,subdued)
   }
   when (setting) {
    is BooleanSetting -> {
     val target=ClickTarget.SettingToggle(setting)
     val control=PanelRect(r.right-pad-23f,mid-6.5f,23f,13f)
     val value=toggles.getOrPut(setting) { MotionSpring(if (setting.value) 1f else 0f,0.18f) }.step(if (setting.value) 1f else 0f,dt)
     if (visible) SettingsControls.toggle(f,control,value,hot(target,r),accent)
     action(target,r,true,control.copy(x=control.x-1f,y=control.y-1f,w=control.w+2f,h=control.h+2f),7f)
    }
    is FloatSetting -> {
     val target=ClickTarget.SettingSlider(setting)
     val track=PanelRect(r.right-pad-80f,mid-7f,80f,14f)
     val number=formatNumber(setting)
     val control=PanelRect(track.x+1f,track.y,track.w,track.h)
     val motion=if (movingSlider===setting) sliderMotion.step(setting.fraction,heldSlider===setting,dt) else SliderThumbPose()
     if (movingSlider===setting && heldSlider==null && motion.press==0f) movingSlider=null
     if (visible) {
      f.label(number,track.x-31f,mid,0.80f,29f,subdued,centered=true,lineCenter=true)
      SettingsControls.slider(f,control,setting.fraction,hot(target,control),accent,motion)
      sliders[target]=control
     }
     action(target,control,true,radius=7f)
    }
    is ChoiceSetting -> {
     val target=ClickTarget.SettingChoice(setting)
     val value=setting.options.firstOrNull { it.id==setting.value }?.let { localized(function,setting,".option."+it.id,it.label) } ?: setting.value
     val control=PanelRect(r.right-pad-controlsW,mid-8f,controlsW,16f)
     if (visible) SettingsControls.choice(f,control,value,hot(target,control),ink)
     action(target,control,true)
     if (state.choiceMenu===setting && control.intersects(body)) {
      val y=max(control.y,body.y)
      val bottom=min(control.bottom,body.bottom)
      choiceAnchor=PanelRect(f.ox+control.x*scale,f.oy+y*scale,control.w*scale,(bottom-y)*scale)
     }
    }
    is ColorSetting -> {
     val lines=palette(setting).chunked(8)
     for ((i,line) in lines.withIndex()) {
      val paletteW=16f*line.size
      val palette=PanelRect(labelX,r.bottom-7f-17f*(lines.size-i),paletteW,15f)
      val cells=SettingsControls.paletteRects(palette,line.size)
      val highlighted=if (!visible || !accepting || !body.contains(mx,my)) -1 else cells.indexOfFirst { it.contains(mx,my) }
      if (visible) SettingsControls.palette(f,palette,line,setting.value,highlighted)
      for ((j,rect) in cells.withIndex()) action(ClickTarget.SettingColor(setting,line[j]),rect,true,radius=5f)
     }
    }
   }
  }
  f.clip=null
  if (maxScroll>0f) {
   val thumb=max(9f,body.h*body.h/total)
   f.fill(PanelRect(body.right+2f,body.y+(body.h-thumb)*dy/maxScroll,2.4f,thumb),1.2f,theme.modalScrollThumb)
  }
  val rowY=h-24f
  val doneText=tr("done","Done")
  val doneW=(f.width(doneText,0.91f)+17f).coerceAtLeast(44f)
  val done=PanelRect(w-inset-doneW,rowY,doneW,17f)
  val button=ClickTarget.SettingsDone
  f.fill(done,done.h*0.5f,blend(accent,0xff329aff.toInt(),hot(button,done)*0.28f))
  f.label(doneText,done.x+3f,done.y+done.h*0.5f,0.91f,done.w-6f,white,true,true,lineCenter=true)
  action(button,done,radius=8.5f)
  if (function.settings.isNotEmpty()) {
   val resetText=tr("reset","Reset")
   val reset=PanelRect(inset,rowY,(f.width(resetText,0.85f)+15f).coerceIn(45f,97f),17f)
   val target=ClickTarget.SettingsReset
   f.fill(reset,reset.h*0.5f,blend(theme.resetFill,theme.resetHover,hot(target,reset)))
   f.label(resetText,reset.x+3f,reset.y+reset.h*0.5f,0.85f,reset.w-6f,ink,centered=true,lineCenter=true)
   action(target,reset,radius=8.5f)
  } else {
   f.label(tr("settingsEmpty","No additional settings"),inset+1f,rowY+8.5f,0.77f,done.x-inset-8f,subdued,lineCenter=true)
  }
  snapshot=Snapshot(f,panel,body,if (accepting) focus else emptyList(),positions,sliders,desired,maxScroll,accepting)
  choiceMenu.frame(width,height,pointerX,pointerY,state,f,choiceAnchor,dt)
 }

 fun paint(canvas:Render2D) {
  snapshot?.frame?.paint(canvas)
  choiceMenu.paint(canvas)
 }

 fun hit(x:Float,y:Float):ClickTarget? {
  if (choiceMenu.active) return choiceMenu.hit(x,y)
  val s=snapshot ?: return null
  if (!s.accepting) return null
  val f=s.frame
  return f.hit(x,y) ?: if (!s.panel.contains((x-f.ox)/f.scale,(y-f.oy)/f.scale)) ClickTarget.SettingsDismiss else null
 }

 fun canScroll(x:Float,y:Float):Boolean {
  if (choiceMenu.active) return false
  val s=snapshot ?: return false
  val f=s.frame
  return s.accepting && s.viewport.contains((x-f.ox)/f.scale,(y-f.oy)/f.scale)
 }

 fun reveal(target:ClickTarget):Float {
  val s=snapshot ?: return 0f
  val r=s.positions[target] ?: return s.scroll
  return when {
   r.y<s.scroll -> r.y-2f
   r.bottom>s.scroll+s.viewport.h -> r.bottom-s.viewport.h+2f
   else -> s.scroll
  }.coerceIn(0f,s.maxScroll)
 }

 fun fraction(target:ClickTarget.SettingSlider,screenX:Float):Float? {
  if (choiceMenu.active) return null
  val s=snapshot ?: return null
  val rect=s.sliders[target] ?: return null
  if (!s.accepting) return null
  return SettingsControls.fraction(rect,(screenX-s.frame.ox)/s.frame.scale)
 }

 companion object {
  private val white=0xffffffff.toInt()
  private val categoryColors=intArrayOf(0xff3279bd.toInt(),0xff7c8595.toInt(),0xffa75bb4.toInt(),0xff458b6d.toInt(),0xff6f747e.toInt())
  private val wordBreak=Regex("\\s+")
  private fun tr(k:String,d:String)=Component.translatableWithFallback("aperture.gui."+k,d).string
  private fun localized(fn:Function,s:Setting<*>,suffix:String,fallback:String)=Component.translatableWithFallback("aperture.setting."+fn.id+"."+s.id+suffix,fallback).string
  private fun palette(s:ColorSetting):List<Int> = if (s.value in s.palette) s.palette else s.palette+s.value
  private fun formatNumber(s:FloatSetting):String {
   val digits=max(s.min.toBigDecimal().stripTrailingZeros().scale(),s.step.toBigDecimal().stripTrailingZeros().scale()).coerceIn(0,6)
   return s.value.toBigDecimal().setScale(digits,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
  }

  private fun wrap(f:ClickGuiFrame,value:String,size:Float,width:Float,maxLines:Int):List<String> {
   val words=value.trim().split(wordBreak).filter { it.isNotEmpty() }
   if (words.isEmpty()) return emptyList()
   val result=ArrayList<String>(maxLines)
   var line=""
   for ((i,word) in words.withIndex()) {
    val next=if (line.isEmpty()) word else "$line $word"
    if (line.isNotEmpty() && f.width(next,size)>width && result.size<maxLines-1) {
     result+=line
     line=word
    } else line=next
    if (result.size==maxLines-1 && i<words.lastIndex) {
     result+=line+" "+words.subList(i+1,words.size).joinToString(" ")
     return result
    }
   }
   if (line.isNotEmpty()) result+=line
   return result
  }
 }
}
