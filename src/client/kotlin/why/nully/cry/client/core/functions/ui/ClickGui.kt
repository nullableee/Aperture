package why.nully.cry.client.core.functions.ui

import com.mojang.blaze3d.platform.InputConstants
import meteordevelopment.orbit.EventHandler
import net.minecraft.client.Minecraft
import why.nully.cry.client.appkit.windows.ClickGuiScreen
import why.nully.cry.client.appkit.spotlight.SpotlightMode
import why.nully.cry.client.appkit.spotlight.SpotlightViewOption
import why.nully.cry.client.core.events.EventRender2D
import why.nully.cry.client.core.functions.Category
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.settings.ChoiceOption
import why.nully.cry.client.core.settings.ChoiceSetting

class ClickGui:Function("ClickGUI",Category.userInterface,"Open the Aperture control window",defaultKey=InputConstants.KEY_RSHIFT) {
 private var window:ClickGuiScreen?=null
 private val views=SpotlightMode.entries.associateWith { mode ->
  val options=SpotlightViewOption.choices(mode)
  setting(ChoiceSetting("spotlight."+mode.name,mode.name.replaceFirstChar { it.uppercase() }+" view",options.first().name,
   options.map { ChoiceOption(it.name,it.title) }))
 }

 internal fun viewOption(mode:SpotlightMode):SpotlightViewOption {
  val selected=views.getValue(mode).value
  return SpotlightViewOption.choices(mode).firstOrNull { it.name==selected } ?: SpotlightViewOption.default(mode)
 }

 internal fun selectViewOption(mode:SpotlightMode,option:SpotlightViewOption):Boolean {
  if (option !in SpotlightViewOption.choices(mode)) return false
  val setting=views.getValue(mode)
  if (setting.value==option.name) return false
  setting.value=option.name
  return true
 }


 override fun onEnable() {
  val client=Minecraft.getInstance()
  if (client.level==null || client.gui.screen()!=null || client.gui.overlay()!=null) { disable();return }
  val next=ClickGuiScreen(this)
  window=next
  try { client.gui.setScreen(next) }
  catch (error:Throwable) { window=null;throw error }
 }

 override fun onDisable() {
  val screen=window ?: return
  window=null
  val gui=Minecraft.getInstance().gui
  if (gui.screen()===screen) gui.setScreen(null)
 }

 internal fun detached(screen:ClickGuiScreen) {
  if (window!==screen) return
  window=null
  disable()
 }

 @EventHandler private fun render(event:EventRender2D) {
  val screen=window ?: return
  val gui=Minecraft.getInstance().gui
  if (gui.screen()===screen && gui.overlay()==null) screen.paint(event.canvas)
 }
}
