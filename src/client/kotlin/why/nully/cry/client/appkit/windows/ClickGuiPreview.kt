package why.nully.cry.client.appkit.windows

import com.mojang.blaze3d.pipeline.RenderTarget
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.Screenshot
import org.slf4j.LoggerFactory
import why.nully.cry.client.Aperture
import why.nully.cry.client.appkit.spotlight.SpotlightMode
import why.nully.cry.client.core.functions.ui.ClickGui

internal object ClickGuiPreview {
 private var pending=java.lang.Boolean.getBoolean("aperture.previewClickGui") && FabricLoader.getInstance().isDevelopmentEnvironment
 @Volatile private var capturePending=false
 private var firstFrame:Long?=null

 fun tick(app:Aperture) {
  if (!pending) return
  val mc=Minecraft.getInstance()
  if (mc.level==null || mc.player==null || mc.gui.screen()!=null || mc.gui.overlay()!=null) return
  pending=false
  app.functions[ClickGui::class.java]?.enable()
  (mc.gui.screen() as? ClickGuiScreen)?.let { screen ->
   val mode=SpotlightMode.entries.firstOrNull { it.name.equals(System.getProperty("aperture.previewSpotlightMode"),true) } ?: SpotlightMode.search
   val query=System.getProperty("aperture.previewSpotlightQuery").orEmpty()
   if (mode!=SpotlightMode.search || query.isNotEmpty()) screen.previewMode(mode,query)
   if (java.lang.Boolean.getBoolean("aperture.previewSettings")) screen.previewSettings()
  }
  capturePending=java.lang.Boolean.getBoolean("aperture.previewClickGuiScreenshot") && mc.gui.screen() is ClickGuiScreen
 }

 fun capture(mc:Minecraft,target:RenderTarget) {
  if (!capturePending) return
  if (mc.gui.screen() !is ClickGuiScreen) { capturePending=false;return }
  val now=System.nanoTime()
  val start=firstFrame
  if (start==null) { firstFrame=now;return }
  if (now-start<1_000_000_000L) return
  capturePending=false
  Screenshot.grab(mc.gameDirectory,target) { LoggerFactory.getLogger("Aperture").info("ClickGUI preview: {}",it.string) }
 }
}
