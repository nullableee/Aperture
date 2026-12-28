package why.nully.cry.client.appkit.windows

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.cursor.CursorTypes
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.PreeditEvent
import net.minecraft.network.chat.Component
import why.nully.cry.client.Aperture
import why.nully.cry.client.appkit.spotlight.SpotlightMode
import why.nully.cry.client.appkit.spotlight.SpotlightPresentation
import why.nully.cry.client.appkit.spotlight.SpotlightUtilities
import why.nully.cry.client.appkit.views.ClickGuiState
import why.nully.cry.client.appkit.views.ClickGuiView
import why.nully.cry.client.appkit.views.ClickTarget
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.functions.ui.ClickGui
import why.nully.cry.client.core.settings.FloatSetting
import why.nully.cry.client.core.settings.Setting
import java.util.Locale
import why.nully.cry.client.graphics.rendering.Render2D

class ClickGuiScreen internal constructor(private val launcher:ClickGui):Screen(Component.translatable("key.aperture.clickgui")) {
 private val view=ClickGuiView()
 private val bindings=Aperture.instance.bindings
 private val entries=Aperture.instance.functions.all.filter { it!==launcher }
 private val keys=entries.associateWithTo(LinkedHashMap(),::label)
 private var mode=SpotlightMode.search
 private var drawnMode:SpotlightMode?=null
 private var drawnQuery:String?=null
 private var selectedResult:Function?=null
 private var selectedUtility:String?=null
 private var feedback:String?=null
 private var feedbackTime=0L
 private var previewModePending:Pair<SpotlightMode,String>?=null
 private var revealPending=false
 private var windowFocused=true
 private var keyboardFocus=false
 private var focus:ClickTarget?=null
 private var capturing:Function?=null
 private var scroll=0f
 private val closing get()=presentationMotion?.opening==false
 private var selecting=false
 private var presentationMotion:SpotlightPresentation?=SpotlightPresentation(true)
 private var previewSettingsPending=false
 private var closeOnRelease:Int?=null
 private var settings:Function?=null
 private var settingsClosing=false
 private var settingsCloseTime=0L
 private var settingsFocus:ClickTarget?=null
 private var settingsScroll=0f
 private var slider:ClickTarget.SettingSlider?=null
 private var dirty=false
 private val search=object:EditBox(font,Component.translatable("aperture.gui.search")) {
  var anchor=0
   private set
  init { setMaxLength(96);setResponder { scroll=0f;selectedResult=null;selectedUtility=null;feedback=null;revealPending=false } }

  override fun setHighlightPos(value:Int) {
   super.setHighlightPos(value)
   anchor=value.coerceIn(0,this.value.length)
  }
 }

 private fun label(fn:Function):String {
  val key=bindings[fn]
  return if (key==InputConstants.UNKNOWN) Component.translatable("aperture.gui.unbound").string else key.displayName.string
 }

 override fun extractBackground(graphics:GuiGraphicsExtractor) {}

 override fun extractRenderState(graphics:GuiGraphicsExtractor) {
  presentationMotion?.advance()
  val x=graphics.mouseX().toFloat()
  val y=graphics.mouseY().toFloat()
  if (presentationMotion==null && settings==null) activeSelection()
  val state=ClickGuiState(functions=entries,bindings=keys,query=search.value,searchFocused=search.isFocused,capturing=capturing,
   focus=if (keyboardFocus) focus else null,scroll=scroll,closing=closing,caret=search.cursorPosition,selection=search.anchor,
   settings=settings,settingsClosing=settingsClosing,settingsFocus=if (keyboardFocus) settingsFocus else null,settingsScroll=settingsScroll,
   presentationVisibility=presentationMotion?.visibility ?: 1f,presentationActive=presentationMotion!=null,selectedResult=selectedResult,mode=mode,selectedUtility=selectedUtility,feedback=feedback)
  view.frame(width,height,x,y,state)
  if (presentationMotion==null) { drawnMode=mode;drawnQuery=search.value }
  scroll=scroll.coerceIn(0f,view.maxScroll)
  settingsScroll=settingsScroll.coerceIn(0f,view.settingsMaxScroll)
  if (presentationMotion==null && settings==null) {
   if (revealPending) {
    selection()?.let { scroll=view.reveal(it).coerceIn(0f,view.maxScroll) }
    revealPending=false
   }
  }
  if (closing || presentationMotion!=null) return
  when (view.hit(x,y)) {
   ClickTarget.Search -> graphics.requestCursor(CursorTypes.IBEAM)
   ClickTarget.SettingsDismiss,null -> {}
   else -> graphics.requestCursor(CursorTypes.POINTING_HAND)
  }
 }

