package why.nully.cry.client.core.functions.ui

import com.mojang.blaze3d.platform.InputConstants
import meteordevelopment.orbit.EventHandler
import net.minecraft.client.Minecraft
import why.nully.cry.client.appkit.windows.ClickGuiScreen
import why.nully.cry.client.core.events.EventRender2D
import why.nully.cry.client.core.functions.Category
import why.nully.cry.client.core.functions.Function

class ClickGui:Function("ClickGUI",Category.userInterface,"Open the Aperture control window",defaultKey=InputConstants.KEY_RSHIFT) {
 private var window:ClickGuiScreen?=null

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
