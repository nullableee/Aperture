package why.nully.cry.client.appkit.windows

import com.mojang.blaze3d.platform.cursor.CursorTypes
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import why.nully.cry.client.appkit.views.SetupAssistantView
import why.nully.cry.client.appkit.views.SetupLabels
import why.nully.cry.client.appkit.views.SetupTarget
import why.nully.cry.client.core.config.AppearancePreference
import why.nully.cry.client.core.config.AppearanceStore
import why.nully.cry.client.graphics.rendering.Render2D

internal class SetupSelection(initial:AppearancePreference,private val save:(AppearancePreference)->Boolean) {
 var selected=initial
  private set
 var focus=target(initial)
  private set
 var error=false
  private set

 fun activate(target:SetupTarget):Boolean {
  focus=target
  val preference=target.preference
  if (preference!=null) { selected=preference;error=false }
  else {
   if (save(selected)) { error=false;return true }
   error=true
  }
  return false
 }

 fun cycle(step:Int) {
  val entries=SetupTarget.entries
  focus=entries[Math.floorMod(focus.ordinal+step,entries.size)]
 }

 fun horizontal(step:Int):SetupTarget {
  val choices=SetupTarget.entries.filter { it.preference!=null }
  val current=choices.indexOf(target(focus.preference ?: selected))
  return choices[Math.floorMod(current+step,choices.size)]
 }

 fun down() { focus=SetupTarget.continueButton }
 fun up() { focus=target(selected) }
 private fun target(value:AppearancePreference)=SetupTarget.entries.first { it.preference==value }
}

internal class SetupAssistantScreen(private val previous:TitleScreen):Screen(text("title","Choose your appearance")) {
 private val selection=SetupSelection(AppearanceStore.preference,AppearanceStore::choose)
 private val view=SetupAssistantView(selection.selected,AppearanceStore.systemAppearance)
 private var keyboardFocus=false
 private val selected get()=selection.selected
 private val focus get()=selection.focus
 private val error get()=selection.error

 override fun extractBackground(graphics:GuiGraphicsExtractor) {}

 override fun extractRenderState(graphics:GuiGraphicsExtractor) {
  val x=graphics.mouseX().toFloat();val y=graphics.mouseY().toFloat()
  view.frame(width,height,x,y,selected,AppearanceStore.systemAppearance)
  if (view.hit(x,y)!=null) graphics.requestCursor(CursorTypes.POINTING_HAND)
 }

 internal fun paint(canvas:Render2D) {
  val labels=SetupLabels(text("title","Choose your appearance").string,
   text("subtitle","Choose how Aperture looks throughout the client.").string,
   text("system","System").string,text("light","Light").string,text("dark","Dark").string,text("continue","Continue").string,
   text("error","Could not save your choice. Try again.").string,text("preview","Spotlight Search").string)
  view.paint(canvas,labels,focus.takeIf { keyboardFocus },error)
 }

 private fun activate(target:SetupTarget) {
  if (selection.activate(target)) minecraft.gui.setScreen(previous)
 }

 override fun mouseClicked(event:MouseButtonEvent,doubleClick:Boolean):Boolean {
  if (event.isLeftMouse) {
   keyboardFocus=false
   view.hit(event.x().toFloat(),event.y().toFloat())?.let(::activate)
  }
  return true
 }

 override fun keyPressed(event:KeyEvent):Boolean {
  keyboardFocus=true
  when {
   event.isCycleFocus && !event.repeat() -> selection.cycle(if (event.hasShiftDown()) -1 else 1)
   event.isLeft || event.isRight -> activate(selection.horizontal(if (event.isLeft) -1 else 1))
   event.isDown -> selection.down()
   event.isUp -> selection.up()
   event.isSelection && !event.repeat() -> activate(focus)
  }
  return true
 }

 override fun updateNarrationState(output:NarrationElementOutput) {
  super.updateNarrationState(output)
  val label=when (focus) {
   SetupTarget.system -> text("system","System")
   SetupTarget.light -> text("light","Light")
   SetupTarget.dark -> text("dark","Dark")
   SetupTarget.continueButton -> text("continue","Continue")
  }
  val active=focus.preference==selected
  output.add(NarratedElementType.POSITION,if (active) label.copy().append(", ").append(text("selected","Selected")) else label)
  if (error) output.add(NarratedElementType.HINT,text("error","Could not save your choice. Try again."))
 }

 override fun shouldCloseOnEsc()=false
 override fun onClose() {}
 override fun isPauseScreen()=false
 override fun isInputCaptured()=true

 companion object {
  private fun text(key:String,fallback:String)=Component.translatableWithFallback("aperture.setup."+key,fallback)
 }
}
