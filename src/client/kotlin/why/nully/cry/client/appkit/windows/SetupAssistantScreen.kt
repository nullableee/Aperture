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
import why.nully.cry.client.appkit.views.SetupStage
import why.nully.cry.client.appkit.views.SetupTarget
import why.nully.cry.client.core.config.AppearancePreference
import why.nully.cry.client.core.config.AppearanceStore
import why.nully.cry.client.core.config.GlassPreference
import why.nully.cry.client.graphics.rendering.Render2D

internal class SetupSelection(initial:AppearancePreference,material:GlassPreference,private val save:(AppearancePreference,GlassPreference)->Boolean) {
 var selected=initial
  private set
 var selectedGlass=material
  private set
 var stage=SetupStage.appearance
  private set
 var focus=target(initial)
  private set
 var error=false
  private set

 fun activate(action:SetupTarget):Boolean {
  if (action !in stage.targets) return false
  focus=action
  val preference=action.preference;val glass=action.glass
  when {
   preference!=null -> { selected=preference;error=false }
   glass!=null -> { selectedGlass=glass;error=false }
   action==SetupTarget.backButton -> {
    stage=SetupStage.appearance;focus=target(selected);error=false
   }
   stage==SetupStage.appearance -> {
    stage=SetupStage.material;focus=target(selectedGlass);error=false
   }
   else -> {
    if (save(selected,selectedGlass)) { error=false;return true }
    error=true
   }
  }
  return false
 }

 fun cycle(step:Int) {
  val entries=stage.targets
  focus=entries[Math.floorMod(entries.indexOf(focus)+step,entries.size)]
 }

 fun horizontal(step:Int):SetupTarget {
  val choices=if (focus in stage.choices) stage.choices else stage.actions
  val next=choices[Math.floorMod(choices.indexOf(focus)+step,choices.size)]
  if (next in stage.choices) activate(next) else focus=next
  return focus
 }

 fun down() {
  if (focus in stage.choices) focus=SetupTarget.continueButton
 }
 fun up() {
  if (focus in stage.actions) focus=if (stage==SetupStage.appearance) target(selected) else target(selectedGlass)
 }

 private fun target(value:AppearancePreference)=SetupTarget.entries.first { it.preference==value }
 private fun target(value:GlassPreference)=SetupTarget.entries.first { it.glass==value }
}

internal class SetupAssistantScreen(private val previous:TitleScreen):Screen(text("title","Choose your appearance")) {
 private val selection=SetupSelection(AppearanceStore.preference,AppearanceStore.glassPreference,AppearanceStore::choose)
 private val view=SetupAssistantView(selection.selected,selection.selectedGlass,AppearanceStore.systemAppearance)
 private var keyboardFocus=false
 private val selected get()=selection.selected
 private val selectedGlass get()=selection.selectedGlass
 private val focus get()=selection.focus
 private val first get()=selection.stage==SetupStage.appearance
 private fun step()=if (first) text("stepAppearance","Step 1 of 2") else text("stepMaterial","Step 2 of 2")
 private val error get()=selection.error

 override fun extractBackground(graphics:GuiGraphicsExtractor) {}

 override fun extractRenderState(graphics:GuiGraphicsExtractor) {
  val x=graphics.mouseX().toFloat();val y=graphics.mouseY().toFloat()
  view.frame(width,height,x,y,selected,selectedGlass,AppearanceStore.systemAppearance)
  if (view.hit(x,y)!=null) graphics.requestCursor(CursorTypes.POINTING_HAND)
 }

 internal fun paint(canvas:Render2D) {
  val labels=SetupLabels(text("title","Choose your appearance").string,
   text("subtitle","Choose how Aperture looks throughout the client.").string,
   text("system","System").string,text("light","Light").string,text("dark","Dark").string,text("continue","Continue").string,
   text("error","Could not save your choice. Try again.").string,text("preview","Spotlight Search").string,
   text("material","Choose your glass material").string,text("materialSubtitle","Choose between soft matte blur and refractive glass.").string,
   text("frosted","Frosted Glass").string,text("liquid","Liquid Glass").string,text("back","Back").string,text("done","Done").string,step().string)
  view.paint(canvas,labels,focus.takeIf { keyboardFocus },error)
 }

 private fun activate(target:SetupTarget) {
  val before=selection.stage
  if (selection.activate(target)) minecraft.gui.setScreen(previous)
  else if (before!=selection.stage) {
   view.switchStage(selection.stage)
   scheduleNarration()
  }
 }

 override fun mouseClicked(event:MouseButtonEvent,doubleClick:Boolean):Boolean {
  if (event.isLeftMouse && !doubleClick) {
   keyboardFocus=false
   view.hit(event.x().toFloat(),event.y().toFloat())?.let(::activate)
  }
  return true
 }

 override fun keyPressed(event:KeyEvent):Boolean {
  keyboardFocus=true
  when {
   event.isCycleFocus && !event.repeat() -> selection.cycle(if (event.hasShiftDown()) -1 else 1)
   event.isLeft || event.isRight -> selection.horizontal(if (event.isLeft) -1 else 1)
   event.isDown -> selection.down()
   event.isUp -> selection.up()
   event.isEscape && !first && !event.repeat() -> activate(SetupTarget.backButton)
   event.isSelection && !event.repeat() -> activate(focus)
  }
  return true
 }

 override fun getNarrationMessage():Component=step().copy().append(". ").append(if (first) text("title","Choose your appearance") else text("material","Choose your glass material"))

 override fun updateNarrationState(output:NarrationElementOutput) {
  super.updateNarrationState(output)
  val label=when (focus) {
   SetupTarget.system -> text("system","System")
   SetupTarget.light -> text("light","Light")
   SetupTarget.dark -> text("dark","Dark")
   SetupTarget.frosted -> text("frosted","Frosted Glass")
   SetupTarget.liquid -> text("liquid","Liquid Glass")
   SetupTarget.backButton -> text("back","Back")
   SetupTarget.continueButton -> if (first) text("continue","Continue") else text("done","Done")
  }
  val active=focus.selected(selected,selectedGlass)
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
