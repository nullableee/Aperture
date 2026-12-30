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
import why.nully.cry.client.core.config.Appearance
import why.nully.cry.client.core.config.AppearanceStore
import why.nully.cry.client.graphics.rendering.Render2D

internal class SetupSelection(initial:Appearance,private val save:(Appearance)->Boolean) {
 var selected=initial
  private set
 var focus=if (selected==Appearance.light) SetupTarget.light else SetupTarget.dark
  private set
 var error=false
  private set

 fun activate(target:SetupTarget):Boolean {
  focus=target
  when (target) {
   SetupTarget.light -> { selected=Appearance.light;error=false }
   SetupTarget.dark -> { selected=Appearance.dark;error=false }
   SetupTarget.continueButton -> {
    if (save(selected)) { error=false;return true }
    error=true
   }
  }
  return false
 }

 fun cycle(step:Int) {
  val entries=SetupTarget.entries
  focus=entries[Math.floorMod(focus.ordinal+step,entries.size)]
 }

 fun down() { focus=SetupTarget.continueButton }
 fun up() { focus=if (selected==Appearance.light) SetupTarget.light else SetupTarget.dark }
}

internal class SetupAssistantScreen(private val previous:TitleScreen):Screen(text("title","Choose your appearance")) {
 private val selection=SetupSelection(AppearanceStore.current,AppearanceStore::choose)
 private val view=SetupAssistantView(selection.selected)
 private var keyboardFocus=false
 private val selected get()=selection.selected
 private val focus get()=selection.focus
 private val error get()=selection.error

 override fun extractBackground(graphics:GuiGraphicsExtractor) {}

 override fun extractRenderState(graphics:GuiGraphicsExtractor) {
  val x=graphics.mouseX().toFloat();val y=graphics.mouseY().toFloat()
  view.frame(width,height,x,y,selected)
  if (view.hit(x,y)!=null) graphics.requestCursor(CursorTypes.POINTING_HAND)
 }

 internal fun paint(canvas:Render2D) {
  val labels=SetupLabels(text("title","Choose your appearance").string,
   text("subtitle","Choose how Aperture looks throughout the client.").string,
   text("light","Light").string,text("dark","Dark").string,text("continue","Continue").string,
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
   event.isLeft || event.isRight -> activate(if (event.isLeft) SetupTarget.light else SetupTarget.dark)
   event.isDown -> selection.down()
   event.isUp -> selection.up()
   event.isSelection && !event.repeat() -> activate(focus)
  }
  return true
 }

 override fun updateNarrationState(output:NarrationElementOutput) {
  super.updateNarrationState(output)
  val label=when (focus) {
   SetupTarget.light -> text("light","Light")
   SetupTarget.dark -> text("dark","Dark")
   SetupTarget.continueButton -> text("continue","Continue")
  }
  val active=focus==SetupTarget.light && selected==Appearance.light || focus==SetupTarget.dark && selected==Appearance.dark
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
