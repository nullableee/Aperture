package why.nully.cry.client.appkit.views

import net.minecraft.network.chat.Component
import why.nully.cry.client.appkit.controls.ClickSymbols
import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.settings.ChoiceSetting
import why.nully.cry.client.graphics.animation.MotionEase
import why.nully.cry.client.graphics.animation.MotionTween
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.UiMotion
import why.nully.cry.client.graphics.rendering.Render2D
import kotlin.math.max
import kotlin.math.min

internal class ChoiceMenuView {
 private data class Snapshot(val frame:ClickGuiFrame,val panel:PanelRect,val viewport:PanelRect,val setting:ChoiceSetting,
  val desired:Float,val maxScroll:Float,val accepting:Boolean,val targets:List<ClickTarget>)

 private val open=MotionTween(0f,0.17f,MotionEase.outCubic)
 private val scroll=MotionSpring(0f,0.15f)
 private var current:ChoiceSetting?=null
 private var anchor:PanelRect?=null
 private var snapshot:Snapshot?=null
 private var focus:String?=null
 private var activeFunction:Function?=null
 private var hover:String?=null
 val active get()=current!=null
 val maxScroll get()=snapshot?.maxScroll ?: 0f
 val targets:List<ClickTarget> get()=snapshot?.targets.orEmpty()

 fun reset() {
  current=null;anchor=null;snapshot=null;focus=null;activeFunction=null;hover=null
  open.snap(0f);scroll.snap(0f)
 }

