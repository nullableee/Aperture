package why.nully.cry.client.core.functions.visual

import com.mojang.blaze3d.platform.InputConstants
import meteordevelopment.orbit.EventHandler
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import why.nully.cry.client.core.events.EventRender3D
import why.nully.cry.client.core.events.EventTick
import why.nully.cry.client.core.functions.Category
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.settings.FloatSetting
import why.nully.cry.client.graphics.rendering.world.SpatialGlassSession

class SpatialGlass:Function("Spatial Glass",Category.visual,"Place a frosted-style translucent glass panel in the world",defaultKey=InputConstants.KEY_F10) {
 private val scale=setting(FloatSetting("scale","Size",1f,.65f,1.5f,.05f,"Scale the spatial panel"))
 private val opacity=setting(FloatSetting("opacity","Opacity",1f,.2f,1f,.05f,"Scale opacity of the glass mesh"))
 @Volatile private var session:SpatialGlassSession<ClientLevel>?=null

 override fun onEnable() {
  val level=Minecraft.getInstance().level
  if (level==null) disable()
  else session=SpatialGlassSession(level)
 }

 override fun onDisable() { session=null }

 @EventHandler private fun tick(event:EventTick) {
  if (session?.matches(Minecraft.getInstance().level)==false) disable()
 }

 @EventHandler private fun render(event:EventRender3D) {
  if (!event.cameraYaw.isFinite() || !event.cameraPitch.isFinite()) return
  session?.mesh(event.level,event.canvas.camera,event.cameraYaw,event.cameraPitch,scale.value,opacity.value)?.draw(event.canvas)
 }
}
