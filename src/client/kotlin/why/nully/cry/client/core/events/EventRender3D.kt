package why.nully.cry.client.core.events

import net.minecraft.client.multiplayer.ClientLevel
import why.nully.cry.client.graphics.rendering.Render3D

class EventRender3D(val canvas:Render3D,val level:ClientLevel,val partialTick:Float,val cameraYaw:Float,val cameraPitch:Float)