 internal fun paint(canvas:Render2D) { view.paint(canvas) }

 override fun isPauseScreen()=false
 override fun isInputCaptured()=true

 private fun matching()=view.matching(entries,keys,search.value,mode)
 private fun russian()=minecraft.languageManager?.selected=="ru_ru"
 private fun utilityEntries()=SpotlightUtilities.entries(mode,search.value,russian())
 private fun selections():List<ClickTarget> = matching().map { ClickTarget.Settings(it) }+utilityEntries().map { ClickTarget.Utility(it.id) }

 private fun selection():ClickTarget?=selectedResult?.let { ClickTarget.Settings(it) } ?: selectedUtility?.let { ClickTarget.Utility(it) }

 private fun select(target:ClickTarget?) {
  selectedResult=resultOf(target)
  selectedUtility=(target as? ClickTarget.Utility)?.id
 }

 private fun activeSelection():ClickTarget? {
  val choices=selections()
  val target=selection()?.takeIf { it in choices } ?: choices.firstOrNull()
  select(target)
  return target
 }

 private fun resultOf(target:ClickTarget?):Function?=when (target) {
  is ClickTarget.Settings -> target.function
  is ClickTarget.Toggle -> target.function
  is ClickTarget.Bind -> target.function
  else -> null
 }

 private fun setTarget(target:ClickTarget?) {
  focus=target
  if (settings==null && (resultOf(target)!=null || target is ClickTarget.Utility)) select(target)
  val editing=target==ClickTarget.Search
  if (search.isFocused!=editing) search.isFocused=editing
 }

 private fun focusSearch() {
  setTarget(ClickTarget.Search)
  activeSelection()
 }

 private fun openMode(next:SpotlightMode) {
  if (closing || presentationMotion!=null || settings!=null || settingsClosing) return
  mode=next
  selecting=false
  capturing=null
  scroll=0f
  feedback=null
  revealPending=false
  selectedResult=null
  selectedUtility=null
  search.value=""
  focusSearch()
 }

 internal fun previewMode(next:SpotlightMode,query:String="") {
  if (presentationMotion!=null) { previewModePending=next to query;return }
  openMode(next)
  search.value=query.take(96)
  focusSearch()
 }

 private fun applyModeCommand(complete:Boolean):Boolean {
  val query=search.value
  if (!query.startsWith('/')) return false
  val command=query.substringAfter('/').substringBefore(' ')
  val next=SpotlightMode.entries.firstOrNull { it.name.equals(command,true) } ?: return false
  if (!complete && ' ' !in query) return false
  val remainder=query.substringAfter(' ',"").trimStart()
  openMode(next)
  search.value=remainder
  search.moveCursorToEnd(false)
  focusSearch()
  return true
 }

 private fun copyResult():Boolean {
  val selected=activeSelection() as? ClickTarget.Utility ?: return false
  if (selected.id!="calculator" && selected.id!="conversion") return false
  val value=utilityEntries().firstOrNull { it.id==selected.id }?.value ?: return false
  minecraft.keyboardHandler.setClipboard(value)
  feedback=Component.translatableWithFallback("aperture.gui.spotlight.copied","Copied to clipboard").string
  feedbackTime=System.nanoTime()
  return true
 }

 private fun moveResult(dx:Int,dy:Int) {
  val choices=selections()
  if (choices.isEmpty()) { select(null);return }
  val current=selection()
  val index=choices.indexOf(current)
  val geometric=mode==SpotlightMode.modules && current is ClickTarget.Settings && drawnMode==mode && drawnQuery==search.value && current in choices
  val target=when {
   index<0 -> if (dy<0 || dx<0) choices.last() else choices.first()
   geometric -> view.gridNeighbor((current as ClickTarget.Settings).function,dx,dy)?.let { ClickTarget.Settings(it) }?.takeIf { it in choices } ?: current
   mode==SpotlightMode.modules && dy!=0 -> choices[(index+dy*view.gridColumns.coerceAtLeast(1)).coerceIn(0,choices.lastIndex)]
   else -> choices[(index+if (dy!=0) dy else dx).coerceIn(0,choices.lastIndex)]
  }
  select(target)
  if (focus!=ClickTarget.Search) setTarget(target)
  revealPending=true
 }

