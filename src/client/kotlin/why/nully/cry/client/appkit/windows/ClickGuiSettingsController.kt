package why.nully.cry.client.appkit.windows

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import why.nully.cry.client.Aperture
import why.nully.cry.client.appkit.views.ClickGuiState
import why.nully.cry.client.appkit.views.ClickGuiView
import why.nully.cry.client.appkit.views.ClickTarget
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.settings.BooleanSetting
import why.nully.cry.client.core.settings.ChoiceSetting
import why.nully.cry.client.core.settings.ColorSetting
import why.nully.cry.client.core.settings.FloatSetting
import why.nully.cry.client.core.settings.Setting

internal class ChoiceMenuSelection {
 var setting:ChoiceSetting?=null
  private set
 var focus:String?=null
  private set

 fun open(value:ChoiceSetting) {
  setting=value
  focus=value.options.firstOrNull { it.id==value.value }?.id ?: value.options.firstOrNull()?.id
 }

 fun dismiss() {
  setting=null
  focus=null
 }

 fun move(step:Int) {
  val options=setting?.options ?: return
  if (options.isEmpty()) return
  val index=options.indexOfFirst { it.id==focus }
  focus=options[if (index<0) { if (step>=0) 0 else options.lastIndex } else Math.floorMod(index+step,options.size)].id
 }

 fun edge(last:Boolean) {
  val options=setting?.options ?: return
  focus=(if (last) options.lastOrNull() else options.firstOrNull())?.id
 }

 fun confirm(value:ChoiceSetting,id:String):Boolean? {
  if (setting!==value || !value.visible || value.options.none { it.id==id }) return null
  val changed=value.value!=id
  if (changed) value.value=id
  return changed
 }
}

