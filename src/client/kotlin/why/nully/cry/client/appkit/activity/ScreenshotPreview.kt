package why.nully.cry.client.appkit.activity

import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.network.chat.Component
import why.nully.cry.client.Aperture
import why.nully.cry.client.core.functions.ui.DynamicIsland
import java.util.function.Consumer

object ScreenshotPreview {
 private val buffer=ScreenshotPreviewBuffer()
 private val keyContext=ThreadLocal<Boolean>()

 @JvmStatic fun enterKey():Boolean {
  val previous=keyContext.get()==true
  keyContext.set(true)
  return previous
 }

 @JvmStatic fun leaveKey(previous:Boolean) {
  if (previous) keyContext.set(true) else keyContext.remove()
 }

 private class Callback(private val next:Consumer<Component>,val ticket:ScreenshotPreviewBuffer.Ticket):Consumer<Component> {
  override fun accept(message:Component)=next.accept(message)
 }

 // Invoked only by vanilla's ordinary screenshot entry point; all chat feedback is forwarded unchanged.
 @JvmStatic fun wrap(callback:Consumer<Component>):Consumer<Component> {
  if (keyContext.get()!=true) return callback
  return try {
   if (!Aperture.instance.initialized || Aperture.instance.functions[DynamicIsland::class.java]?.wantsScreenshotPreview()!=true) callback
   else Callback(callback,buffer.request(System.nanoTime()))
  } catch (_:Exception) { callback }
 }

 // The vanilla IO worker calls this only after the existing image was successfully written.
 // The image is borrowed synchronously, never retained or closed by Aperture.
 @JvmStatic fun saved(callback:Consumer<Component>,image:NativeImage) {
  val request=(callback as? Callback)?.ticket ?: return
  if (!buffer.accepts(request,System.nanoTime())) return
  try {
   val thumbnail=ScreenshotThumbnail.sample("screenshot:"+request.sequence,image.width,image.height,image::getPixel) ?: return
   buffer.publish(request,thumbnail,System.nanoTime())
  } catch (_:Exception) {
   // A preview failure must never interfere with the vanilla screenshot.
  }
 }

 internal fun clear()=buffer.clear()
 internal fun current(now:Long=System.nanoTime())=buffer.current(now)
}
