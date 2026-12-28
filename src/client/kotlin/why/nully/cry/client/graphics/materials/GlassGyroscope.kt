package why.nully.cry.client.graphics.materials

import net.minecraft.client.Minecraft
import why.nully.cry.client.graphics.animation.GlassTilt

internal object GlassGyroscope {
 private val tilt=GlassTilt()
 private var levelId=0
 private var cameraId=0
 private var firstPerson=false
 private val active=!java.lang.Boolean.getBoolean("aperture.disableGyro")

 fun sample(client:Minecraft) {
  if (!active) return
  if (!client.isWindowActive) { tilt.reset();return }
  val state=client.gameRenderer.gameRenderState()
  val view=state.levelRenderState.cameraRenderState
  val grabbed=client.mouseHandler.isMouseGrabbed
  if (grabbed && (!state.shouldRenderLevel || view==null || !view.initialized)) { tilt.reset();return }
  val level=System.identityHashCode(client.level)
  val entity=if (grabbed) System.identityHashCode(client.cameraEntity) else 0
  val first=grabbed && view?.isFirstPerson==true
  if (level!=levelId || entity!=cameraId || first!=firstPerson) {
   tilt.reset();levelId=level;cameraId=entity;firstPerson=first
  }
  val now=System.nanoTime()
  if (grabbed) {
   tilt.sample(now,true,view.yRot.toDouble(),view.xRot.toDouble())
  } else {
   val window=client.window
   val w=window.guiScaledWidth
   val h=window.guiScaledHeight
   if (w<=0 || h<=0) { tilt.reset();return }
   val mouse=client.mouseHandler
   tilt.sample(now,false,mouse.getScaledXPos(window)*2.0/w-1.0,mouse.getScaledYPos(window)*2.0/h-1.0)
  }
 }

 fun lightX(amount:Float)=-0.56f+tilt.x*amount*1.04f
 fun lightY(amount:Float)=-0.86f+tilt.y*amount*0.70f
}