 private fun rememberSearch() {
  if (search.value.isNotBlank() && mode!=SpotlightMode.history) SpotlightUtilities.remember(search.value)
 }

 private fun runUtility(id:String) {
  if (utilityEntries().none { it.id==id }) return
  if (mode==SpotlightMode.history) {
   val query=SpotlightUtilities.historyQuery(id) ?: return
   openMode(SpotlightMode.search)
   search.value=query
   search.moveCursorToEnd(false)
   focusSearch()
   return
  }
  val query=search.value
  feedback=SpotlightUtilities.execute(id,query,russian())
  feedbackTime=System.nanoTime()
  focusSearch()
 }

 private fun activate(target:ClickTarget) {
  val fn=resultOf(target)
  if (fn!=null && fn !in matching()) return
  if (target is ClickTarget.Utility && utilityEntries().none { it.id==target.id }) return
  setTarget(target)
  when (target) {
   ClickTarget.Close -> onClose()
   ClickTarget.Minimize -> minimize()
   ClickTarget.ClearSearch -> clearSearch()
   is ClickTarget.Mode -> openMode(if (mode==target.mode) SpotlightMode.search else target.mode)
   is ClickTarget.Utility -> runUtility(target.id)
   is ClickTarget.Settings -> { rememberSearch();openSettings(target.function) }
   is ClickTarget.Toggle -> { rememberSearch();target.function.toggle();if (!keyboardFocus) focusSearch() }
   is ClickTarget.Bind -> capturing=target.function
   else -> {}
  }
 }

 internal fun openSettings(fn:Function) {
  if (closing || presentationMotion!=null || settings!=null || fn !in entries) return
  setTarget(ClickTarget.Settings(fn))
  selecting=false
  capturing=null
  closeOnRelease=null
  settings=fn
  settingsClosing=false
  settingsScroll=0f
  settingsFocus=null
 }

 internal fun previewSettings() {
  if (presentationMotion!=null) { previewSettingsPending=true;return }
  entries.firstOrNull { it.settings.any { setting -> setting.visible } }?.let(::openSettings)
 }

 private fun modalTarget(target:ClickTarget?):Boolean {
  val fn=settings ?: return false
  fun valid(setting:Setting<*>)=setting.visible && fn.settings.any { it===setting }
  return when (target) {
   ClickTarget.SettingsDismiss,ClickTarget.SettingsDone,ClickTarget.SettingsReset -> true
   is ClickTarget.Bind -> target.function===fn
   is ClickTarget.Toggle -> target.function===fn
   is ClickTarget.SettingToggle -> valid(target.setting)
   is ClickTarget.SettingSlider -> valid(target.setting)
   is ClickTarget.SettingChoice -> valid(target.setting)
   is ClickTarget.SettingColor -> valid(target.setting) && target.color in target.setting.palette
   else -> false
  }
 }

 private fun commitSettings() {
  if (!dirty) return
  dirty=!Aperture.instance.saveSettings()
 }

 private fun closeSettings() {
  if (settings==null || settingsClosing) return
  commitSettings()
  slider=null
  capturing=null
  settingsClosing=true
  settingsCloseTime=System.nanoTime()
  settingsFocus=null
 }

 private fun setFraction(target:ClickTarget.SettingSlider,x:Float) {
  if (!modalTarget(target)) return
  val fraction=view.settingsFraction(target,x) ?: return
  if (!fraction.isFinite()) return
  val before=target.setting.value
  target.setting.setFraction(fraction.coerceIn(0f,1f))
  dirty=dirty || before!=target.setting.value
 }

 private fun stepSlider(setting:FloatSetting,direction:Int) {
  val before=setting.value
  setting.value=(before+direction*setting.step).coerceIn(setting.min,setting.max)
  dirty=dirty || before!=setting.value
  commitSettings()
 }

