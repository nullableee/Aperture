package why.nully.cry.client.appkit.windows

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.PreeditEvent
import net.minecraft.network.chat.Component
import why.nully.cry.client.Aperture
import why.nully.cry.client.appkit.spotlight.SpotlightIndex
import why.nully.cry.client.appkit.spotlight.SpotlightMode
import why.nully.cry.client.appkit.spotlight.SpotlightUtilities
import why.nully.cry.client.appkit.spotlight.SpotlightViewOption
import why.nully.cry.client.appkit.views.ClickGuiView
import why.nully.cry.client.appkit.views.ClickTarget
import why.nully.cry.client.core.functions.Category
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.functions.ui.ClickGui
import why.nully.cry.client.core.settings.Setting

/** Owns Spotlight text editing, result navigation, utility commands and search view state. */
internal class ClickGuiSearchController(
 font:Font,
 private val view:ClickGuiView,
 private val entries:List<Function>,
 private val launcher:ClickGui,
 private val bindController:ClickGuiBindingController,
 private val canOpenMode:() -> Boolean,
 private val canSelectResults:() -> Boolean,
 private val keyboardFocus:() -> Boolean,
 private val openSettings:(Function,Setting<*>?) -> Unit,
 private val closeWindow:() -> Unit,
 private val minimizeWindow:() -> Unit
) {
 var mode=SpotlightMode.search
  private set
 var moduleCategory:Category?=null
  private set
 var modeMenuOpen=false
 private var drawnCategory:Category?=null
 private var drawnMenuOpen=false
 private var drawnViewOption:SpotlightViewOption?=null
 private var drawnMode:SpotlightMode?=null
 private var drawnQuery:String?=null
 var selectedResult:Function?=null
  private set
 var selectedUtility:String?=null
  private set
 var feedback:String?=null
  private set
 private var feedbackTime=0L
 private var revealPending=false
 var focus:ClickTarget?=null
  private set
 var scroll=0f
  private set
 var selecting=false

 private class SearchEditor(font:Font,onQueryChanged:() -> Unit) :
  EditBox(font,Component.translatable("aperture.gui.search")) {
  var anchor=0
   private set
  init {
   setMaxLength(96)
   setResponder { onQueryChanged() }
  }

  override fun setHighlightPos(value:Int) {
   super.setHighlightPos(value)
   anchor=value.coerceIn(0,this.value.length)
  }
 }

 private val editor=SearchEditor(font) {
  scroll=0f
  selectedResult=null
  selectedUtility=null
  feedback=null
  revealPending=false
 }

 val query get()=editor.value
 val focused get()=editor.isFocused
 val caret get()=editor.cursorPosition
 val anchor get()=editor.anchor

 fun viewOption()=launcher.viewOption(mode)
 private fun matching()=view.matching(entries,bindController.keys,editor.value,mode,moduleCategory,viewOption())
 private fun russian()=Minecraft.getInstance().languageManager?.selected=="ru_ru"
 private fun indexed()=SpotlightIndex.entries(entries,Aperture.instance.quickKeys.snapshot(),mode,editor.value,viewOption())
 private fun ordinaryUtilities()=if (SpotlightIndex.isCommand(editor.value) && (mode==SpotlightMode.search || mode==SpotlightMode.actions)) emptyList()
  else SpotlightUtilities.entries(mode,editor.value,russian(),viewOption())
 fun utilityEntries()=indexed().map { it.entry }+ordinaryUtilities()
 private fun selections():List<ClickTarget> = indexed().map { ClickTarget.Utility(it.entry.id) }+matching().map { ClickTarget.Settings(it) }+ordinaryUtilities().map { ClickTarget.Utility(it.id) }

 private fun selection():ClickTarget?=selectedResult?.let { ClickTarget.Settings(it) } ?: selectedUtility?.let { ClickTarget.Utility(it) }

 private fun select(target:ClickTarget?) {
  selectedResult=resultOf(target)
  selectedUtility=(target as? ClickTarget.Utility)?.id
 }

 fun activeSelection():ClickTarget? {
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

 fun setTarget(target:ClickTarget?) {
  focus=target
  if (canSelectResults() && (resultOf(target)!=null || target is ClickTarget.Utility)) select(target)
  val editing=target==ClickTarget.Search
  if (editor.isFocused!=editing) editor.isFocused=editing
 }

 fun focusSearch() {
  setTarget(ClickTarget.Search)
  activeSelection()
 }

 private fun openMode(next:SpotlightMode) {
  if (!canOpenMode()) return
  mode=next
  moduleCategory=null
  modeMenuOpen=false
  selecting=false
  bindController.capturing=null
  scroll=0f
  feedback=null
  revealPending=false
  selectedResult=null
  selectedUtility=null
  editor.value=""
  focusSearch()
 }

 fun previewMode(next:SpotlightMode,query:String="") {
  openMode(next)
  editor.value=query.take(96)
  focusSearch()
 }

 private fun applyModeCommand(complete:Boolean):Boolean {
  val query=editor.value
  if (!query.startsWith('/')) return false
  val command=query.substringAfter('/').substringBefore(' ')
  val next=SpotlightMode.entries.firstOrNull { it.name.equals(command,true) } ?: return false
  if (!complete && ' ' !in query) return false
  val remainder=query.substringAfter(' ',"").trimStart()
  openMode(next)
  editor.value=remainder
  editor.moveCursorToEnd(false)
  focusSearch()
  return true
 }

 private fun copyResult():Boolean {
  val selected=activeSelection() as? ClickTarget.Utility ?: return false
  if (selected.id!="calculator" && selected.id!="conversion") return false
  val value=utilityEntries().firstOrNull { it.id==selected.id }?.value ?: return false
  Minecraft.getInstance().keyboardHandler.setClipboard(value)
  feedback=Component.translatableWithFallback("aperture.gui.spotlight.copied","Copied to clipboard").string
  feedbackTime=System.nanoTime()
  return true
 }

 private fun moveResult(dx:Int,dy:Int) {
  val choices=selections()
  if (choices.isEmpty()) { select(null);return }
  val current=selection()
  val index=choices.indexOf(current)
  val geometric=mode==SpotlightMode.modules && view.gridColumns>1 && current is ClickTarget.Settings && drawnMode==mode && drawnQuery==editor.value && drawnCategory==moduleCategory && drawnViewOption==viewOption() && current in choices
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
  if (editor.value.isNotBlank() && mode!=SpotlightMode.history) SpotlightUtilities.remember(editor.value)
 }

 private fun keyFeedback(key:String,fallback:String,vararg args:Any) {
  feedback=Component.translatableWithFallback("aperture.gui.spotlight.index."+key,fallback,*args).string
  feedbackTime=System.nanoTime()
 }

 private fun replaceQuery(value:String) {
  editor.value=value.take(96)
  editor.moveCursorToEnd(false)
  scroll=0f
  focusSearch()
 }

 private fun acceptInlineCompletion():Boolean {
  if (!editor.isFocused || modeMenuOpen || drawnMode!=mode || drawnQuery!=editor.value || drawnCategory!=moduleCategory || drawnViewOption!=viewOption()) return false
  val target=activeSelection() ?: return false
  val suffix=view.inlineCompletion(editor.value,editor.cursorPosition,editor.anchor,target) ?: return false
  val value=editor.value+suffix
  if (value.length>96) return false
  replaceQuery(value)
  if (target in selections()) select(target)
  revealPending=true
  return true
 }

 private fun runIndex(action:SpotlightIndex.Action) {
  val quick=Aperture.instance.quickKeys
  when (action) {
   is SpotlightIndex.Action.OpenSetting -> {
    if (action.function !in entries || action.setting !in action.function.settings || !action.setting.visible) return
    rememberSearch()
    openSettings(action.function,action.setting)
   }
   is SpotlightIndex.Action.Toggle -> {
    if (action.function !in entries || quick.snapshot()[action.alias]!=action.function.id) return
    rememberSearch()
    action.function.toggle()
    keyFeedback("toggled","%s · %s",action.function.name,Component.translatable(if (action.function.enabled) "options.on" else "options.off").string)
    focusSearch()
   }
   is SpotlightIndex.Action.Save -> {
    if (action.function !in entries) return
    val saved=quick.save(action.alias,action.function.id)
    if (saved) {
     replaceQuery("/qk")
     keyFeedback("saved","Quick Key saved · %s",action.alias)
    } else keyFeedback("saveFailed","Could not save Quick Key")
   }
   is SpotlightIndex.Action.Remove -> {
    val removed=quick.remove(action.alias)
    if (removed) {
     replaceQuery("/qk")
     keyFeedback("removed","Quick Key removed · %s",action.alias)
    } else keyFeedback("saveFailed","Could not save Quick Key")
   }
   is SpotlightIndex.Action.Fill -> replaceQuery(action.query)
  }
 }

 private fun runUtility(id:String) {
  indexed().firstOrNull { it.entry.id==id }?.let { runIndex(it.action);return }
  if (ordinaryUtilities().none { it.id==id }) return
  if (mode==SpotlightMode.history) {
   val query=SpotlightUtilities.historyQuery(id) ?: return
   openMode(SpotlightMode.search)
   editor.value=query
   editor.moveCursorToEnd(false)
   focusSearch()
   return
  }
  val query=editor.value
  feedback=SpotlightUtilities.execute(id,query,russian())
  feedbackTime=System.nanoTime()
  focusSearch()
 }

 private fun filterCategory(category:Category?) {
  if (mode!=SpotlightMode.modules) return
  moduleCategory=category
  selecting=false
  selectedResult=null
  selectedUtility=null
  scroll=0f
  focusSearch()
 }

 private fun dismissModeMenu() {
  modeMenuOpen=false
  focusSearch()
 }

 private fun activate(target:ClickTarget) {
  val fn=resultOf(target)
  if (fn!=null && fn !in matching()) return
  if (target is ClickTarget.Utility && utilityEntries().none { it.id==target.id }) return
  setTarget(target)
  when (target) {
   ClickTarget.Close -> closeWindow()
   ClickTarget.Minimize -> minimizeWindow()
   ClickTarget.ClearSearch -> clearSearch()
   ClickTarget.ModeMenu -> {
    if (modeMenuOpen) dismissModeMenu() else { modeMenuOpen=true;selecting=false }
   }
   is ClickTarget.ViewOption -> {
    if (modeMenuOpen && target.option in SpotlightViewOption.choices(mode)) {
     if (launcher.selectViewOption(mode,target.option)) {
      Aperture.instance.saveSettings()
      scroll=0f
      selectedResult=null
      selectedUtility=null
     }
     dismissModeMenu()
    }
   }
   ClickTarget.AllSections -> filterCategory(null)
   is ClickTarget.Section -> filterCategory(target.category)
   is ClickTarget.Mode -> if (modeMenuOpen && mode==target.mode) dismissModeMenu() else openMode(if (mode==target.mode) SpotlightMode.search else target.mode)
   is ClickTarget.Utility -> runUtility(target.id)
   is ClickTarget.Settings -> { rememberSearch();openSettings(target.function,null) }
   is ClickTarget.Toggle -> { rememberSearch();target.function.toggle();if (!keyboardFocus()) focusSearch() }
   is ClickTarget.Bind -> bindController.capturing=target.function
   else -> {}
  }
 }
 private fun clearSearch() {
  modeMenuOpen=false
  editor.value=""
  scroll=0f
  focusSearch()
 }

 fun afterFrame(stable:Boolean) {
  if (stable) {
   drawnMode=mode
   drawnQuery=editor.value
   drawnCategory=moduleCategory
   drawnMenuOpen=modeMenuOpen
   drawnViewOption=viewOption()
  }
  scroll=scroll.coerceIn(0f,view.maxScroll)
 }

 fun revealSelection() {
  if (revealPending) {
   selection()?.let { scroll=view.reveal(it).coerceIn(0f,view.maxScroll) }
   revealPending=false
  }
 }

 private fun cycle(step:Int) {
  val results=matching()
  val utilities=utilityEntries().mapTo(HashSet()) { it.id }
  val targets=view.targets.filter {
   it==ClickTarget.Search || it==ClickTarget.ModeMenu || it is ClickTarget.ViewOption ||
    it==ClickTarget.AllSections || it is ClickTarget.Section || it is ClickTarget.Mode ||
    (it==ClickTarget.ClearSearch && editor.value.isNotEmpty()) ||
    (it is ClickTarget.Utility && it.id in utilities) || resultOf(it) in results
  }
  if (targets.isEmpty()) return
  val index=targets.indexOf(focus)
  val next=if (index < 0) {
   if (step > 0) 0 else targets.lastIndex
  } else Math.floorMod(index + step,targets.size)
  val target=targets[next]
  setTarget(target)
  scroll=view.reveal(target).coerceIn(0f,view.maxScroll)
 }

 fun click(event:MouseButtonEvent,doubleClick:Boolean,target:ClickTarget?,key:InputConstants.Key) {
  if (view.targets.isEmpty() || drawnMode!=mode || drawnQuery!=editor.value ||
   drawnCategory!=moduleCategory || drawnMenuOpen!=modeMenuOpen || drawnViewOption!=viewOption()) return
  if (bindController.isLauncher(key) && (!event.isLeftMouse || target==null)) {
   minimizeWindow()
   return
  }
  if (modeMenuOpen) {
   if (event.isLeftMouse) {
    if (target==ClickTarget.ModeMenu || target is ClickTarget.ViewOption) activate(target)
    else dismissModeMenu()
   }
   return
  }
  if (event.isLeftMouse) {
   selecting=false
   if (target!=null) activate(target)
   else if (!view.isInside(event.x().toFloat(),event.y().toFloat())) closeWindow()
   else focusSearch()
   if (target==ClickTarget.Search) {
    if (doubleClick) {
     editor.moveCursorToEnd(false)
     editor.setHighlightPos(0)
    } else {
     view.editPosition(event.x().toFloat())?.let { editor.moveCursorTo(it,event.hasShiftDown()) }
     selecting=true
    }
   }
  } else if (event.isRightMouse) {
   resultOf(target)?.takeIf { it in matching() }?.let {
    rememberSearch()
    openSettings(it,null)
   }
  }
 }

 fun drag(x:Float) {
  if (selecting) view.editPosition(x)?.let { editor.moveCursorTo(it,true) }
 }

 fun scroll(x:Double,y:Double,vertical:Double) {
  if (!modeMenuOpen && view.canScroll(x.toFloat(),y.toFloat())) {
   scroll=(scroll - vertical.toFloat() * 27f).coerceIn(0f,view.maxScroll)
  }
 }

 fun key(event:KeyEvent,launcherKey:Boolean) {
  val code=event.key()
  if (launcherKey && editor.isFocused && code in InputConstants.KEY_LCONTROL..InputConstants.KEY_RGUI) {
   if (!event.repeat()) bindController.closeOnRelease=code
   return
  }
  if (event.isEscape) {
   if (!event.repeat()) when {
    modeMenuOpen -> dismissModeMenu()
    editor.value.isNotEmpty() -> clearSearch()
    mode!=SpotlightMode.search -> openMode(SpotlightMode.search)
    else -> closeWindow()
   }
   return
  }
  if (launcherKey && (!editor.isFocused || event.keycode()>0x10ffff)) {
   if (!event.repeat()) minimizeWindow()
   return
  }
  val command=event.hasControlDownWithQuirk()
  if (command && code in InputConstants.KEY_1..InputConstants.KEY_4) {
   if (!event.repeat()) openMode(when (code) {
    InputConstants.KEY_1 -> SpotlightMode.modules
    InputConstants.KEY_2 -> SpotlightMode.settings
    InputConstants.KEY_3 -> SpotlightMode.actions
    else -> SpotlightMode.history
   })
   return
  }
  if (modeMenuOpen) {
   when {
    event.isCycleFocus -> cycle(if (event.hasShiftDown()) -1 else 1)
    event.isDown || event.isRight -> cycle(1)
    event.isUp || event.isLeft -> cycle(-1)
    event.isSelection && !event.repeat() -> focus?.let(::activate)
   }
   return
  }
  if (command && event.shortcutKey()==InputConstants.KEYCODE_F) {
   focusSearch()
   editor.moveCursorToEnd(false)
   editor.setHighlightPos(0)
   return
  }
  if (command && event.hasShiftDown() && event.shortcutKey()==InputConstants.KEYCODE_C) {
   if (!event.repeat()) copyResult()
   return
  }
  if (editor.isFocused && (event.isCycleFocus || event.isConfirmation) && applyModeCommand(true)) return
  if (event.isCycleFocus && !command && !event.hasShiftDown() && !event.repeat() && acceptInlineCompletion()) return
  if (event.isCycleFocus) { cycle(if (event.hasShiftDown()) -1 else 1);return }
  if (mode==SpotlightMode.search && editor.value.isBlank() && editor.isFocused && !command && !event.hasShiftDown()) {
   if (event.isUp) { if (!event.repeat()) openMode(SpotlightMode.history);return }
   if (event.isRight) { if (!event.repeat()) openMode(SpotlightMode.modules);return }
  }
  if (event.isUp || event.isDown || (mode==SpotlightMode.modules && (event.isLeft || event.isRight) &&
    (!editor.isFocused || (editor.value.isBlank() && !command && !event.hasShiftDown())) && focus !is ClickTarget.Mode)) {
   if (focus !is ClickTarget.Settings && focus !is ClickTarget.Utility && focus!=ClickTarget.Search) setTarget(ClickTarget.Search)
   moveResult(if (event.isRight) 1 else if (event.isLeft) -1 else 0,if (event.isDown) 1 else if (event.isUp) -1 else 0)
   return
  }
  if (event.isConfirmation && command) {
   if (!event.repeat()) {
    val target=activeSelection()
    if (target is ClickTarget.Settings) { rememberSearch();target.function.toggle();focusSearch() }
    else if (target is ClickTarget.Utility) {
     val action=indexed().firstOrNull { it.entry.id==target.id }?.action
     if (action is SpotlightIndex.Action.OpenSetting && action.function in entries && action.setting.visible) {
      rememberSearch();action.function.toggle();focusSearch()
     } else runUtility(target.id)
    }
   }
   return
  }
  if (editor.isFocused) {
   if (event.isConfirmation) { if (!event.repeat()) activeSelection()?.let(::activate) }
   else if (editor.keyPressed(event)) applyModeCommand(false)
   return
  }
  when {
   event.isRight -> cycle(1)
   event.isLeft -> cycle(-1)
   event.isSelection && !event.repeat() -> focus?.let(::activate)
  }
 }


 fun charTyped(event:CharacterEvent):Boolean {
  if (modeMenuOpen) dismissModeMenu()
  if (!editor.isFocused) focusSearch()
  val consumed=editor.charTyped(event)
  if (consumed) applyModeCommand(false)
  return consumed
 }

 fun preeditUpdated(event:PreeditEvent?)=editor.isFocused && editor.preeditUpdated(event)

 fun expireFeedback() {
  if (feedback!=null && System.nanoTime() - feedbackTime > 4_000_000_000L) feedback=null
 }
}
