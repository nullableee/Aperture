package why.nully.cry.client.appkit.activity.media

import net.fabricmc.loader.api.FabricLoader
import java.util.Locale
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

object NowPlaying {
 private data class Current(val source:String,val track:MediaTrack)
 private val current=AtomicReference<Current?>()
 private class Session {
  val backend by lazy {
   val os=System.getProperty("os.name","").lowercase(Locale.ROOT)
   when {
    os.contains("mac") -> MacMedia()
    os.contains("linux") -> LinuxMedia()
    os.contains("windows") -> WindowsMedia()
    else -> null
   }
  }
  var lyricId=""
  var lyricCheckedAt=0L
  var lyrics:List<LyricLine> = emptyList()
  val lyricCache=LocalLyrics.Cache()
 }
 private var session:Session?=null
 private var executor:ScheduledThreadPoolExecutor?=null
 private var generation=0L
 private var queued=0
 private val staleAt=12_000_000_000L

 fun snapshot():MediaTrack? = current.get()?.track?.takeIf { System.nanoTime()-it.observedAt in 0L until staleAt }

 @Synchronized fun start() {
  if (executor!=null) return
  val id=++generation
  val active=Session()
  session=active
  val worker=ScheduledThreadPoolExecutor(1) { command -> Thread(command,"Aperture Now Playing").apply { isDaemon=true } }
  worker.removeOnCancelPolicy=true
  executor=worker
  worker.scheduleWithFixedDelay({ poll(id,active) },0,1200,TimeUnit.MILLISECONDS)
 }

 @Synchronized fun stop() {
  ++generation
  executor?.shutdownNow()
  executor=null
  session=null
  current.set(null)
  queued=0
 }

 @Synchronized fun command(action:MediaAction,positionMs:Long=0,expectedTrackId:String?=null) {
  val worker=executor ?: return
  val active=session ?: return
  val selected=current.get()?.takeIf { System.nanoTime()-it.track.observedAt in 0L until staleAt } ?: return
  if (expectedTrackId!=null && selected.track.id!=expectedTrackId) return
  if (queued>=8 || (action==MediaAction.seek && selected.track.durationMs<=0L)) return
  val safePosition=positionMs.coerceIn(0L,selected.track.durationMs.coerceAtLeast(0L))
  val id=generation
  queued++
  try {
   worker.execute {
    try {
     if (!valid(id) || current.get()?.let { it.source==selected.source && it.track.id==selected.track.id }!=true) return@execute
     if (active.backend?.command(selected.source,selected.track.id,action,safePosition)==true) poll(id,active)
    } catch (_:Exception) {} finally { synchronized(this) { if (id==generation) queued-- } }
   }
  } catch (_:Exception) { queued-- }
 }

 @Synchronized private fun valid(id:Long)=generation==id && executor!=null

 private fun poll(id:Long,active:Session) {
  if (!valid(id)) return
  try {
   val adapter=active.backend ?: return
   val previous=current.get()
   val values=adapter.read()
   val chosen=values.firstOrNull { it.track.playing && it.source==previous?.source } ?:
    values.firstOrNull { it.track.playing } ?: values.firstOrNull { it.source==previous?.source } ?: values.firstOrNull()
   val enriched=chosen?.let { sample ->
    val prior=previous?.track?.takeIf { it.id==sample.track.id && previous.source==sample.source }
    val artwork=prior?.artwork ?: adapter.artwork(sample.source,sample.track.id)
    val now=System.nanoTime()
    if (active.lyricId!=sample.track.id || now-active.lyricCheckedAt>=5_000_000_000L) {
     active.lyricId=sample.track.id;active.lyricCheckedAt=now
     active.lyrics=active.lyricCache.read(FabricLoader.getInstance().configDir.resolve("aperture").resolve("lyrics"),sample.track)
    }
    Current(sample.source,sample.track.copy(artwork=artwork,lyrics=active.lyrics))
   }
   synchronized(this) { if (valid(id)) current.set(enriched) }
  } catch (_:Exception) {
   synchronized(this) {
    if (valid(id) && current.get()?.let { System.nanoTime()-it.track.observedAt>=staleAt }==true) current.set(null)
   }
  }
 }
}