 private fun activateSettings(target:ClickTarget,x:Float?=null) {
  if (settingsClosing || !modalTarget(target)) return
  val fn=settings ?: return
  settingsFocus=if (target is ClickTarget.SettingChoice) target.copy(direction=1) else target
  when (target) {
   ClickTarget.SettingsDismiss,ClickTarget.SettingsDone -> closeSettings()
   ClickTarget.SettingsReset -> { fn.resetSettings();dirty=true;commitSettings() }
   is ClickTarget.SettingToggle -> { target.setting.value=!target.setting.value;dirty=true;commitSettings() }
   is ClickTarget.SettingSlider -> if (x==null) stepSlider(target.setting,1) else {
    slider=target
    setFraction(target,x)
   }
   is ClickTarget.SettingChoice -> {
    val setting=target.setting
    val current=setting.options.indexOfFirst { it.id==setting.value }
    if (setting.options.isNotEmpty()) {
     val next=Math.floorMod(current+target.direction.coerceIn(-1,1),setting.options.size)
     val value=setting.options[next].id
     if (value!=setting.value) { setting.value=value;dirty=true;commitSettings() }
    }
   }
   is ClickTarget.SettingColor -> if (target.setting.value!=target.color) {
    target.setting.value=target.color;dirty=true;commitSettings()
   }
   is ClickTarget.Bind -> capturing=fn
   is ClickTarget.Toggle -> fn.toggle()
   else -> {}
  }
 }

 private fun clearSearch() {
  search.value=""
  scroll=0f
  focusSearch()
 }

 private fun acceptKey(key:InputConstants.Key) {
  val fn=capturing ?: return
  bindings.bind(fn,key)
  keys[fn]=label(fn)
  capturing=null
  if (settings==null) focusSearch()
 }

 private fun cycle(step:Int) {
  val modal=settings!=null
  val targets=if (modal) view.targets.filter { modalTarget(it) && it!=ClickTarget.SettingsDismiss } else {
   val results=matching()
   val utilities=utilityEntries().mapTo(HashSet()) { it.id }
   view.targets.filter {
    it==ClickTarget.Search || it is ClickTarget.Mode || (it==ClickTarget.ClearSearch && search.value.isNotEmpty()) ||
     (it is ClickTarget.Utility && it.id in utilities) || resultOf(it) in results
   }
  }
  if (targets.isEmpty()) return
  val index=targets.indexOf(if (modal) settingsFocus else focus)
  val next=if (index<0) { if (step>0) 0 else targets.lastIndex } else Math.floorMod(index+step,targets.size)
  val target=targets[next]
  if (modal) {
   settingsFocus=target
   settingsScroll=view.reveal(target).coerceIn(0f,view.settingsMaxScroll)
  } else {
   setTarget(target)
   scroll=view.reveal(target).coerceIn(0f,view.maxScroll)
  }
 }

 private fun minimize() {
  if (presentationMotion!=null || settings!=null) return
  commitSettings()
  selecting=false;capturing=null;slider=null;closeOnRelease=null
  setTarget(null)
  presentationMotion=SpotlightPresentation(false)
 }

 private fun finishPresentation() {
  val motion=presentationMotion ?: return
  presentationMotion=null
  if (!motion.opening && minecraft.gui.screen()===this) {
   super.onClose()
  } else {
   if (minecraft.isWindowActive) focusSearch()
   previewModePending?.let { previewModePending=null;previewMode(it.first,it.second) }
   if (previewSettingsPending) { previewSettingsPending=false;previewSettings() }
  }
 }


