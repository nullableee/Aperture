package why.nully.cry.client.appkit.windows

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.cursor.CursorTypes
import net.minecraft.client.gui.GuiGraphicsExtractor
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
import why.nully.cry.client.appkit.views.ClickGuiState
import why.nully.cry.client.appkit.views.ClickGuiView
import why.nully.cry.client.appkit.views.ClickTarget
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.functions.ui.ClickGui
import why.nully.cry.client.core.functions.ui.DynamicIsland
import why.nully.cry.client.core.settings.Setting
import why.nully.cry.client.graphics.rendering.Render2D
import java.util.Locale

class ClickGuiScreen internal constructor(private val launcher:ClickGui) :
 Screen(Component.translatable("key.aperture.clickgui")) {
 private val view=ClickGuiView()
 private val entries=Aperture.instance.functions.all.filter { it!==launcher }
 private var windowFocused=true
 private var keyboardFocus=false
 private var presentationMotion:SpotlightPresentation?=SpotlightPresentation(true)
 private val closing get()=presentationMotion?.opening==false
 private var previewModePending:Pair<SpotlightMode,String>?=null
 private var previewSettingsPending=false

 private val binding=ClickGuiBindingController(
  entries,Aperture.instance.bindings,launcher,::captureFinished
 )
 private val modal=ClickGuiSettingsController(view,binding)
 private val search=ClickGuiSearchController(
  font,view,entries,launcher,binding,
  canOpenMode={ !closing && presentationMotion==null && modal.settings==null && !modal.settingsClosing },
  canSelectResults={ modal.settings==null },
  keyboardFocus={ keyboardFocus },
  openSettings=::openSettings,
  closeWindow=::onClose,
  minimizeWindow=::minimize
 )

 override fun extractBackground(graphics:GuiGraphicsExtractor) {}

 override fun extractRenderState(graphics:GuiGraphicsExtractor) {
  presentationMotion?.advance()
  val x=graphics.mouseX().toFloat()
  val y=graphics.mouseY().toFloat()
  if (presentationMotion==null && modal.settings==null) search.activeSelection()
  modal.validateChoice()
  val state=ClickGuiState(
   functions=entries,
   bindings=binding.keys,
   query=search.query,
   searchFocused=search.focused,
   capturing=binding.capturing,
   focus=if (keyboardFocus) search.focus else null,
   scroll=search.scroll,
   closing=closing,
   caret=search.caret,
   selection=search.anchor,
   settings=modal.settings,
   settingsClosing=modal.settingsClosing,
   settingsFocus=if (keyboardFocus) modal.settingsFocus else null,
   settingsScroll=modal.settingsScroll,
   presentationVisibility=presentationMotion?.visibility ?: 1f,
   presentationActive=presentationMotion!=null,
   selectedResult=search.selectedResult,
   mode=search.mode,
   selectedUtility=search.selectedUtility,
   feedback=search.feedback,
   moduleCategory=search.moduleCategory,
   modeMenuOpen=search.modeMenuOpen,
   viewOption=search.viewOption(),
   presentationScaleProgress=presentationMotion?.scaleProgress ?: 1f,
   quickKeys=Aperture.instance.quickKeys.snapshot(),
   choiceMenu=modal.choiceMenu,
   choiceFocus=modal.choiceFocus,
   choiceScroll=modal.choiceScroll
  )
  view.frame(width,height,x,y,state)
  modal.afterChoiceFrame(state)
  search.afterFrame(presentationMotion==null)
  modal.afterSettingsFrame()
  if (presentationMotion==null && modal.settings==null) search.revealSelection()
  if (closing || presentationMotion!=null) return
  when (view.hit(x,y)) {
   ClickTarget.Search -> graphics.requestCursor(CursorTypes.IBEAM)
   ClickTarget.SettingsDismiss,ClickTarget.SettingChoiceDismiss,null -> {}
   else -> graphics.requestCursor(CursorTypes.POINTING_HAND)
  }
 }

 internal fun paint(canvas:Render2D) { view.paint(canvas) }

 internal fun allowsIslandPresentation() =
  modal.settings==null && !modal.settingsClosing && !view.settingsActive

 internal fun allowsIslandInteraction()=allowsIslandPresentation() &&
  presentationMotion==null && !closing && binding.capturing==null && !search.modeMenuOpen

 override fun isPauseScreen()=false
 override fun isInputCaptured()=true

 internal fun previewMode(next:SpotlightMode,query:String="") {
  if (presentationMotion!=null) {
   previewModePending=next to query
   return
  }
  search.previewMode(next,query)
 }

 internal fun openSettings(fn:Function) { openSettings(fn,null) }

 private fun openSettings(fn:Function,setting:Setting<*>?) {
  if (closing || presentationMotion!=null || modal.settings!=null || fn !in entries) return
  if (setting!=null && (!setting.visible || setting !in fn.settings)) return
  search.setTarget(ClickTarget.Settings(fn))
  search.selecting=false
  binding.capturing=null
  binding.closeOnRelease=null
  if (modal.open(fn,setting)) keyboardFocus=true
 }

 internal fun previewSettings() {
  if (presentationMotion!=null) {
   previewSettingsPending=true
   return
  }
  entries.firstOrNull { it.settings.any { setting -> setting.visible } }?.let(::openSettings)
 }

 private fun captureFinished() {
  if (modal.settings==null) search.focusSearch()
 }

 private fun minimize() {
  if (presentationMotion!=null || modal.settings!=null) return
  modal.commitSettings()
  search.selecting=false
  binding.capturing=null
  modal.clearSlider()
  binding.closeOnRelease=null
  search.modeMenuOpen=false
  search.setTarget(null)
  presentationMotion=SpotlightPresentation(false)
 }

 private fun finishPresentation() {
  val motion=presentationMotion ?: return
  presentationMotion=null
  if (!motion.opening && minecraft.gui.screen()===this) {
   super.onClose()
  } else {
   if (minecraft.isWindowActive) search.focusSearch()
   previewModePending?.let {
    previewModePending=null
    previewMode(it.first,it.second)
   }
   if (previewSettingsPending) {
    previewSettingsPending=false
    previewSettings()
   }
  }
 }

 override fun mouseClicked(event:MouseButtonEvent,doubleClick:Boolean):Boolean {
  if (presentationMotion!=null) {
   if (binding.isLauncher(InputConstants.Type.MOUSE.getOrCreate(event.button()))) {
    presentationMotion?.reverse()
   }
   return true
  }
  if (closing || modal.settingsClosing || (modal.settings==null && view.settingsActive)) return true
  binding.closeOnRelease=null
  keyboardFocus=false
  val key=InputConstants.Type.MOUSE.getOrCreate(event.button())
  if (modal.choiceBlocking) {
   modal.clickChoice(event)
   return true
  }
  if (binding.capturing!=null) {
   binding.acceptKey(key)
   return true
  }
  if (event.isLeftMouse && allowsIslandInteraction() &&
   Aperture.instance.functions[DynamicIsland::class.java]?.click(
    this,event.x().toFloat(),event.y().toFloat()
   )==true
  ) {
   search.selecting=false
   return true
  }
  val target=view.hit(event.x().toFloat(),event.y().toFloat())
  if (modal.settings!=null) {
   modal.click(event,target)
   return true
  }
  search.click(event,doubleClick,target,key)
  return true
 }

 override fun mouseDragged(event:MouseButtonEvent,dx:Double,dy:Double):Boolean {
  if (presentationMotion!=null || closing || modal.settingsClosing || modal.choiceBlocking ||
   (modal.settings==null && view.settingsActive) || !event.isLeftMouse
  ) return true
  if (modal.settings!=null) modal.drag(event.x().toFloat())
  else search.drag(event.x().toFloat())
  return true
 }

 override fun mouseReleased(event:MouseButtonEvent):Boolean {
  if (presentationMotion!=null || modal.choiceBlocking) return true
  if (event.isLeftMouse) {
   search.selecting=false
   modal.releaseSlider()
  }
  return true
 }

 override fun mouseScrolled(x:Double,y:Double,horizontal:Double,vertical:Double):Boolean {
  if (presentationMotion!=null || closing || modal.settingsClosing ||
   (modal.settings==null && view.settingsActive) || binding.capturing!=null || !vertical.isFinite()
  ) return true
  if (modal.choiceBlocking) {
   modal.scrollChoice(x,y,vertical)
   return true
  }
  if (modal.settings!=null) modal.scroll(x,y,vertical)
  else search.scroll(x,y,vertical)
  return true
 }

 override fun keyPressed(event:KeyEvent):Boolean {
  // Preserve priority: animation, nested choice menu, key capture, settings, then Spotlight.
  if (presentationMotion!=null) {
   if (!event.repeat() && binding.isLauncher(InputConstants.getKey(event))) presentationMotion?.reverse()
   return true
  }
  if (closing || modal.settingsClosing || (modal.settings==null && view.settingsActive)) return true
  keyboardFocus=true
  val code=event.key()
  if (binding.closeOnRelease!=code) binding.closeOnRelease=null
  if (modal.choiceBlocking) {
   modal.keyChoice(event)
   return true
  }
  if (binding.handleCapture(event)) return true
  val launcherKey=binding.isLauncher(InputConstants.getKey(event))
  if (modal.settings!=null) {
   modal.key(event,launcherKey)
   return true
  }
  search.key(event,launcherKey)
  return true
 }

 override fun keyReleased(event:KeyEvent):Boolean {
  if (presentationMotion!=null || modal.choiceBlocking) return true
  if (binding.closeOnRelease==event.key()) {
   binding.closeOnRelease=null
   minimize()
   return true
  }
  return super.keyReleased(event)
 }

 override fun charTyped(event:CharacterEvent):Boolean {
  if (modal.choiceBlocking) return true
  if (closing || presentationMotion!=null || modal.settings!=null ||
   modal.settingsClosing || binding.capturing!=null
  ) return false
  return search.charTyped(event)
 }

 override fun preeditUpdated(event:PreeditEvent?) =
  !closing && presentationMotion==null && modal.settings==null && search.preeditUpdated(event)

 override fun tick() {
  search.expireFeedback()
  val active=minecraft.isWindowActive
  modal.validateChoice()
  if (!active && windowFocused) {
   modal.dismissChoice(false)
   binding.closeOnRelease=null
   binding.capturing=null
   search.selecting=false
   modal.focusLost()
   if (modal.settings==null) search.setTarget(null)
  } else if (active && !windowFocused && modal.settings==null && presentationMotion==null && !closing) {
   search.focusSearch()
  }
  windowFocused=active
  if (presentationMotion?.advance()==true) {
   finishPresentation()
   return
  }
  if (modal.finishClosing() && active) search.focusSearch()
 }

 override fun onClose() {
  if (presentationMotion!=null) return
  if (modal.choiceBlocking) {
   modal.dismissChoice()
   return
  }
  if (modal.settings!=null) {
   modal.closeSettings()
   return
  }
  minimize()
 }

 override fun resize(width:Int,height:Int) {
  modal.dismissChoice()
  super.resize(width,height)
 }

 override fun removed() {
  modal.dismissChoice(false)
  presentationMotion=null
  previewSettingsPending=false
  previewModePending=null
  modal.removed()
  binding.capturing=null
  search.setTarget(null)
  launcher.detached(this)
  super.removed()
 }

 override fun updateNarrationState(output:NarrationElementOutput) {
  super.updateNarrationState(output)
  val menu=modal.choiceMenu
  val option=menu?.options?.firstOrNull { it.id==modal.choiceFocus }
  if (menu!=null && option!=null) {
   val label=Component.translatableWithFallback(
    modal.settingKey(menu) + ".option." + option.id,option.label
   ).string
   output.add(NarratedElementType.HINT,modal.local(menu) + ": " + label)
   return
  }
  val text=when (val t=if (modal.settings!=null) modal.settingsFocus else search.focus) {
   null -> return
   ClickTarget.Search -> Component.translatable("aperture.gui.search").string + ": " + search.query +
    (search.selectedResult?.name ?: search.utilityEntries().firstOrNull { it.id==search.selectedUtility }?.title)
     ?.let { "; " + it }.orEmpty()
   is ClickTarget.Mode -> Component.translatableWithFallback(
    "aperture.gui.spotlight." + t.mode.name,t.mode.name
   ).string
   is ClickTarget.Utility -> search.utilityEntries().firstOrNull { it.id==t.id }?.let {
    it.title + ": " + (it.value ?: it.detail)
   } ?: return
   ClickTarget.Close -> Component.translatable("gui.close").string
   ClickTarget.Minimize -> Component.translatable("aperture.gui.minimize").string
   ClickTarget.Zoom -> Component.translatable("aperture.gui.zoom").string
   ClickTarget.Back -> Component.translatable("aperture.gui.back").string
   ClickTarget.Forward -> Component.translatable("aperture.gui.forward").string
   ClickTarget.ClearSearch -> Component.translatable("aperture.gui.clearQuery").string
   ClickTarget.ModeMenu -> Component.translatableWithFallback(
    "aperture.gui.spotlight.viewOptions", "View options"
   ).string
   is ClickTarget.ViewOption -> Component.translatableWithFallback(
    "aperture.gui.spotlight.view." + t.option.name,t.option.title
   ).string
   ClickTarget.AllSections -> Component.translatableWithFallback("aperture.gui.spotlight.all", "All").string
   ClickTarget.SettingsDismiss,ClickTarget.Titlebar,ClickTarget.SettingChoiceDismiss -> return
   ClickTarget.SettingsDone -> Component.translatable("aperture.gui.done").string
   ClickTarget.SettingsReset -> Component.translatable("aperture.gui.reset").string
   is ClickTarget.Settings -> t.function.name + ": " + Component.translatable("aperture.gui.settings").string
   is ClickTarget.SettingToggle -> modal.local(t.setting) + ": " +
    Component.translatable(if (t.setting.value) "options.on" else "options.off").string
   is ClickTarget.SettingSlider -> modal.local(t.setting) + ": " + String.format(Locale.ROOT, "%.2f",t.setting.value)
   is ClickTarget.SettingChoice -> modal.local(t.setting) + ": " +
    (t.setting.options.firstOrNull { it.id==t.setting.value }?.let {
     Component.translatableWithFallback(modal.settingKey(t.setting) + ".option." + it.id,it.label).string
    } ?: t.setting.value)
   is ClickTarget.SettingChoiceOption -> t.setting.options.firstOrNull { it.id==t.optionId }?.let {
    Component.translatableWithFallback(modal.settingKey(t.setting) + ".option." + it.id,it.label).string
   } ?: return
   is ClickTarget.SettingColor -> modal.local(t.setting) + ": " + String.format(Locale.ROOT, "#%08X",t.color)
   is ClickTarget.Section -> Component.translatable("aperture.gui." + t.category.name).string
   is ClickTarget.Toggle -> t.function.name + ": " +
    Component.translatable(if (t.function.enabled) "options.on" else "options.off").string
   is ClickTarget.Bind -> t.function.name + ": " + (
    if (binding.capturing!=null) Component.translatable("aperture.gui.capture").string
    else binding.keys[t.function].orEmpty()
   )
  }
  output.add(NarratedElementType.HINT,text)
 }
}
