package why.nully.cry.client.appkit.windows

import com.mojang.blaze3d.platform.cursor.CursorTypes
import com.mojang.realmsclient.RealmsMainScreen
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen
import net.minecraft.client.gui.screens.options.OptionsScreen
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import why.nully.cry.client.appkit.views.LockAction
import why.nully.cry.client.appkit.views.LockScreenView
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.core.config.AppearanceStore
import java.lang.ref.WeakReference
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal class LockScreen(private val previous:TitleScreen):Screen(text("title","Aperture Lock Screen")) {
 private val view=LockScreenView()
 private var revealed=false
 private var focus=LockAction.singleplayer
 private var keyboardFocus=false

 private fun label(action:LockAction)=when (action) {
  LockAction.singleplayer -> text("singleplayer","Play")
  LockAction.multiplayer -> text("multiplayer","Multiplayer")
  LockAction.realms -> Component.literal("Realms")
  LockAction.options -> text("options","Settings")
  LockAction.quit -> text("quit","Quit")
  LockAction.vanilla -> text("vanilla","Minecraft")
 }
 private fun available(action:LockAction)=when(action) {
  LockAction.multiplayer -> minecraft.allowsMultiplayer()
  LockAction.realms -> minecraft.allowsMultiplayer() && minecraft.allowsRealms()
  else -> true
 }
 private fun disabledReason(action:LockAction):Component? {
  if (available(action)) return null
  if (!minecraft.allowsMultiplayer()) {
   if (minecraft.isNameBanned()) return Component.translatable("title.multiplayer.disabled.banned.name")
   val ban=minecraft.multiplayerBan()
   if (ban!=null) return Component.translatable(if (ban.expires()==null) "title.multiplayer.disabled.banned.permanent" else "title.multiplayer.disabled.banned.temporary")
   return Component.translatable("title.multiplayer.disabled")
  }
  return Component.translatable("title.multiplayer.disabled")
 }
 private fun hint()=text("hint","Click or press Enter to continue")
 private fun escape()=text("escape","Esc: Minecraft menu")

 override fun extractBackground(graphics:GuiGraphicsExtractor) {}
 override fun extractRenderState(graphics:GuiGraphicsExtractor) {
  view.frame(width,height,graphics.mouseX().toFloat(),graphics.mouseY().toFloat(),revealed)
  if (!revealed || view.hovered?.let(::available)==true) graphics.requestCursor(CursorTypes.POINTING_HAND)
 }

 internal fun paint(canvas:Render2D) {
  val locale=Locale.forLanguageTag(minecraft.options.languageCode.replace('_','-'))
  val now=LocalDateTime.now()
  val time=now.format(DateTimeFormatter.ofPattern("HH:mm",locale))
  val date=now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
  view.paint(canvas,time,date,hint().string,escape().string,LockAction.entries.associateWith { label(it).string },focus.takeIf { keyboardFocus },AppearanceStore.current,AppearanceStore.glassPreference,view.hovered?.let(::disabledReason)?.string,::available)
 }

 private fun reveal() {
  revealed=true
  scheduleNarration()
 }

 private fun activate(action:LockAction) {
  if (!revealed || !view.ready || !available(action)) return
  when(action) {
   LockAction.singleplayer -> minecraft.gui.setScreen(SelectWorldScreen(this))
   LockAction.multiplayer -> minecraft.gui.setScreen(if (minecraft.options.skipMultiplayerWarning) JoinMultiplayerScreen(this) else SafetyScreen(this))
   LockAction.realms -> minecraft.gui.setScreen(RealmsMainScreen(this))
   LockAction.options -> minecraft.gui.setScreen(OptionsScreen(this,minecraft.options))
   LockAction.quit -> minecraft.stop()
   LockAction.vanilla -> onClose()
  }
 }

 private fun cycle(step:Int) {
  val actions=LockAction.entries.filter(::available)
  focus=actions[Math.floorMod(actions.indexOf(focus)+step,actions.size)]
  scheduleNarration()
 }

 override fun mouseClicked(event:MouseButtonEvent,doubleClick:Boolean):Boolean {
  if (event.isLeftMouse && !doubleClick) {
   keyboardFocus=false
   if (!revealed) reveal() else view.hit(event.x().toFloat(),event.y().toFloat())?.let(::activate)
  }
  return true
 }

 override fun keyPressed(event:KeyEvent):Boolean {
  if (event.isEscape && !event.repeat()) { onClose();return true }
  if (!revealed) {
   if ((event.isSelection || event.isCycleFocus) && !event.repeat()) { keyboardFocus=true;reveal() }
   return true
  }
  keyboardFocus=true
  when {
   event.isCycleFocus && !event.repeat() -> cycle(if (event.hasShiftDown()) -1 else 1)
   event.isLeft || event.isRight -> cycle(if (event.isLeft) -1 else 1)
   event.isSelection && !event.repeat() -> activate(focus)
  }
  return true
 }

 override fun getNarrationMessage():Component=if (revealed) super.getNarrationMessage() else hint().copy().append(". ").append(escape())
 override fun updateNarrationState(output:NarrationElementOutput) {
  super.updateNarrationState(output)
  if (revealed) output.add(NarratedElementType.POSITION,label(focus))
  output.add(NarratedElementType.HINT,view.hovered?.let(::disabledReason) ?: if (revealed) escape() else hint())
 }
 override fun onClose() {
  bypassed=WeakReference(previous)
  minecraft.gui.setScreen(previous)
 }
 override fun isPauseScreen()=false
 override fun isInputCaptured()=true

 companion object {
  private var bypassed=WeakReference<TitleScreen>(null)
  private fun text(key:String,fallback:String)=Component.translatableWithFallback("aperture.lock."+key,fallback)
  fun create(client:Minecraft,title:TitleScreen):LockScreen? {
   if (title.javaClass!=TitleScreen::class.java || bypassed.get()===title || client.isDemo() || client.options.onboardAccessibility ||
    java.lang.Boolean.getBoolean("aperture.vanillaTitle")) return null
   return LockScreen(title)
  }
 }
}