 override fun mouseClicked(event:MouseButtonEvent,doubleClick:Boolean):Boolean {
  if (presentationMotion!=null) {
   if (InputConstants.Type.MOUSE.getOrCreate(event.button())==bindings[launcher]) presentationMotion?.reverse()
   return true
  }
  if (closing || settingsClosing || (settings==null && view.settingsActive)) return true
  closeOnRelease=null
  keyboardFocus=false
  val key=InputConstants.Type.MOUSE.getOrCreate(event.button())
  if (capturing!=null) { acceptKey(key);return true }
  val target=view.hit(event.x().toFloat(),event.y().toFloat())
  if (settings!=null) {
   if (!view.settingsActive) return true
   commitSettings()
   slider=null
   if (event.isLeftMouse && target!=null && modalTarget(target)) activateSettings(target,event.x().toFloat())
   else if (event.isLeftMouse && view.settingsActive) settingsFocus=null
   return true
  }
  if (view.targets.isEmpty() || drawnMode!=mode || drawnQuery!=search.value) return true
  if (key==bindings[launcher] && (!event.isLeftMouse || target==null)) { minimize();return true }
  if (event.isLeftMouse) {
   selecting=false
   if (target!=null) activate(target)
   else if (!view.isInside(event.x().toFloat(),event.y().toFloat())) onClose()
   else focusSearch()
   if (target==ClickTarget.Search) {
    if (doubleClick) { search.moveCursorToEnd(false);search.setHighlightPos(0) }
    else { view.editPosition(event.x().toFloat())?.let { search.moveCursorTo(it,event.hasShiftDown()) };selecting=true }
   }
  } else if (event.isRightMouse) {
   resultOf(target)?.takeIf { it in matching() }?.let { rememberSearch();openSettings(it) }
  }
  return true
 }

 override fun mouseDragged(event:MouseButtonEvent,dx:Double,dy:Double):Boolean {
  if (presentationMotion!=null || closing || settingsClosing || (settings==null && view.settingsActive) || !event.isLeftMouse) return true
  if (settings!=null) {
   slider?.let { setFraction(it,event.x().toFloat()) }
   return true
  }
  if (selecting) view.editPosition(event.x().toFloat())?.let { search.moveCursorTo(it,true) }
  return true
 }

 override fun mouseReleased(event:MouseButtonEvent):Boolean {
  if (presentationMotion!=null) return true
  if (event.isLeftMouse) { selecting=false;slider=null;commitSettings() }
  return true
 }

 override fun mouseScrolled(x:Double,y:Double,horizontal:Double,vertical:Double):Boolean {
  if (presentationMotion!=null || closing || settingsClosing || (settings==null && view.settingsActive) || capturing!=null || !vertical.isFinite()) return true
  if (settings!=null) {
   if (!view.settingsActive) return true
   val target=view.hit(x.toFloat(),y.toFloat())
   if (target is ClickTarget.SettingSlider && modalTarget(target) && slider==null && vertical!=0.0) stepSlider(target.setting,if (vertical>0.0) 1 else -1)
   else if (view.canScroll(x.toFloat(),y.toFloat())) settingsScroll=(settingsScroll-vertical.toFloat()*25f).coerceIn(0f,view.settingsMaxScroll)
  } else if (view.canScroll(x.toFloat(),y.toFloat())) scroll=(scroll-vertical.toFloat()*27f).coerceIn(0f,view.maxScroll)
  return true
 }