/** Owns the settings dialog, modal focus, slider transactions and nested choice popup. */
internal class ClickGuiSettingsController(
 private val view:ClickGuiView,
 private val bindings:ClickGuiBindingController
) {
 var settings:Function?=null
  private set
 var settingsClosing=false
  private set
 private var settingsCloseTime=0L
 var settingsFocus:ClickTarget?=null
  private set
 var settingsScroll=0f
  private set
 private var settingsRevealPending=false

 private val choice=ChoiceMenuSelection()
 val choiceMenu get()=choice.setting
 val choiceFocus get()=choice.focus
 var choiceScroll=0f
  private set
 private var choiceRevealPending=false
 private var drawnChoiceMenu:ChoiceSetting?=null
 private var drawnChoiceScroll=0f
 val choiceBlocking get()=choiceMenu!=null || view.choiceMenuActive
 private var slider:ClickTarget.SettingSlider?=null
 private var dirty=false

 fun open(fn:Function,setting:Setting<*>?):Boolean {
  dismissChoice(false)
  settings=fn
  settingsClosing=false
  settingsScroll=0f
  settingsFocus=when (setting) {
   is BooleanSetting -> ClickTarget.SettingToggle(setting)
   is FloatSetting -> ClickTarget.SettingSlider(setting)
   is ChoiceSetting -> ClickTarget.SettingChoice(setting)
   is ColorSetting -> ClickTarget.SettingColor(setting,setting.value.takeIf { it in setting.palette } ?: setting.palette.first())
   null -> null
  }
  settingsRevealPending=settingsFocus!=null
  return settingsRevealPending
 }

 fun modalTarget(target:ClickTarget?):Boolean {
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

 private fun validChoice(setting:ChoiceSetting)=!settingsClosing && modalTarget(ClickTarget.SettingChoice(setting))

 fun dismissChoice(restoreFocus:Boolean=true) {
  val previous=choiceMenu
  choice.dismiss()
  choiceScroll=0f
  choiceRevealPending=false
  drawnChoiceMenu=null
  if (previous!=null) {
   if (restoreFocus && validChoice(previous)) settingsFocus=ClickTarget.SettingChoice(previous)
   else if ((settingsFocus as? ClickTarget.SettingChoice)?.setting===previous) settingsFocus=null
  }
 }

 private fun openChoice(setting:ChoiceSetting) {
  if (choiceBlocking || !view.settingsActive || !validChoice(setting)) return
  commitSettings()
  slider=null
  bindings.capturing=null
  choice.open(setting)
  choiceScroll=0f
  choiceRevealPending=true
  drawnChoiceMenu=null
 }

 private fun chooseOption(setting:ChoiceSetting,id:String) {
  if (choiceMenu!==setting || !validChoice(setting)) { dismissChoice(false);return }
  val changed=choice.confirm(setting,id) ?: return
  dismissChoice()
  if (changed) { dirty=true;commitSettings() }
 }

 private fun moveChoice(step:Int) {
  choice.move(step)
  choiceRevealPending=true
 }

 private fun edgeChoice(last:Boolean) {
  choice.edge(last)
  choiceRevealPending=true
 }

 fun commitSettings() {
  if (!dirty) return
  dirty=!Aperture.instance.saveSettings()
 }

 fun closeSettings() {
  if (settings==null || settingsClosing) return
  dismissChoice(false)
  commitSettings()
  slider=null
  bindings.capturing=null
  settingsClosing=true
  settingsRevealPending=false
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
  settingsFocus=if (target is ClickTarget.SettingChoice) ClickTarget.SettingChoice(target.setting) else target
  when (target) {
   ClickTarget.SettingsDismiss,ClickTarget.SettingsDone -> closeSettings()
   ClickTarget.SettingsReset -> { dismissChoice(false);fn.resetSettings();dirty=true;commitSettings() }
   is ClickTarget.SettingToggle -> { target.setting.value=!target.setting.value;dirty=true;commitSettings() }
   is ClickTarget.SettingSlider -> if (x==null) stepSlider(target.setting,1) else {
    slider=target
    setFraction(target,x)
   }
   is ClickTarget.SettingChoice -> openChoice(target.setting)
   is ClickTarget.SettingColor -> if (target.setting.value!=target.color) {
    target.setting.value=target.color;dirty=true;commitSettings()
   }
   is ClickTarget.Bind -> bindings.capturing=fn
   is ClickTarget.Toggle -> fn.toggle()
   else -> {}
  }
 }

 fun validateChoice() {
  choiceMenu?.takeUnless(::validChoice)?.let { dismissChoice(false) }
 }

 fun afterChoiceFrame(state:ClickGuiState) {
  drawnChoiceMenu=state.choiceMenu
  drawnChoiceScroll=state.choiceScroll
  if (choiceMenu!=null) {
   choiceScroll=choiceScroll.coerceIn(0f,view.choiceMaxScroll)
   if (choiceRevealPending && view.choiceMenuActive) {
    choiceFocus?.let { choiceScroll=view.revealChoice(it).coerceIn(0f,view.choiceMaxScroll) }
    choiceRevealPending=false
   }
  }
 }

 fun afterSettingsFrame() {
  settingsScroll=settingsScroll.coerceIn(0f,view.settingsMaxScroll)
  if (settingsRevealPending && view.settingsActive) {
   settingsFocus?.takeIf(::modalTarget)?.let {
    settingsScroll=view.reveal(it).coerceIn(0f,view.settingsMaxScroll)
   }
   settingsRevealPending=false
  }
 }

 fun clickChoice(event:MouseButtonEvent) {
  val menu=choiceMenu
  if (menu!=null && drawnChoiceMenu===menu && drawnChoiceScroll==choiceScroll && view.choiceMenuActive) {
   val hit=view.hit(event.x().toFloat(),event.y().toFloat())
   when {
    hit is ClickTarget.SettingChoiceOption && event.isLeftMouse && hit.setting===menu ->
     chooseOption(menu,hit.optionId)
    hit==ClickTarget.SettingChoiceDismiss || hit==null -> dismissChoice()
   }
  }
 }

 fun click(event:MouseButtonEvent,target:ClickTarget?) {
  if (!view.settingsActive) return
  commitSettings()
  slider=null
  if (event.isLeftMouse && target!=null && modalTarget(target)) {
   activateSettings(target,event.x().toFloat())
  } else if (event.isLeftMouse && view.settingsActive) {
   settingsFocus=null
  }
 }

 fun drag(x:Float) {
  slider?.let { setFraction(it,x) }
 }

 fun releaseSlider() {
  slider=null
  commitSettings()
 }

 fun scrollChoice(x:Double,y:Double,vertical:Double) {
  val menu=choiceMenu
  if (menu!=null && drawnChoiceMenu===menu && view.choiceMenuActive &&
   view.canScrollChoice(x.toFloat(),y.toFloat())) {
   choiceRevealPending=false
   choiceScroll=(choiceScroll - vertical.toFloat() * 20f).coerceIn(0f,view.choiceMaxScroll)
  }
 }

 fun scroll(x:Double,y:Double,vertical:Double) {
  if (!view.settingsActive) return
  val target=view.hit(x.toFloat(),y.toFloat())
  if (target is ClickTarget.SettingSlider && modalTarget(target) && slider==null && vertical!=0.0) {
   stepSlider(target.setting,if (vertical > 0.0) 1 else -1)
  } else if (view.canScroll(x.toFloat(),y.toFloat())) {
   settingsScroll=(settingsScroll - vertical.toFloat() * 25f).coerceIn(0f,view.settingsMaxScroll)
  }
 }

 private fun cycle(step:Int) {
  val targets=view.targets.filter { modalTarget(it) && it!=ClickTarget.SettingsDismiss }
  if (targets.isEmpty()) return
  val index=targets.indexOf(settingsFocus)
  val next=if (index < 0) {
   if (step > 0) 0 else targets.lastIndex
  } else Math.floorMod(index + step,targets.size)
  val target=targets[next]
  settingsFocus=target
  settingsScroll=view.reveal(target).coerceIn(0f,view.settingsMaxScroll)
 }

 fun keyChoice(event:KeyEvent) {
  val menu=choiceMenu ?: return
  if (!validChoice(menu)) {
   dismissChoice(false)
   return
  }
  when {
   event.isEscape || bindings.isLauncher(InputConstants.getKey(event)) -> if (!event.repeat()) dismissChoice()
   event.isCycleFocus -> moveChoice(if (event.hasShiftDown()) -1 else 1)
   event.isDown || event.isRight -> moveChoice(1)
   event.isUp || event.isLeft -> moveChoice(-1)
   event.key()==InputConstants.KEY_HOME -> edgeChoice(false)
   event.key()==InputConstants.KEY_END -> edgeChoice(true)
   event.isSelection && !event.repeat() -> choiceFocus?.let { chooseOption(menu,it) }
  }
 }

 fun key(event:KeyEvent,launcherKey:Boolean) {
  if (event.isEscape || launcherKey) {
   if (!event.repeat()) closeSettings()
   return
  }
  if (!view.settingsActive) return
  val focused=settingsFocus?.takeIf(::modalTarget)
  when {
   event.isCycleFocus -> cycle(if (event.hasShiftDown()) -1 else 1)
   focused is ClickTarget.SettingSlider && (event.isLeft || event.isRight) ->
    stepSlider(focused.setting,if (event.isRight) 1 else -1)
   focused is ClickTarget.SettingChoice && (event.isLeft || event.isRight) && !event.repeat() ->
    openChoice(focused.setting)
   event.isDown || event.isRight -> cycle(1)
   event.isUp || event.isLeft -> cycle(-1)
   event.isSelection && !event.repeat() -> focused?.let { activateSettings(it) }
  }
 }

 fun focusLost() {
  if (slider!=null) releaseSlider()
  settingsFocus=null
 }

 fun finishClosing():Boolean {
  if (!settingsClosing || !(view.settingsClosed || System.nanoTime() - settingsCloseTime > 750_000_000L)) {
   return false
  }
  settingsClosing=false
  settings=null
  settingsFocus=null
  settingsScroll=0f
  return true
 }

 fun clearSlider() { slider=null }

 fun removed() {
  commitSettings()
  slider=null
  settings=null
  settingsRevealPending=false
 }

 fun settingKey(setting:Setting<*>)="aperture.setting." + settings?.id + "." + setting.id

 fun local(setting:Setting<*>) =
  Component.translatableWithFallback(settingKey(setting),setting.label).string
}
