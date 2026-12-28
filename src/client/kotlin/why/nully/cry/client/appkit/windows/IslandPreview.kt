package why.nully.cry.client.appkit.windows

import com.mojang.blaze3d.pipeline.RenderTarget
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.Screenshot
import org.slf4j.LoggerFactory
import why.nully.cry.client.Aperture
import why.nully.cry.client.appkit.activity.media.LyricLine
import why.nully.cry.client.appkit.activity.media.MediaArtwork
import why.nully.cry.client.appkit.activity.media.MediaTrack
import why.nully.cry.client.core.functions.ui.DynamicIsland
import kotlin.math.*

internal object IslandPreview {
 val active=java.lang.Boolean.getBoolean("aperture.previewIslandMusic") && FabricLoader.getInstance().isDevelopmentEnvironment
 private var since=0L
 private var phase=0
 private var sampled:MediaTrack?=null
 val expanded get()=active && phase>=1
 private var capturedAt=0L
 private val logger=LoggerFactory.getLogger("Aperture/IslandPreview")

 fun track():MediaTrack?=sampled

 fun tick(app:Aperture) {
  if (!active || since!=0L) return
  val mc=Minecraft.getInstance()
  if (mc.level==null || mc.player==null || mc.gui.screen()!=null || mc.gui.overlay()!=null) return
  since=System.nanoTime()
  sampled=MediaTrack("preview:silent-orbits","Silent Orbits","Aperture Demo","Astral Sketches",191000L,38000L,true,cover(),listOf(
   LyricLine(30000L,"Where the still night meets the shore"),
   LyricLine(37000L,"Silver light drifts through the air"),
   LyricLine(49000L,"Every orbit turns toward dawn"),
   LyricLine(58000L,"Far beyond the quiet sky")
  ),since)
  app.functions[DynamicIsland::class.java]?.enable()
 }

 fun capture(mc:Minecraft,target:RenderTarget) {
  if (!active || since==0L || mc.level==null || mc.gui.screen()!=null || mc.gui.overlay()!=null) return
  val now=System.nanoTime()
  if (phase==0 && now-since>3_000_000_000L) {
   phase=1;capturedAt=now
   Screenshot.grab(mc.gameDirectory,"aperture-island-compact.png",target,1) { logger.info("Compact: {}",it.string) }
  } else if (phase==1 && now-capturedAt>2_500_000_000L) {
   phase=2;capturedAt=now
   Screenshot.grab(mc.gameDirectory,"aperture-island-expanded.png",target,1) { logger.info("Expanded: {}",it.string) }
  } else if (phase==2 && now-capturedAt>3_000_000_000L && java.lang.Boolean.getBoolean("aperture.previewIslandExit")) {
   phase=3;mc.stop()
  }
 }

 private fun cover():MediaArtwork {
  val size=128
  val bytes=ByteArray(size*size*4)
  for (y in 0 until size) for (x in 0 until size) {
   val nx=(x-63.5)/64.0;val ny=(y-63.5)/64.0
   val r=sqrt(nx*nx+ny*ny*1.35)
   val ring=exp(-((r-0.48)/0.10).pow(2));val haze=exp(-2.2*(nx*nx+ny*ny))
   val glow=exp(-((r-0.49)/0.24).pow(2))
   val i=(y*size+x)*4
   bytes[i]=(9+55*haze+135*ring).toInt().coerceIn(0,255).toByte()
   bytes[i+1]=(15+23*haze+42*ring).toInt().coerceIn(0,255).toByte()
   bytes[i+2]=(32+78*haze+90*ring+35*glow).toInt().coerceIn(0,255).toByte()
   bytes[i+3]=255.toByte()
  }
  return MediaArtwork("preview:silent-orbits-cover",size,size,bytes)
 }
}
