package why.nully.cry.client.appkit.views

import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import why.nully.cry.client.appkit.controls.ClickSymbols
import why.nully.cry.client.appkit.controls.ModuleIcons
import why.nully.cry.client.appkit.controls.SpotlightSymbols
import why.nully.cry.client.appkit.spotlight.SpotlightMode
import why.nully.cry.client.appkit.spotlight.SpotlightViewOption
import why.nully.cry.client.appkit.spotlight.SpotlightUtilities
import why.nully.cry.client.appkit.spotlight.SpotlightIndex
import why.nully.cry.client.appkit.spotlight.SpotlightInline
import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.appkit.layout.SettingsWindow
import why.nully.cry.client.core.functions.Category
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.graphics.animation.MotionCaretBlink
import why.nully.cry.client.graphics.animation.MotionClock
import why.nully.cry.client.graphics.animation.MotionEase
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.MotionTween
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.graphics.rendering.text.MsdfWeight
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class ClickGuiView {
 private data class Item(val function:Function,val name:String,val detail:String,val key:String,val category:String)
 private data class Ranked(val item:Item,val score:Int)
 private data class Group(val title:String,val rect:PanelRect)
 private data class InlineOffer(val query:String,val suffix:String,val target:ClickTarget)
 internal data class WindowBounds(val x:Float,val y:Float,val width:Float,val height:Float,val radius:Float,val shadowSigma:Float,val shadowOffset:Float) {
  fun contains(px:Float,py:Float):Boolean {
   if (px<x || px>=x+width || py<y || py>=y+height) return false
   val dx=max(0f,radius-min(px-x,x+width-px))
   val dy=max(0f,radius-min(py-y,y+height-py))
   val r2=radius*radius
   return if (radius>=min(width,height)*0.499f) dx*dx+dy*dy<=r2 else dx*dx*dx*dx+dy*dy*dy*dy<=r2*r2
  }
 }
 private val details=SettingsModal()
 private val clock=MotionClock()
 private val open=MotionTween(0f,0.22f,MotionEase.outCubic)
 private val widthMotion=MotionSpring(SettingsWindow.baseWidth,0.24f,1f)
 private val heightMotion=MotionSpring(0f,0.24f,1f)
 private val selectionMotion=MotionSpring(0f,0.21f,1f)
 private val scrollSpring=MotionSpring(0f,0.19f)
 private val hovers=HashMap<ClickTarget,MotionTween>()
 private val toggles=HashMap<Function,MotionSpring>()
 @Volatile private var layer:ClickGuiFrame?=null
 @Volatile private var menuLayer:ClickGuiFrame?=null
 private var menuBounds:PanelRect?=null
 @Volatile internal var windowBounds:WindowBounds?=null
  private set
 private var presentationActive=false
 private var viewport=PanelRect(0f,0f,0f,0f)
 private var offset=0f
 private var desiredScroll=0f
 private var resultRows=emptyMap<Function,PanelRect>()
 private var utilityRows=emptyMap<String,PanelRect>()
 private var compactSurface=false
 private var compactRects=emptyList<PanelRect>()
 private var lastMode=SpotlightMode.search
 private var lastQuery=""
 private val caretBlink=MotionCaretBlink()
 private var caretBlinkQuery=""
 private var caretBlinkMode=SpotlightMode.search
 private var caretBlinkIndex=0
 private var caretBlinkSelection=0
 private var lastViewOption=SpotlightViewOption.detailed
 private var inlineOffer:InlineOffer?=null
 var gridColumns=1
  private set
 var utilityResults:List<SpotlightUtilities.Entry> = emptyList()
  private set
 private var ready=false
 val offsetX=0f
 val offsetY=0f
 var results:List<Function> = emptyList()
  private set
 private var baseTargets:List<ClickTarget> = emptyList()
 val targets:List<ClickTarget> get()=if (presentationActive) emptyList() else if (details.active) details.targets else baseTargets
 var maxScroll=0f
  private set
 val choiceMenuActive:Boolean get()=details.choiceMenuActive
 val choiceMaxScroll:Float get()=details.choiceMaxScroll
 fun revealChoice(optionId:String):Float=details.revealChoice(optionId)
 fun canScrollChoice(x:Float,y:Float):Boolean=!presentationActive && details.canScrollChoice(x,y)
 val settingsMaxScroll:Float get()=details.maxScroll
 val settingsClosed:Boolean get()=details.closed
 val settingsActive:Boolean get()=details.active
 var closed=false
  private set

 fun matching(functions:List<Function>,bindings:Map<Function,String>,query:String):List<Function> =
  matchedItems(functions,bindings,query).map { it.function }

 fun matching(functions:List<Function>,bindings:Map<Function,String>,query:String,mode:SpotlightMode):List<Function> =
  matching(functions,bindings,query,mode,null)

 fun matching(functions:List<Function>,bindings:Map<Function,String>,query:String,mode:SpotlightMode,category:Category?):List<Function> =
  matching(functions,bindings,query,mode,category,SpotlightViewOption.default(mode))

 fun matching(functions:List<Function>,bindings:Map<Function,String>,query:String,mode:SpotlightMode,category:Category?,viewOption:SpotlightViewOption):List<Function> =
  matchedItems(functions,bindings,query,mode,category,viewOption).map { it.function }

 private fun matchedItems(functions:List<Function>,bindings:Map<Function,String>,query:String,mode:SpotlightMode=SpotlightMode.settings,category:Category?=null,viewOption:SpotlightViewOption=SpotlightViewOption.default(mode)):List<Item> {
  if (mode==SpotlightMode.actions || mode==SpotlightMode.history || (mode==SpotlightMode.search && (query.isBlank() || SpotlightIndex.isCommand(query)))) return emptyList()
  val term=normalized(query).trim()
  val words=term.split(whitespace).filter(String::isNotBlank)
  val entries=functions.asSequence().filter { it.id!="clickgui" && (mode!=SpotlightMode.modules || category==null || it.category==category) && (mode!=SpotlightMode.settings || viewOption!=SpotlightViewOption.enabled || it.enabled) }.map { fn ->
   Item(fn,name(fn),tr(slug(fn)+".description",fn.description.ifBlank { title(fn.category) }),
    bindings[fn]?.takeIf(String::isNotBlank) ?: tr("unbound","None"),title(fn.category))
  }
  if (words.isEmpty()) return entries.sortedWith(compareBy<Item> { it.function.category.ordinal }.thenBy { normalized(it.name) }.thenBy { it.function.id }).toList()
  return entries.mapNotNull { item->score(item,term,words)?.let { Ranked(item,it) } }
   .sortedWith(compareBy<Ranked> { it.score }.thenBy { normalized(it.item.name) }.thenBy { it.item.function.id })
   .map { it.item }.toList().let { if (mode==SpotlightMode.modules) it.sortedBy { item -> item.function.category.ordinal } else it }
 }

 private fun score(item:Item,term:String,words:List<String>):Int? {
  val names=listOf(normalized(item.name),normalized(item.function.name),normalized(item.function.id))
  val category=normalized(item.category)+" "+normalized(item.function.category.name)
  val key=normalized(item.key)
  val details=normalized(item.detail)+" "+normalized(item.function.description)
  if (names.any { it==term }) return 0
  if (names.any { it.startsWith(term) }) return 1
  if (names.any { it.contains(term) }) return 2
  if (key==term) return 3
  var total=8
  for (word in words) {
   total+=when {
    names.any { it.startsWith(word) } -> 1
    names.any { it.contains(word) } -> 3
    key.contains(word) -> 4
    category.contains(word) -> 6
    details.contains(word) -> 9
    else -> return null
   }
  }
  return total
 }

 fun frame(width:Int,height:Int,pointerX:Float,pointerY:Float,state:ClickGuiState,now:Long=System.nanoTime()) {
  val dt=clock.tick(now).coerceAtMost(0.10f)
  presentationActive=state.presentationActive
  inlineOffer=null
  val explicit=state.presentationVisibility?.takeIf(Float::isFinite)?.coerceIn(0f,1f)
  val visibility=if (explicit!=null) open.snap(explicit) else open.step(if (state.closing) 0f else 1f,dt)
  closed=state.closing && open.settled && visibility<=0f
  details.frame(width,height,pointerX,pointerY,state,now)
  if (width<=12 || height<=12) {
   layer=null;menuLayer=null;menuBounds=null;windowBounds=null;baseTargets=emptyList();resultRows=emptyMap();utilityRows=emptyMap();results=emptyList();utilityResults=emptyList();maxScroll=0f;return
  }
  val mode=state.mode
  val query=state.query
  val idle=mode==SpotlightMode.search && query.isBlank()
  val modules=mode==SpotlightMode.modules
  val grid=modules && state.viewOption==SpotlightViewOption.grid
  val compactRows=(mode==SpotlightMode.search || mode==SpotlightMode.actions) && state.viewOption==SpotlightViewOption.compact
  gridColumns=if (grid) SettingsWindow.columns else 1
  val items=matchedItems(state.functions,state.bindings,query,mode,state.moduleCategory,state.viewOption)
  val indexHits=SpotlightIndex.entries(state.functions,state.quickKeys,mode,query,state.viewOption)
  val indexed=indexHits.map { it.entry }
  val ordinary=if (SpotlightIndex.isCommand(query) && (mode==SpotlightMode.search || mode==SpotlightMode.actions)) emptyList()
   else SpotlightUtilities.entries(mode,query,Minecraft.getInstance()?.languageManager?.selected=="ru_ru",state.viewOption)
  val utilities=indexed+ordinary
  val matches=items.map { it.function }
  val explicitUtility=utilities.firstOrNull { it.id==state.selectedUtility }
  val explicitModule=items.firstOrNull { it.function===state.selectedResult }
  val selectedEntry=explicitModule ?: if (explicitUtility==null && indexed.isEmpty()) items.firstOrNull() else null
  val selectedUtility=explicitUtility ?: if (selectedEntry==null) utilities.firstOrNull() else null
  val selectedFn=selectedEntry?.function
  val selectedId=selectedUtility?.id
  val changed=matches!=results || utilities.map { it.id }!=utilityResults.map { it.id } || mode!=lastMode || query!=lastQuery || state.viewOption!=lastViewOption
  results=matches
  utilityResults=utilities
  lastMode=mode;lastQuery=query;lastViewOption=state.viewOption
  if (changed) hovers.keys.removeIf { target -> target is ClickTarget.Utility && utilities.none { it.id==target.id } }
  val rowHeight=if (compactRows) 26f else SettingsWindow.rowHeight
  val targetWidth=if (grid) SettingsWindow.gridWidth else SettingsWindow.baseWidth
  if (!ready) widthMotion.snap(targetWidth)
  val panelWidth=widthMotion.step(targetWidth,dt).coerceIn(SettingsWindow.baseWidth,SettingsWindow.gridWidth)
  val bodyX=13f
  val bodyWidth=panelWidth-bodyX*2f
  val bodyTop=if (modules) SettingsWindow.gridBodyTop else SettingsWindow.bodyTop
  val groups=ArrayList<Group>()
  val moduleRects=LinkedHashMap<Function,PanelRect>()
  val utilityRects=LinkedHashMap<String,PanelRect>()
  var cursor=bodyTop
  fun group(title:String) {
   groups+=Group(title,PanelRect(bodyX+5f,cursor,bodyWidth-10f,SettingsWindow.groupHeight))
   cursor+=SettingsWindow.groupHeight
  }
  if (grid) {
   val cellWidth=bodyWidth/SettingsWindow.columns
   for ((i,entry) in items.withIndex()) {
    moduleRects[entry.function]=PanelRect(bodyX+(i%SettingsWindow.columns)*cellWidth,cursor+(i/SettingsWindow.columns)*SettingsWindow.gridHeight,cellWidth,SettingsWindow.gridHeight)
   }
   cursor+=((items.size+SettingsWindow.columns-1)/SettingsWindow.columns)*SettingsWindow.gridHeight
  } else {
   if (indexed.isNotEmpty()) {
    group(if (indexed.first().id.startsWith("index.setting:")) tr("spotlight.index.settings","Module settings") else tr("spotlight.index.quickKeys","Quick Keys"))
    for (entry in indexed) {
     utilityRects[entry.id]=PanelRect(bodyX,cursor,bodyWidth,rowHeight)
     cursor+=rowHeight
    }
    if (items.isNotEmpty() || ordinary.isNotEmpty()) cursor+=3f
   }
   if (items.isNotEmpty()) {
    group(if (mode==SpotlightMode.settings) tr("spotlight.settings","Module Settings") else tr("spotlight.modules","Modules"))
    for (entry in items) {
     moduleRects[entry.function]=PanelRect(bodyX,cursor,bodyWidth,rowHeight)
     cursor+=rowHeight
    }
   }
   if (ordinary.isNotEmpty()) {
    if (items.isNotEmpty()) cursor+=3f
    group(if (mode==SpotlightMode.history) tr("spotlight.history","Recent Searches") else tr("spotlight.actions","Quick Actions"))
    for (entry in ordinary) {
     utilityRects[entry.id]=PanelRect(bodyX,cursor,bodyWidth,rowHeight)
     cursor+=rowHeight
    }
   }
  }
  resultRows=moduleRects
  utilityRows=utilityRects
  val total=(cursor-bodyTop).coerceAtLeast(rowHeight)
  val desiredHeight=if (idle) SettingsWindow.headerHeight else SettingsWindow.contentHeight(total,modules)
  val maxHeight=SettingsWindow.maxGridHeight
  if (!ready) heightMotion.snap(desiredHeight)
  if (changed || !ready) scrollSpring.snap(0f)
  ready=true
  val h=heightMotion.step(desiredHeight,dt).coerceIn(SettingsWindow.headerHeight,maxHeight)
  val expansion=((h-SettingsWindow.headerHeight)/34f).coerceIn(0f,1f)
  val scaleProgress=state.presentationScaleProgress?.takeIf(Float::isFinite)?.coerceIn(-0.15f,1.15f) ?: visibility
  val layout=SettingsWindow(width,height,scaleProgress,h,maxHeight,panelWidth,modules)
  val f=ClickGuiFrame(layout.ox,layout.oy,layout.scale,visibility,optical=true)
  val theme=f.colors
  val ink=theme.ink
  val subdued=theme.subdued
  val accent=theme.accent
  val focusRing=theme.focusRing
  val hairline=theme.hairline
  val radius=min(layout.radius,h*0.5f)
  windowBounds=WindowBounds(f.ox,f.oy,layout.w*f.scale,h*f.scale,radius*f.scale,layout.shadowSigma*f.scale,layout.shadowOffset*f.scale)
  f.dimColor=0
  val mx=(pointerX-f.ox)/f.scale
  val my=(pointerY-f.oy)/f.scale
  val w=layout.w
  val interactive=!details.active && !presentationActive
  val panel=PanelRect(0f,0f,w,h)
  val tabs=ArrayList<ClickTarget>(items.size*3+utilities.size+6)
  fun over(t:ClickTarget,r:PanelRect,allow:Boolean=true):Float {
   val hot=interactive && allow && r.contains(mx,my) && f.clip?.contains(mx,my)!=false
   return hovers.getOrPut(t) { MotionTween(0f,0.12f,MotionEase.outCubic) }.step(if (hot) 1f else 0f,dt)
  }
  fun action(t:ClickTarget,r:PanelRect) { tabs+=t;f.action(t,r) }
  fun focus(t:ClickTarget,r:PanelRect,rad:Float) {
   if (interactive && state.focus==t) f.stroke(r,rad,0.8f,focusRing)
  }

  compactSurface=h<=SettingsWindow.headerHeight+0.5f
  compactRects=listOf(layout.search)+layout.modeButtons
  if (!compactSurface) {
   f.shadow(PanelRect(0f,layout.shadowOffset,w,h),radius,layout.shadowSigma,theme.panelShadow)
   f.glass(panel,radius,theme.paletteGlass)
   f.stroke(panel,radius,0.55f,theme.panelBorder)
  }
  if (compactSurface) for (r in compactRects) {
   val rad=r.h*0.5f
   f.shadow(PanelRect(r.x,r.y+1.5f,r.w,r.h),rad,2.4f,theme.pillShadow)
   f.glass(r,rad,theme.pillGlass)
   f.stroke(r,rad,0.55f,theme.pillBorder)
  }

  val field=if (compactSurface) layout.search else layout.header
  val fieldHover=over(ClickTarget.Search,field)
  val editX=field.x+39f
  val editY=field.y+field.h*0.5f
  val trailing=if (compactSurface) 0f else 31f
  val available=field.right-editX-trailing-if (query.isEmpty()) 8f else 24f
  val suggestion=if (query.isBlank() || state.modeMenuOpen || details.active) null else when {
   selectedEntry!=null -> SpotlightInline.module(selectedEntry.name)
   selectedUtility!=null -> SpotlightInline.utility(selectedUtility,indexHits.firstOrNull { it.entry.id==selectedUtility.id }?.action,mode)
   else -> null
  }
  val suffix=if (state.searchFocused) SpotlightInline.suffix(query,state.caret,state.selection,suggestion) else null
  val typedWidth=f.width(query,1.74f)
  val completedWidth=typedWidth+(suffix?.let { f.width(it,1.74f) } ?: 0f)
  val actionText=suggestion?.let { "— "+it.action }
  val chipWidth=if (actionText==null) 0f else (f.width(actionText,1.04f)+31f).coerceIn(58f,142f)
  val chip=if (actionText!=null && typedWidth+chipWidth+8f<=available) {
   val left=editX+min(completedWidth+7f,available-chipWidth)
   PanelRect(left,editY-10f,chipWidth,20f)
  } else null
  val editWidth=if (chip==null) available else chip.x-editX-5f
  val shownSuffix=suffix?.takeIf { typedWidth+max(2f,f.width(String(Character.toChars(it.codePointAt(0))),1.74f))<=editWidth }
  if (chip!=null && actionText!=null && suggestion!=null) {
   f.fill(chip,9f,theme.chipBackground)
   f.label(actionText,chip.x+8f,editY,1.04f,chip.w-29f,subdued,lineCenter=true)
   val icon=PanelRect(chip.right-20f,editY-8f,16f,16f)
   if (selectedFn==null || !ModuleIcons.draw(f,icon,selectedFn.id,4f,.35f)) {
    val tint=selectedFn?.let { moduleColors[it.category.ordinal] } ?: utilityColor(suggestion.icon)
    f.gradient(icon,4f,blend(tint,theme.tileInk,0.12f),blend(tint,theme.chipTileBottom,0.24f))
    f.stroke(icon,4f,0.35f,theme.chipTileStroke)
    if (selectedFn!=null) ClickSymbols.section(f,icon.x+3.5f,icon.y+3.5f,selectedFn.category,theme.tileInk,9f)
    else SpotlightSymbols.draw(f,icon.x+3.5f,icon.y+3.5f,9f,suggestion.icon,theme.tileInk)
   }
  }
  SpotlightSymbols.draw(f,field.x+13.5f,editY-8f,16f,if (mode==SpotlightMode.search) "search" else mode.name,blend(subdued,ink,fieldHover))
  val placeholder=when (mode) {
   SpotlightMode.search -> tr("spotlight.search","Spotlight Search")
   SpotlightMode.modules -> tr("spotlight.modules","Modules")
   SpotlightMode.settings -> tr("spotlight.settings","Module Settings")
   SpotlightMode.actions -> tr("spotlight.actions","Quick Actions")
   SpotlightMode.history -> tr("spotlight.history","Recent Searches")
  }
  if (query.isEmpty()) f.label(placeholder,editX,editY,1.74f,editWidth,subdued,lineCenter=true,weight=MsdfWeight.regular)
  val caretActive=interactive && state.searchFocused && !state.modeMenuOpen
  val caretChanged=caretBlinkQuery!=query || caretBlinkMode!=mode || caretBlinkIndex!=state.caret || caretBlinkSelection!=state.selection
  val caretOpacity=caretBlink.sample(now,caretActive,caretChanged)
  caretBlinkQuery=query;caretBlinkMode=mode;caretBlinkIndex=state.caret;caretBlinkSelection=state.selection
  f.edit(query,editX,editY,editWidth,if (state.searchFocused) state.caret else 0,
   if (state.searchFocused) state.selection else 0,caretOpacity>0f,
   size=1.74f,color=ink,caretColor=opacity(theme.caret,caretOpacity),selectionColor=theme.selection,lineCenter=true)
  if (shownSuffix!=null) {
   f.complete(shownSuffix,theme.completion)
   val target=selectedFn?.let { ClickTarget.Settings(it) } ?: selectedId?.let { ClickTarget.Utility(it) }
   if (target!=null && !presentationActive) inlineOffer=InlineOffer(query,shownSuffix,target)
  }
  action(ClickTarget.Search,PanelRect(field.x,field.y,field.w-trailing,field.h))
  if (query.isNotEmpty()) {
   val clear=PanelRect(field.right-trailing-25f,editY-11f,22f,22f)
   ClickSymbols.clearSearch(f,clear.x+4f,clear.y+4f,14f,blend(subdued,ink,over(ClickTarget.ClearSearch,clear)))
   focus(ClickTarget.ClearSearch,clear.inset(1f),9f);action(ClickTarget.ClearSearch,clear)
  }
  if (compactSurface) for ((i,buttonMode) in browseModes.withIndex()) {
   val r=layout.modeButtons[i]
   val target=ClickTarget.Mode(buttonMode)
   val hot=over(target,r)
   val selected=mode==buttonMode
   val tint=if (selected) theme.modeSelectedInk else blend(subdued,ink,0.5f+0.5f*hot)
   if (selected) f.fill(r.inset(4f),r.h*0.5f-4f,theme.modeSelectedFill)
   else if (hot>0.005f) f.fill(r.inset(3f),r.h*0.5f-3f,opacity(theme.modeHover,hot))
   val iconSize=16f
   SpotlightSymbols.draw(f,r.x+(r.w-iconSize)*0.5f,r.y+(r.h-iconSize)*0.5f,iconSize,buttonMode.name,tint)
   focus(target,r.inset(3f),r.h*0.5f-3f)
   action(target,r)
  }
  if (!compactSurface) {
   val menu=PanelRect(w-29f,editY-10f,20f,20f)
   val hot=over(ClickTarget.ModeMenu,menu)
   if (state.modeMenuOpen || hot>0.005f) f.fill(menu.inset(-1.5f),11.5f,opacity(theme.moreHover,if (state.modeMenuOpen) 1f else hot))
   SpotlightSymbols.draw(f,menu.x+3f,menu.y+3f,14f,"more",subdued)
   focus(ClickTarget.ModeMenu,menu,10f)
   action(ClickTarget.ModeMenu,menu.inset(-2f))
  }
  val body=layout.body
  viewport=body
  maxScroll=if (idle) 0f else max(0f,total-body.h)
  desiredScroll=state.scroll.coerceIn(0f,maxScroll)
  offset=scrollSpring.step(desiredScroll,dt).coerceIn(0f,maxScroll)
  if (expansion>0.05f && h>SettingsWindow.bodyTop) {
   f.fill(PanelRect(13f,36.7f,w-26f,0.50f),0f,hairline)
   if (modules && h>SettingsWindow.gridBodyTop) {
    val filters=listOf(null)+Category.entries
    val gap=5f
    val cw=(bodyWidth-gap*(filters.size-1))/filters.size
    for ((i,category) in filters.withIndex()) {
     val target=if (category==null) ClickTarget.AllSections else ClickTarget.Section(category)
     val pill=PanelRect(bodyX+i*(cw+gap),44f,cw,16f)
     val selected=state.moduleCategory==category
     val hot=over(target,pill)
     f.fill(pill,5.5f,if (selected) theme.filterSelected else blend(theme.filterFill,theme.filterHover,hot))
     val caption=category?.let(::title) ?: tr("spotlight.all","All")
     f.label(caption,pill.x+3f,pill.y+pill.h*0.5f,0.86f,pill.w-6f,if (selected) ink else subdued,true,true,lineCenter=true)
     focus(target,pill,5.5f);action(target,pill)
    }
    f.fill(PanelRect(bodyX,66f,bodyWidth,0.45f),0f,hairline)
   }
   f.clip=body
   for (g in groups) {
    val r=g.rect.copy(y=g.rect.y-offset)
    if (!r.intersects(body)) continue
    f.label(g.title,r.x,r.y+r.h*0.5f,0.86f,r.w,subdued,true,lineCenter=true,weight=MsdfWeight.semibold)
   }
   val selectedRect=selectedFn?.let(moduleRects::get) ?: selectedId?.let(utilityRects::get)
   if (!ready || changed) selectionMotion.snap(selectedRect?.y ?: bodyTop)
   val moving=selectionMotion.step(selectedRect?.y ?: bodyTop,dt)
   if (!grid && selectedRect!=null) {
    val r=selectedRect.copy(y=moving-offset).inset(0.75f)
    if (r.intersects(body)) f.gradient(r,7f,theme.rowSelectedTop,theme.rowSelectedBottom)
   }
   tabs+=indexed.map { ClickTarget.Utility(it.id) }
   for (entry in items) {
    val fn=entry.function
    val options=ClickTarget.Settings(fn)
    val toggle=ClickTarget.Toggle(fn)
    val bind=ClickTarget.Bind(fn)
    tabs+=options;tabs+=toggle
    if (!grid) tabs+=bind
    val position=moduleRects[fn] ?: continue
    val r=position.copy(y=position.y-offset)
    val on=toggles.getOrPut(fn) { MotionSpring(if (fn.enabled) 1f else 0f,0.18f) }.step(if (fn.enabled) 1f else 0f,dt).coerceIn(0f,1f)
    if (!r.intersects(body)) continue
    val tint=moduleColors[fn.category.ordinal]
    val chosen=selectedFn===fn
    if (grid) {
     val hit=r.inset(2.5f)
     val tile=PanelRect(r.x+(r.w-40f)*0.5f,r.y+10f,40f,40f)
     val indicator=PanelRect(tile.right-12.8f,tile.bottom-12.8f,9f,9f)
     val indicatorHit=indicator.inset(-2f)
     val hot=over(options,hit,!indicatorHit.contains(mx,my))
     f.shadow(PanelRect(tile.x,tile.y+1f,tile.w,tile.h),10f,1.6f,theme.gridShadow)
     if (!ModuleIcons.draw(f,tile,fn.id,10f,.5f)) {
      val base=blend(tint,theme.gridBase,0.65f)
      f.gradient(tile,10f,blend(base,theme.gridTop,0.28f),blend(base,theme.gridBottom,0.20f))
      f.stroke(tile,10f,0.50f,theme.gridStroke)
      ClickSymbols.section(f,tile.x+9f,tile.y+9f,fn.category,theme.tileInk,22f)
     }
     if (chosen || hot>0.005f) f.stroke(tile.inset(-1.4f),11.4f,0.65f,if (chosen) theme.gridSelected else opacity(theme.gridHover,hot))
     val mark=blend(theme.indicatorOff,accent,on)
     f.fill(indicator,indicator.w*0.5f,blend(mark,theme.tileInk,over(toggle,indicatorHit)*0.16f))
     f.stroke(indicator,indicator.w*0.5f,0.6f,theme.indicatorStroke)
     if (on>0.05f) ClickSymbols.check(f,indicator.x+2.1f,indicator.y+2.1f,4.8f,opacity(theme.tileInk,on))
     f.label(entry.name,r.x+3f,r.y+58f,0.87f,r.w-6f,ink,true,true,lineCenter=true)
     if (state.capturing===fn) f.label(tr("capture","Press a key"),r.x+3f,r.y+65f,0.68f,r.w-6f,subdued,false,true,lineCenter=true)
     focus(options,tile.inset(-1.4f),11.4f);focus(toggle,indicatorHit,indicatorHit.w*0.5f)
     f.action(options,hit);f.action(toggle,indicatorHit)
    } else {
     val centerY=r.y+r.h*0.5f
     val arrow=PanelRect(r.right-15f,centerY-4.5f,9f,9f)
     val switch=PanelRect(arrow.x-31f,centerY-6f,23f,12f)
     val switchHit=PanelRect(switch.x-3f,centerY-10f,switch.w+6f,20f)
     val capture=state.capturing===fn
     val keyText=if (capture) tr("capture","Press a key") else entry.key
     val keyW=(f.width(keyText,0.79f,weight=MsdfWeight.semibold)+10f).coerceIn(21f,min(80f,r.w*0.28f))
     val cap=PanelRect(switch.x-keyW-9f,centerY-6.75f,keyW,13.5f)
     val bindHit=PanelRect(cap.x-2f,centerY-10f,cap.w+4f,20f)
     val hot=over(options,r,!bindHit.contains(mx,my) && !switchHit.contains(mx,my))
     if (!chosen && hot>0.005f) f.fill(r.inset(1.6f),6f,opacity(theme.rowHover,hot))
     val tile=PanelRect(r.x+7f,centerY-10f,20f,20f)
     if (!ModuleIcons.draw(f,tile,fn.id,5.2f,.35f)) {
      f.gradient(tile,5.2f,blend(tint,theme.tileTop,0.13f),blend(tint,theme.tileBottom,0.24f))
      f.stroke(tile,5.2f,0.35f,theme.tileStroke)
      ClickSymbols.section(f,tile.x+4.5f,tile.y+4.5f,fn.category,theme.tileInk,11f)
     }
     val nameX=tile.right+8f
     val nameW=cap.x-nameX-7f
     f.label(entry.name,nameX,if (compactRows) centerY else centerY-5.3f,1.02f,nameW,ink,true,lineCenter=true)
     val description=entry.detail.trim().replace('\n',' ')
     val secondary=if (description==entry.category || description.isBlank()) entry.category else entry.category+"  /  "+description
     if (!compactRows) f.label(secondary,nameX,centerY+6.6f,0.79f,nameW,if (chosen) theme.rowSelectedSecondary else subdued,lineCenter=true)
     val bindHot=over(bind,bindHit)
     f.fill(cap,4.4f,if (capture) theme.keyCapture else blend(theme.keyFill,theme.keyHover,bindHot))
     f.stroke(cap,4.4f,0.4f,if (capture) focusRing else theme.keyStroke)
     f.label(keyText,cap.x+3f,centerY,0.79f,cap.w-6f,ink,false,true,lineCenter=true,weight=MsdfWeight.semibold)
     ClickSymbols.toggle(f,switch.x,switch.y,switch.w,switch.h,on,over(toggle,switchHit),accent)
     ClickSymbols.chevron(f,arrow.x,arrow.y,9f,true,blend(subdued,ink,max(if (chosen) 1f else 0f,hot)))
     if (!chosen) focus(options,r.inset(0.8f),7f)
     focus(bind,cap,4.4f);focus(toggle,switchHit,6f)
     f.action(options,r);f.action(bind,bindHit);f.action(toggle,switchHit)
    }
   }
   for (entry in utilities) {
    val target=ClickTarget.Utility(entry.id)
    if (entry !in indexed) tabs+=target
    val position=utilityRects[entry.id] ?: continue
    val r=position.copy(y=position.y-offset)
    if (!r.intersects(body)) continue
    val chosen=entry.id==selectedId
    val hot=over(target,r)
    if (!chosen && hot>0.005f) f.fill(r.inset(1.6f),6f,opacity(theme.rowHover,hot))
    val cy=r.y+r.h*0.5f
    val tile=PanelRect(r.x+7f,cy-10f,20f,20f)
    val tint=utilityColor(entry.icon)
    f.gradient(tile,5.2f,blend(tint,theme.tileInk,0.18f),blend(tint,theme.utilityTileBottom,0.25f))
    f.stroke(tile,5.2f,0.35f,theme.tileStroke)
    SpotlightSymbols.draw(f,tile.x+4.3f,tile.y+4.3f,11.4f,entry.icon,theme.tileInk)
    val nameX=tile.right+8f
    val value=entry.value.orEmpty()
    val valueWidth=if (value.isBlank()) 0f else (f.width(value,1.08f,weight=MsdfWeight.medium)+8f).coerceIn(38f,150f)
    val nameW=r.right-nameX-23f-valueWidth
    f.label(entry.title,nameX,if (compactRows) cy else cy-5.3f,1.02f,nameW,ink,true,lineCenter=true)
    if (!compactRows) f.label(entry.detail,nameX,cy+6.6f,0.79f,nameW,if (chosen) theme.rowSelectedSecondary else subdued,lineCenter=true)
    if (valueWidth>0f) {
     val valueX=r.right-22f-valueWidth
     f.label(value,valueX,cy,1.08f,valueWidth,ink,true,true,lineCenter=true)
    }
    ClickSymbols.chevron(f,r.right-15f,cy-4.5f,9f,true,blend(subdued,ink,max(if (chosen) 1f else 0f,hot)))
    focus(target,r.inset(0.8f),7f)
    f.action(target,r)
   }
   if (items.isEmpty() && utilities.isEmpty() && !idle) {
    val center=body.y+body.h*0.5f
    f.label(if (mode==SpotlightMode.history && query.isBlank()) tr("spotlight.noHistory","No recent searches") else tr("noResults","No matches"),body.x+7f,center-5.5f,1.02f,body.w-14f,ink,true,true,lineCenter=true)
    f.label(if (query.isBlank()) tr("spotlight.emptyHint","Results will appear here.") else if (mode==SpotlightMode.search) tr("spotlight.index.searchHint","Search modules, settings or /qk") else tr("spotlight.searchHint","Try another name or an action."),body.x+7f,center+7.5f,0.80f,body.w-14f,subdued,false,true,lineCenter=true)
   }
   f.clip=null
   if (maxScroll>0f && body.h>0f) {
    val thumb=max(9f,body.h*body.h/total).coerceAtMost(body.h)
    f.fill(PanelRect(w-6.5f,body.y+(body.h-thumb)*offset/maxScroll,3.0f,thumb),1.5f,theme.scrollThumb)
   }
   if (!idle) {
    val footer=layout.footer
    if (footer.y>=bodyTop) {
     f.fill(PanelRect(13f,footer.y-1f,w-26f,0.45f),0f,hairline)
     val feedback=state.feedback
     val hint=if (!feedback.isNullOrBlank()) feedback
      else if (selectedId?.startsWith("index.setting:")==true) tr("spotlight.index.openHint","Enter: Open setting  /  Ctrl+Enter: Toggle module")
      else if (selectedId?.startsWith("index.quick.toggle:")==true) tr("spotlight.index.toggleHint","Enter: Toggle module  /  Ctrl+1–4: Browse")
      else if (selectedId?.startsWith("index.quick.")==true) tr("spotlight.index.keyHint","Enter: Select  /  /qk: Quick Keys")
      else if (mode==SpotlightMode.history && selectedUtility!=null) tr("spotlight.preview.restoreHint","Enter: Restore search  /  Ctrl+1–4: Browse") else if (selectedUtility!=null || items.isEmpty()) tr("spotlight.runHint","Enter: Run  /  Ctrl+1–4: Browse") else tr("spotlight.optionsHint","Enter: Settings  /  Ctrl+Enter: Toggle  /  Ctrl+1–4: Browse")
     f.label(hint,footer.x,footer.y+footer.h*0.5f,0.78f,footer.w,if (!feedback.isNullOrBlank()) theme.feedback else subdued,false,true,lineCenter=true)
    }
   }
  }
  menuLayer=null
  menuBounds=null
  if (!compactSurface && state.modeMenuOpen && !presentationActive) {
   val m=ClickGuiFrame(f.ox,f.oy,f.scale,f.alpha,optical=true,colors=theme)
   m.dimColor=0
   val title=when (mode) {
    SpotlightMode.modules,SpotlightMode.search,SpotlightMode.actions -> tr("spotlight.viewAs","Show contents as")
    SpotlightMode.settings -> tr("spotlight.showModules","Show modules")
    SpotlightMode.history -> tr("spotlight.historyOrder","Sort history")
   }
   val options=SpotlightViewOption.choices(mode)
   val menuWidth=max(139f,m.width(title,0.86f,weight=MsdfWeight.semibold)+20f)
   val menu=PanelRect(w-menuWidth-8f,33.5f,menuWidth,24f+options.size*20f)
   m.shadow(PanelRect(menu.x,menu.y+2f,menu.w,menu.h),8f,3.8f,theme.menuShadow)
   m.glass(menu,8f,theme.choiceGlass)
   m.stroke(menu,8f,0.5f,theme.menuStroke)
   m.label(title,menu.x+10f,menu.y+10.5f,0.86f,menu.w-20f,subdued,true,lineCenter=true,weight=MsdfWeight.semibold)
   m.fill(PanelRect(menu.x+6f,menu.y+20f,menu.w-12f,0.45f),0f,hairline)
   tabs.clear();tabs+=ClickTarget.ModeMenu
   for ((i,option) in options.withIndex()) {
    val r=PanelRect(menu.x+4f,menu.y+22f+i*20f,menu.w-8f,20f)
    val target=ClickTarget.ViewOption(option)
    val hot=over(target,r)
    if (hot>0.005f || (interactive && state.focus==target)) m.fill(r,5f,theme.menuHover)
    if (state.viewOption==option) ClickSymbols.check(m,r.x+6f,r.y+6f,8f,ink)
    m.label(tr("spotlight.view."+option.name,option.title),r.x+21f,r.y+r.h*0.5f,0.94f,r.w-27f,ink,lineCenter=true)
    tabs+=target;m.action(target,r)
   }
   menuLayer=m
   menuBounds=menu
  }
  baseTargets=if (presentationActive) emptyList() else tabs
  layer=f
 }

 fun gridNeighbor(fn:Function,dx:Int,dy:Int):Function? {
  if (gridColumns<=1 || (dx==0 && dy==0)) return null
  val r=resultRows[fn] ?: return null
  val x=r.x+r.w*0.5f;val y=r.y+r.h*0.5f
  return resultRows.asSequence().filter { it.key!==fn }.mapNotNull { (key,p) ->
   val sx=p.x+p.w*0.5f-x;val sy=p.y+p.h*0.5f-y
   if (dy!=0) {
    if (sy*dy<=0f) null else key to (abs(sy)*20f+abs(sx))
   } else {
    if (sx*dx<=0f || abs(sy)>1f) null else key to abs(sx)
   }
  }.minByOrNull { it.second }?.first
 }

 fun isInside(screenX:Float,screenY:Float):Boolean {
  if (presentationActive) return false
  val f=layer ?: return false
  if (!compactSurface) {
   if (menuBounds?.contains((screenX-f.ox)/f.scale,(screenY-f.oy)/f.scale)==true) return true
   return windowBounds?.contains(screenX,screenY)==true
  }
  val x=(screenX-f.ox)/f.scale;val y=(screenY-f.oy)/f.scale
  return compactRects.any { r ->
   val rad=r.h*0.5f
   if (!r.contains(x,y)) false else {
    val dx=max(0f,abs(x-r.x-r.w*0.5f)-(r.w*0.5f-rad))
    val dy=y-r.y-r.h*0.5f
    dx*dx+dy*dy<=rad*rad
   }
  }
 }
 fun dockCategoryAt(screenX:Float):Category?=null
 internal fun inlineCompletion(query:String,caret:Int,selection:Int,target:ClickTarget?):String? {
  val offer=inlineOffer ?: return null
  if (presentationActive || details.active || query!=offer.query || target!=offer.target || caret!=query.length || selection!=caret) return null
  return offer.suffix
 }
 fun editPosition(screenX:Float):Int?=if (presentationActive || details.active) null else layer?.editPosition(screenX)
 fun settingsFraction(target:ClickTarget.SettingSlider,screenX:Float):Float?=if (presentationActive) null else details.fraction(target,screenX)
 fun paint(canvas:Render2D) {
  val f=layer ?: return
  val b=windowBounds
  val step=3.5f*f.scale*(1f-f.alpha.coerceIn(0f,1f))
  if (presentationActive && b!=null && f.alpha>0f && step>0.025f) {
   val pad=3.5f*b.shadowSigma+abs(b.shadowOffset)+2f*step+2f
   canvas.presentationBlur(b.x-pad,b.y-pad,b.width+2f*pad,b.height+2f*pad,step) { f.paint(this) }
  } else f.paint(canvas)
  menuLayer?.let { canvas.refreshBackdrop();it.paint(canvas) }
  details.paint(canvas)
 }
 fun hit(x:Float,y:Float):ClickTarget?=when {
  presentationActive -> null
  details.active -> details.hit(x,y)
  isInside(x,y) -> menuLayer?.hit(x,y) ?: layer?.hit(x,y)
  else -> null
 }
 fun canScroll(x:Float,y:Float):Boolean {
  if (presentationActive || menuLayer!=null) return false
  if (details.active) return details.canScroll(x,y)
  val frame=layer ?: return false
  return viewport.contains((x-frame.ox)/frame.scale,(y-frame.oy)/frame.scale)
 }
 fun reveal(target:ClickTarget):Float {
  if (presentationActive) return desiredScroll
  if (details.active) return details.reveal(target)
  val rect=when (target) {
   is ClickTarget.Settings -> resultRows[target.function]
   is ClickTarget.Toggle -> resultRows[target.function]
   is ClickTarget.Bind -> resultRows[target.function]
   is ClickTarget.Utility -> utilityRows[target.id]
   else -> null
  } ?: return desiredScroll
  val y=rect.y-viewport.y
  return when {
   y<desiredScroll -> y
   y+rect.h>desiredScroll+viewport.h -> y+rect.h-viewport.h
   else -> desiredScroll
  }.coerceIn(0f,maxScroll)
 }

 companion object {
  private val moduleColors=intArrayOf(0xff4076b6.toInt(),0xff7460b9.toInt(),0xff347eaa.toInt(),0xff478868.toInt(),0xffa77e4c.toInt())
  private val browseModes=listOf(SpotlightMode.modules,SpotlightMode.settings,SpotlightMode.actions,SpotlightMode.history)
  private fun utilityColor(id:String)=when (id) {
   "timer","clock","stopwatch" -> 0xffb87537.toInt()
   "calculator" -> 0xff527e6e.toInt()
   "convert" -> 0xff5277b0.toInt()
   "history" -> 0xff786b95.toInt()
   "settings" -> 0xff5478ad.toInt()
   "shortcut" -> 0xff866da7.toInt()
   else -> 0xff65789f.toInt()
  }
  private val whitespace=Regex("\\s+")
  private fun normalized(s:String)=s.lowercase(Locale.ROOT)
  private fun tr(key:String,fallback:String)=Component.translatableWithFallback("aperture.gui."+key,fallback).string
  private fun title(category:Category)=tr(category.name,category.title)
  private fun slug(fn:Function)=fn.name.trim().lowercase(Locale.ROOT).replace(' ','_')
  private fun name(fn:Function)=Component.translatableWithFallback("key.aperture."+slug(fn),fn.name).string
 }
}
