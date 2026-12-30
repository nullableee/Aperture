package why.nully.cry.client.core.functions.visual

import com.mojang.blaze3d.platform.InputConstants
import meteordevelopment.orbit.EventHandler
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.phys.Vec3
import org.slf4j.LoggerFactory
import why.nully.cry.client.Aperture
import why.nully.cry.client.core.config.Appearance
import why.nully.cry.client.core.config.AppearanceStore
import why.nully.cry.client.core.events.EventRender3D
import why.nully.cry.client.core.events.EventTick
import why.nully.cry.client.core.functions.Category
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.functions.ui.DynamicIsland
import why.nully.cry.client.core.settings.ChoiceOption
import why.nully.cry.client.core.settings.ChoiceSetting
import why.nully.cry.client.core.settings.FloatSetting
import why.nully.cry.client.graphics.rendering.world.*

class SpatialGlass:Function("Spatial Glass",Category.visual,"Place spatial glass with optional local visual controls",defaultKey=InputConstants.KEY_F10) {
 private val scale=setting(FloatSetting("scale","Size",1f,.65f,1.5f,.05f,"Scale the spatial panel"))
 private val opacity=setting(FloatSetting("opacity","Opacity",1f,.2f,1f,.05f,"Scale opacity of the glass mesh"))
 private val content=setting(ChoiceSetting("content","Content","controls",
  listOf(ChoiceOption("controls","Controls"),ChoiceOption("glass","Glass only")),"Show local visual controls or just glass"))
 @Volatile private var session:SpatialGlassSession<ClientLevel>?=null
 @Volatile private var visible:VisibleSpatialTile?=null

 override fun onEnable() {
  val level=Minecraft.getInstance().level
  if (level==null) disable()
  else session=SpatialGlassSession(level)
 }

 override fun onDisable() { session=null;visible=null }

 @EventHandler private fun tick(event:EventTick) {
  if (session?.matches(Minecraft.getInstance().level)==false) disable()
 }

 private fun island()=Aperture.instance.functions[DynamicIsland::class.java]

 private fun state(island:DynamicIsland?)=SpatialControlState(
  island?.enabled==true,AppearanceStore.current==Appearance.light,island?.screenshotPreviewEnabled==true,island!=null
 )

 @EventHandler private fun render(event:EventRender3D) {
  val current=session
  val size=scale.value
  if (current==null || !event.cameraYaw.isFinite() || !event.cameraPitch.isFinite()) { visible=null;return }
  val mesh=current.mesh(event.level,event.canvas.camera,event.cameraYaw,event.cameraPitch,size,opacity.value)
  if (mesh==null || !mesh.draw(event.canvas) || content.value!="controls") { visible=null;return }
  if (!SpatialControlsLayout.frontFacing(mesh.anchor,event.canvas.camera)) { visible=null;return }
  val currentState=state(island())
  val client=Minecraft.getInstance()
  val player=client.player
  val hover=if (player!=null && SpatialControlInput.canInteract(client,player,event.level)) {
   SpatialControlInput.visibleHit(event.level,player,mesh.anchor,size.toDouble(),event.canvas.camera,
    SpatialControlsLayout.forward(event.cameraYaw,event.cameraPitch))?.tile?.takeIf(currentState::available)
  } else null
  val complete=SpatialControlsLayout.draw(event.canvas,mesh.anchor,size.toDouble(),currentState,hover)
  visible=if (complete && hover!=null) VisibleSpatialTile(current,mesh.anchor,size,hover,currentState.active(hover),System.nanoTime()) else null
 }

 /** Called once for a fresh attack press, never from frame extraction. */
 internal fun activateControl(client:Minecraft,player:LocalPlayer):Boolean {
  if (!enabled || content.value!="controls") return false
  val current=session ?: return false
  val frame=visible ?: return false
  val level=client.level ?: return false
  val size=scale.value
  if (!current.matches(level) || !frame.fresh(current,size,System.nanoTime()) ||
   !SpatialControlInput.canInteract(client,player,level)) return false
  val island=island()
  val currentState=state(island)
  if (!currentState.available(frame.tile) || currentState.active(frame.tile)!=frame.active) return false
  val camera=client.gameRenderer.mainCamera()
  val forward=camera.forwardVector()
  val visualHit=SpatialControlInput.visibleHit(level,player,frame.anchor,size.toDouble(),camera.position(),
   Vec3(forward.x().toDouble(),forward.y().toDouble(),forward.z().toDouble()))
  if (visualHit?.tile!=frame.tile) return false
  val currentHit=SpatialControlInput.visibleHit(level,player,frame.anchor,size.toDouble(),player.eyePosition,player.getViewVector(1f))
  if (currentHit?.tile!=frame.tile) return false
  // Invalidate the snapshot before applying a local action; do not activate again on stale state.
  visible=null
  try {
   SpatialControlActions(
    island={ island?.toggle() },
    appearance={ AppearanceStore.choose(if (AppearanceStore.current==Appearance.light) Appearance.dark else Appearance.light) },
    screenshot={ island?.toggleScreenshotPreview() }
   ).perform(frame.tile)
  } catch (error:Exception) {
   LoggerFactory.getLogger("Aperture/SpatialControls").warn("Could not activate spatial control {}",frame.tile,error)
  }
  return true
 }
}