 fun frame(width:Int,height:Int,pointerX:Float,pointerY:Float,state:ClickGuiState,modal:ClickGuiFrame,trigger:PanelRect?,dt:Float) {
  val requested=state.choiceMenu?.takeUnless { state.settingsClosing || state.closing || state.settings?.settings?.contains(it)!=true }
  if (state.settings!==activeFunction) reset()
  if (requested!=null && trigger!=null && requested!==current) {
   reset();current=requested;activeFunction=state.settings
   scroll.snap(state.choiceScroll.takeIf(Float::isFinite) ?: 0f)
  }
  val setting=current ?: return
  val function=activeFunction ?: return
  val accepting=requested===setting && trigger!=null
  if (accepting) {
   anchor=trigger
   focus=state.choiceFocus ?: setting.value
  }
  val bounds=anchor ?: run { reset();return }
  val t=open.step(if (accepting) 1f else 0f,dt)
  if (!accepting && open.settled) { reset();return }
  if (width<=8 || height<=8) { reset();return }
  val margin=minOf(6f,width*0.08f,height*0.08f)
  val gap=2f*modal.scale
  val roomW=width-2f*margin
  val roomH=height-2f*margin
  val labels=setting.options.map { Component.translatableWithFallback("aperture.setting."+function.id+"."+setting.id+".option."+it.id,it.label).string }
  val nominalW=maxOf(94f,labels.maxOfOrNull { modal.width(it,0.90f) }?.plus(28f) ?: 94f)
  val baseScale=minOf(modal.scale,roomH/(rowHeight+2f*padding),roomW/48f)
  val availableBelow=(height-margin-bounds.bottom-gap).coerceAtLeast(0f)
  val availableAbove=(bounds.y-margin-gap).coerceAtLeast(0f)
  val preferredH=(setting.options.size*rowHeight+2f*padding)*baseScale
  val above=availableBelow<preferredH && availableAbove>availableBelow
  val room=(if (above) availableAbove else availableBelow).coerceAtLeast((rowHeight+2f*padding)*baseScale).coerceAtMost(roomH)
  val w=min(nominalW,roomW/baseScale)
  val h=min(setting.options.size*rowHeight+2f*padding,room/baseScale)
  val x=(bounds.right-w*baseScale).coerceIn(margin,max(margin,width-margin-w*baseScale))
  val top=(if (above) bounds.y-gap-h*baseScale else bounds.bottom+gap).coerceIn(margin,max(margin,height-margin-h*baseScale))
  val shrink=if (UiMotion.reduced) 1f else 0.96f+0.04f*t
  val scale=baseScale*shrink
  val y=if (above) top+h*(baseScale-scale) else top
  val f=ClickGuiFrame(x+w*(baseScale-scale),y,scale,t,colors=modal.colors)
  f.dimColor=0
  val panel=PanelRect(0f,0f,w,h)
  val body=PanelRect(padding,padding,w-2f*padding,h-2f*padding)
  val maxScroll=(setting.options.size*rowHeight-body.h).coerceAtLeast(0f)
  val desired=if (accepting) state.choiceScroll.takeIf(Float::isFinite)?.coerceIn(0f,maxScroll) ?: 0f else snapshot?.desired?.coerceIn(0f,maxScroll) ?: 0f
  val offset=scroll.step(desired,dt).coerceIn(0f,maxScroll)
  val theme=f.colors
  val px=(pointerX-f.ox)/scale
  val py=(pointerY-f.oy)/scale
  hover=if (accepting && body.contains(px,py)) setting.options.getOrNull(((py-body.y+offset)/rowHeight).toInt())?.id else null
  val highlight=focus
  f.shadow(panel.copy(y=2.5f),9f,4.5f,theme.menuShadow)
  f.glass(panel,9f,theme.choiceGlass)
  f.stroke(panel,9f,0.65f,theme.menuStroke)
  f.clip=body
  val rowW=body.w-if (maxScroll>0f) 4f else 0f
  val rowTargets=ArrayList<ClickTarget>(setting.options.size)
  for ((index,option) in setting.options.withIndex()) {
   val target=ClickTarget.SettingChoiceOption(setting,option.id)
   rowTargets+=target
   val r=PanelRect(body.x,body.y+index*rowHeight-offset,rowW,rowHeight)
   if (!r.intersects(body)) continue
   val highlighted=option.id==highlight
   if (highlighted) f.fill(r.inset(0.7f),5.5f,theme.choiceHighlight)
   else if (option.id==hover) f.fill(r.inset(0.7f),5.5f,theme.menuHover)
   val ink=if (highlighted) theme.choiceHighlightedInk else theme.ink
   if (option.id==setting.value) ClickSymbols.check(f,r.x+4f,r.y+(r.h-9f)*0.5f,9f,ink)
   f.label(labels[index],r.x+17f,r.y+r.h*0.5f,0.90f,r.w-22f,ink,lineCenter=true)
   if (accepting) f.action(target,r)
  }
  f.clip=null
  if (maxScroll>0f) {
   val thumb=max(9f,body.h*body.h/(setting.options.size*rowHeight)).coerceAtMost(body.h)
   f.fill(PanelRect(body.right-2.6f,body.y+(body.h-thumb)*offset/maxScroll,2.2f,thumb),1.1f,theme.modalScrollThumb)
  }
  snapshot=Snapshot(f,panel,body,setting,desired,maxScroll,accepting,if (accepting) rowTargets else emptyList())
 }

 fun paint(canvas:Render2D) {
  val frame=snapshot?.frame ?: return
  if (frame.alpha<=0f) return
  canvas.refreshBackdrop()
  frame.paint(canvas)
 }

 fun hit(x:Float,y:Float):ClickTarget {
  val s=snapshot
  return if (s?.accepting==true) s.frame.hit(x,y) ?: ClickTarget.SettingChoiceDismiss else ClickTarget.SettingChoiceDismiss
 }

 fun canScroll(x:Float,y:Float):Boolean {
  val s=snapshot ?: return false
  return s.accepting && s.maxScroll>0f && s.panel.contains((x-s.frame.ox)/s.frame.scale,(y-s.frame.oy)/s.frame.scale)
 }

 fun reveal(id:String):Float {
  val s=snapshot ?: return 0f
  val index=s.setting.options.indexOfFirst { it.id==id }
  if (index<0) return s.desired
  val top=index*rowHeight
  return when {
   top<s.desired -> top
   top+rowHeight>s.desired+s.viewport.h -> top+rowHeight-s.viewport.h
   else -> s.desired
  }.coerceIn(0f,s.maxScroll)
 }

 companion object {
  private const val rowHeight=20f
  private const val padding=4f
 }
}
