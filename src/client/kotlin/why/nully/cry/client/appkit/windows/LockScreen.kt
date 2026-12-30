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
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import why.nully.cry.client.appkit.views.LockAction
import why.nully.cry.client.appkit.views.LockScreenView
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.core.config.AppearanceStore
import java.lang.ref.WeakReference

internal class LockScreen(private val previous:TitleScreen):Screen(Component.literal("Aperture")) {
 private val view=LockScreenView()
 private var focus=LockAction.singleplayer
 private var keyboardFocus=false
 private var pointerX=Double.NaN
 private var pointerY=Double.NaN

 private fun label(action:LockAction)=when (action) {
  LockAction.singleplayer -> Component.translatable("menu.singleplayer")
  LockAction.multiplayer -> Component.translatable("menu.multiplayer")
  LockAction.realms -> Component.literal("Realms")
  LockAction.options -> text("options","Settings")
  LockAction.quit -> Component.translatable("menu.quit")
  LockAction.vanilla -> escape()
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
  return text("realmsDisabled","Realms is not available for your account.")
 }
 private fun escape()=text("escape","Esc: Minecraft menu")

 override fun extractBackground(graphics:GuiGraphicsExtractor) {
  if (width<=0 || height<=0) return
  val l=view.frame(width,height,graphics.mouseX().toFloat(),graphics.mouseY().toFloat(),focus.takeIf { keyboardFocus },disabledReason(LockAction.multiplayer)?.string,disabledReason(LockAction.realms)?.string,escape().string,label(LockAction.quit).string)
  val texture=minecraft.textureManager.getTexture(wallpaper)
  val gpu=texture.textureView();val w=gpu.getWidth(0);val h=gpu.getHeight(0)
  if (w<=0 || h<=0 || w==MissingTextureAtlasSprite.MISSING_IMAGE_WIDTH && h==MissingTextureAtlasSprite.MISSING_IMAGE_HEIGHT) {
   extractPanorama(graphics);return
  }
  val uv=l.crop(w,h)
  graphics.blit(gpu,texture.sampler(),0,0,width,height,uv.x,uv.right,uv.y,uv.bottom)
 }
 override fun extractRenderState(graphics:GuiGraphicsExtractor) {
  if (view.hovered?.let(::available)==true) graphics.requestCursor(CursorTypes.POINTING_HAND)
 }
 internal fun paint(canvas:Render2D) {
  view.paint(canvas,{ label(it).string },focus.takeIf { keyboardFocus },AppearanceStore.current,AppearanceStore.glassPreference)
 }

 private fun activate(action:LockAction) {
  if (!available(action)) { scheduleNarration();return }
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
  val entries=LockAction.entries
  focus=if (!keyboardFocus) entries[if (step<0) entries.lastIndex else 0] else entries[Math.floorMod(focus.ordinal+step,entries.size)]
  keyboardFocus=true;scheduleNarration()
 }
 override fun mouseMoved(x:Double,y:Double) {
  if (x!=pointerX || y!=pointerY) { keyboardFocus=false;pointerX=x;pointerY=y }
 }
 override fun mouseClicked(event:MouseButtonEvent,doubleClick:Boolean):Boolean {
  if (event.isLeftMouse && !doubleClick) {
   keyboardFocus=false
   view.hit(event.x().toFloat(),event.y().toFloat())?.let(::activate)
  }
  return true
 }
 override fun keyPressed(event:KeyEvent):Boolean {
  if (event.isEscape && !event.repeat()) { onClose();return true }
  when {
   event.isCycleFocus && !event.repeat() -> cycle(if (event.hasShiftDown()) -1 else 1)
   event.isLeft || event.isUp -> cycle(-1)
   event.isRight || event.isDown -> cycle(1)
   event.isSelection && !event.repeat() -> {
    if (!keyboardFocus) focus=LockAction.singleplayer
    keyboardFocus=true;activate(focus)
   }
  }
  return true
 }
 override fun updateNarrationState(output:NarrationElementOutput) {
  super.updateNarrationState(output)
  val selected=if (keyboardFocus) focus else view.hovered
  if (selected!=null) output.add(NarratedElementType.POSITION,label(selected))
  output.add(NarratedElementType.HINT,selected?.let(::disabledReason) ?: escape())
 }
 override fun onClose() {
  bypassed=WeakReference(previous)
  minecraft.gui.setScreen(previous)
 }
 override fun isPauseScreen()=false
 override fun isInputCaptured()=true

 companion object {
  private val wallpaper=Identifier.fromNamespaceAndPath("aperture","textures/gui/lock_wallpaper.png")
  private var bypassed=WeakReference<TitleScreen>(null)
  private fun text(key:String,fallback:String)=Component.translatableWithFallback("aperture.lock."+key,fallback)
  fun create(client:Minecraft,title:TitleScreen):LockScreen? {
   if (title.javaClass!=TitleScreen::class.java || bypassed.get()===title || client.isDemo() || client.options.onboardAccessibility ||
    java.lang.Boolean.getBoolean("aperture.vanillaTitle")) return null
   return LockScreen(title)
  }
 }
}