 override fun keyPressed(event:KeyEvent):Boolean {
  if (presentationMotion!=null) {
   if (!event.repeat() && InputConstants.getKey(event)==bindings[launcher]) presentationMotion?.reverse()
   return true
  }
  if (closing || settingsClosing || (settings==null && view.settingsActive)) return true
  keyboardFocus=true
  val code=event.key()
  if (closeOnRelease!=code) closeOnRelease=null
  if (capturing!=null) {
   if (event.repeat()) return true
   when (code) {
    InputConstants.KEY_ESCAPE -> { capturing=null;if (settings==null) focusSearch() }
    InputConstants.KEY_DELETE,InputConstants.KEY_BACKSPACE -> acceptKey(InputConstants.UNKNOWN)
    else -> { val key=InputConstants.getKey(event);if (key!=InputConstants.UNKNOWN) acceptKey(key) }
   }
   return true
  }
  val launcherKey=InputConstants.getKey(event)==bindings[launcher]
  if (settings!=null) {
   if (event.isEscape || launcherKey) { if (!event.repeat()) closeSettings();return true }
   if (!view.settingsActive) return true
   val focused=settingsFocus?.takeIf(::modalTarget)
   when {
    event.isCycleFocus -> cycle(if (event.hasShiftDown()) -1 else 1)
    focused is ClickTarget.SettingSlider && (event.isLeft || event.isRight) -> stepSlider(focused.setting,if (event.isRight) 1 else -1)
    focused is ClickTarget.SettingChoice && (event.isLeft || event.isRight) -> activateSettings(focused.copy(direction=if (event.isRight) 1 else -1))
    event.isDown || event.isRight -> cycle(1)
    event.isUp || event.isLeft -> cycle(-1)
    event.isSelection && !event.repeat() -> focused?.let { activateSettings(it) }
   }
   return true
  }
  if (launcherKey && search.isFocused && code in InputConstants.KEY_LCONTROL..InputConstants.KEY_RGUI) {
   if (!event.repeat()) closeOnRelease=code
   return true
  }
  if (event.isEscape) {
   if (!event.repeat()) when {
    search.value.isNotEmpty() -> clearSearch()
    mode!=SpotlightMode.search -> openMode(SpotlightMode.search)
    else -> onClose()
   }
   return true
  }
  if (launcherKey && (!search.isFocused || event.keycode()>0x10ffff)) {
   if (!event.repeat()) minimize()
   return true
  }
  val command=event.hasControlDownWithQuirk()
  if (command && code in InputConstants.KEY_1..InputConstants.KEY_4) {
   if (!event.repeat()) openMode(when (code) {
    InputConstants.KEY_1 -> SpotlightMode.modules
    InputConstants.KEY_2 -> SpotlightMode.settings
    InputConstants.KEY_3 -> SpotlightMode.actions
    else -> SpotlightMode.history
   })
   return true
  }
  if (command && event.shortcutKey()==InputConstants.KEYCODE_F) {
   focusSearch()
   search.moveCursorToEnd(false)
   search.setHighlightPos(0)
   return true
  }
  if (command && event.hasShiftDown() && event.shortcutKey()==InputConstants.KEYCODE_C) {
   if (!event.repeat()) copyResult()
   return true
  }
  if (search.isFocused && (event.isCycleFocus || event.isConfirmation) && applyModeCommand(true)) return true
  if (event.isCycleFocus) { cycle(if (event.hasShiftDown()) -1 else 1);return true }
  if (mode==SpotlightMode.search && search.value.isBlank() && search.isFocused && !command && !event.hasShiftDown()) {
   if (event.isUp) { if (!event.repeat()) openMode(SpotlightMode.history);return true }
   if (event.isRight) { if (!event.repeat()) openMode(SpotlightMode.modules);return true }
  }
  if (event.isUp || event.isDown || (mode==SpotlightMode.modules && (event.isLeft || event.isRight) &&
    (!search.isFocused || (search.value.isBlank() && !command && !event.hasShiftDown())) && focus !is ClickTarget.Mode)) {
   if (focus !is ClickTarget.Settings && focus !is ClickTarget.Utility && focus!=ClickTarget.Search) setTarget(ClickTarget.Search)
   moveResult(if (event.isRight) 1 else if (event.isLeft) -1 else 0,if (event.isDown) 1 else if (event.isUp) -1 else 0)
   return true
  }
  if (event.isConfirmation && command) {
   if (!event.repeat()) {
    val target=activeSelection()
    if (target is ClickTarget.Settings) { rememberSearch();target.function.toggle();focusSearch() }
    else if (target is ClickTarget.Utility) runUtility(target.id)
   }
   return true
  }
  if (search.isFocused) {
   if (event.isConfirmation) { if (!event.repeat()) activeSelection()?.let(::activate) }
   else if (search.keyPressed(event)) applyModeCommand(false)
   return true
  }
  when {
   event.isRight -> cycle(1)
   event.isLeft -> cycle(-1)
   event.isSelection && !event.repeat() -> focus?.let(::activate)
  }
  return true
 }

 override fun keyReleased(event:KeyEvent):Boolean {
  if (presentationMotion!=null) return true
  if (closeOnRelease==event.key()) { closeOnRelease=null;minimize();return true }
  return super.keyReleased(event)
 }

 override fun charTyped(event:CharacterEvent):Boolean {
  if (closing || presentationMotion!=null || settings!=null || settingsClosing || capturing!=null) return false
  if (!search.isFocused) focusSearch()
  val consumed=search.charTyped(event)
  if (consumed) applyModeCommand(false)
  return consumed
 }
 override fun preeditUpdated(event:PreeditEvent?)=!closing && presentationMotion==null && settings==null && search.isFocused && search.preeditUpdated(event)

