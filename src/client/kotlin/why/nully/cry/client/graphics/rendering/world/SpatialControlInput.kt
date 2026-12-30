package why.nully.cry.client.graphics.rendering.world

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import why.nully.cry.client.Aperture
import why.nully.cry.client.core.config.AppearancePreference
import why.nully.cry.client.core.functions.visual.SpatialGlass

internal class SpatialPressGate {
 private var holding=false
 private var owned=false

 fun releaseIfUp(down:Boolean) {
  if (!down) { holding=false;owned=false }
 }

 fun handle(clickCount:Int,down:Boolean,mouse:Boolean,activate:()->Boolean):Boolean {
  if (clickCount>0 && (mouse || !holding)) {
   val consumed=activate()
   holding=down
   owned=down && consumed
   return consumed
  }
  val consumed=holding && owned
  if (down) holding=true else releaseIfUp(false)
  return consumed
 }
}

internal data class VisibleSpatialTile @JvmOverloads constructor(
 val session:SpatialGlassSession<*>,val anchor:SpatialGlassAnchor,val scale:Float,
 val tile:SpatialTile,val active:Boolean,val time:Long,
 val appearancePreference:AppearancePreference=if (active) AppearancePreference.light else AppearancePreference.dark
) {
 fun fresh(current:SpatialGlassSession<*>?,size:Float,now:Long)=
  session===current && scale==size && now-time in 0L..250_000_000L

 fun matchesState(state:SpatialControlState)=state.available(tile) && state.active(tile)==active &&
  (tile!=SpatialTile.appearance || state.appearancePreference==appearancePreference)
}

internal class SpatialControlActions(
 private val island:()->Unit,private val appearance:()->Unit,private val screenshot:()->Unit
) {
 fun perform(tile:SpatialTile)=when(tile) {
  SpatialTile.island -> island()
  SpatialTile.appearance -> appearance()
  SpatialTile.screenshot -> screenshot()
 }
}

internal object SpatialControlInput {
 private val gate=SpatialPressGate()

 fun install() {
  ClientPreAttackCallback.EVENT.register { client,player,clickCount ->
   val attack=client.options.keyAttack
   val mouse=KeyMappingHelper.getBoundKeyOf(attack).type==InputConstants.Type.MOUSE
   gate.handle(clickCount,attack.isDown,mouse) {
    Aperture.instance.functions[SpatialGlass::class.java]?.activateControl(client,player)==true
   }
  }
  ClientTickEvents.END_CLIENT_TICK.register { client -> gate.releaseIfUp(client.options.keyAttack.isDown) }
 }

 fun canInteract(client:Minecraft,player:LocalPlayer,level:ClientLevel):Boolean {
  val camera=client.gameRenderer.mainCamera()
  return client.level===level && client.player===player && player.level()===level &&
   client.cameraEntity===player && client.options.cameraType.isFirstPerson &&
   camera.isInitialized && !camera.isDetached && client.isWindowActive && !client.isPaused &&
   client.mouseHandler.isMouseGrabbed && client.gui.screen()==null && client.gui.overlay()==null &&
   !player.isSpectator && player.isAlive && !player.isUsingItem
 }

 fun visibleHit(level:ClientLevel,player:LocalPlayer,anchor:SpatialGlassAnchor,scale:Double,origin:Vec3,direction:Vec3):SpatialTileHit? {
  return SpatialControlsLayout.visibleHit(anchor,scale,origin,direction,player.blockInteractionRange()) { from,point ->
   if (level.clip(ClipContext(from,point,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,player)).type!=HitResult.Type.MISS ||
    level.clip(ClipContext(from,point,ClipContext.Block.VISUAL,ClipContext.Fluid.ANY,player)).type!=HitResult.Type.MISS) true
   else level.getEntities(player,AABB(from,point).inflate(.5)) { !it.isSpectator && !it.isInvisible && it.isAlive }
    .any { it.boundingBox.contains(from) || it.boundingBox.clip(from,point).isPresent }
  }
 }
}