 override fun tick() {
  if (feedback!=null && System.nanoTime()-feedbackTime>4_000_000_000L) feedback=null
  val active=minecraft.isWindowActive
  if (!active && windowFocused) {
   closeOnRelease=null;capturing=null;selecting=false
   if (slider!=null) { slider=null;commitSettings() }
   settingsFocus=null
   if (settings==null) setTarget(null)
  } else if (active && !windowFocused && settings==null && presentationMotion==null && !closing) focusSearch()
  windowFocused=active
  if (presentationMotion?.advance()==true) { finishPresentation();return }
  if (settingsClosing && (view.settingsClosed || System.nanoTime()-settingsCloseTime>750_000_000L)) {
   settingsClosing=false
   settings=null
   settingsFocus=null
   settingsScroll=0f
   if (active) focusSearch()
  }
 }

 override fun onClose() {
  if (presentationMotion!=null) return
  if (settings!=null) { closeSettings();return }
  minimize()
 }

 override fun removed() {
  presentationMotion=null
  previewSettingsPending=false
  previewModePending=null
  commitSettings()
  slider=null
  settings=null
  capturing=null
  setTarget(null)
  launcher.detached(this)
  super.removed()
 }

 override fun updateNarrationState(output:NarrationElementOutput) {
  super.updateNarrationState(output)
  val text=when (val t=if (settings!=null) settingsFocus else focus) {
   null -> return
   ClickTarget.Search -> Component.translatable("aperture.gui.search").string+": "+search.value+
    (selectedResult?.name ?: utilityEntries().firstOrNull { it.id==selectedUtility }?.title)?.let { "; "+it }.orEmpty()
   is ClickTarget.Mode -> Component.translatableWithFallback("aperture.gui.spotlight."+t.mode.name,t.mode.name).string
   is ClickTarget.Utility -> utilityEntries().firstOrNull { it.id==t.id }?.let { it.title+": "+(it.value ?: it.detail) } ?: return
   ClickTarget.Close -> Component.translatable("gui.close").string
   ClickTarget.Minimize -> Component.translatable("aperture.gui.minimize").string
   ClickTarget.Zoom -> Component.translatable("aperture.gui.zoom").string
   ClickTarget.Back -> Component.translatable("aperture.gui.back").string
   ClickTarget.Forward -> Component.translatable("aperture.gui.forward").string
   ClickTarget.ClearSearch -> Component.translatable("aperture.gui.clearQuery").string
   ClickTarget.SettingsDismiss,ClickTarget.Titlebar -> return
   ClickTarget.SettingsDone -> Component.translatable("aperture.gui.done").string
   ClickTarget.SettingsReset -> Component.translatable("aperture.gui.reset").string
   is ClickTarget.Settings -> t.function.name+": "+Component.translatable("aperture.gui.settings").string
   is ClickTarget.SettingToggle -> local(t.setting)+": "+Component.translatable(if (t.setting.value) "options.on" else "options.off").string
   is ClickTarget.SettingSlider -> local(t.setting)+": "+String.format(Locale.ROOT,"%.2f",t.setting.value)
   is ClickTarget.SettingChoice -> local(t.setting)+": "+(t.setting.options.firstOrNull { it.id==t.setting.value }?.let {
    Component.translatableWithFallback(settingKey(t.setting)+".option."+it.id,it.label).string
   } ?: t.setting.value)
   is ClickTarget.SettingColor -> local(t.setting)+": "+String.format(Locale.ROOT,"#%08X",t.color)
   is ClickTarget.Section -> Component.translatable("aperture.gui."+t.category.name).string
   is ClickTarget.Toggle -> t.function.name+": "+Component.translatable(if (t.function.enabled) "options.on" else "options.off").string
   is ClickTarget.Bind -> t.function.name+": "+(if (capturing!=null) Component.translatable("aperture.gui.capture").string else keys[t.function].orEmpty())
  }
  output.add(NarratedElementType.HINT,text)
 }

 private fun settingKey(setting:Setting<*>)="aperture.setting."+settings?.id+"."+setting.id
 private fun local(setting:Setting<*>)=Component.translatableWithFallback(settingKey(setting),setting.label).string

}
