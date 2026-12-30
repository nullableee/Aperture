package why.nully.cry.client.appkit.activity.media

import net.fabricmc.loader.api.FabricLoader
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Future
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

object NowPlaying {
 private data class Current(val source:String,val track:MediaTrack,val revision:Long)
 private val current=AtomicReference<Current?>()
 private val staleAt=12_000_000_000L
 private class Enrichment(name:String) {
  private val worker=ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,ArrayBlockingQueue(1)) { command ->
   Thread(command,name).apply { isDaemon=true }
  }
  private var job:Future<*>?=null
  fun submit(task:()->Unit) {
   cancel()
   job=worker.submit(task)
  }
  fun busy()=job?.isDone==false
  fun cancel() { job?.cancel(true);job=null;worker.queue.clear() }
  fun close() { cancel();worker.shutdownNow() }
 }
 private class Session {
  val worker=ScheduledThreadPoolExecutor(1) { command -> Thread(command,"Aperture Now Playing").apply { isDaemon=true } }.apply {
   removeOnCancelPolicy=true
  }
  val artwork=Enrichment("Aperture Artwork")
  val lyrics=Enrichment("Aperture Lyrics")
  val lyricCache=LocalLyrics.Cache(LrclibLyrics.shared)
  var onlineLyrics=false
  var lyricRevision=0L
  var backend:MediaBackend?=null
  var initialized=false
  var revision=0L
  var artAttemptAt=0L
  var lyricAttemptAt=0L
  var queued=0
 }
 private var session:Session?=null

 fun snapshot():MediaTrack? = current.get()?.track?.takeIf { System.nanoTime()-it.observedAt in 0L until staleAt }

 @Synchronized fun start() {
  if (session!=null) return
  val active=Session()
  session=active
  active.worker.scheduleWithFixedDelay({ poll(active) },0,1200,TimeUnit.MILLISECONDS)
 }

 @Synchronized fun onlineLyrics(enabled:Boolean) {
  val active=session ?: return
  if (active.onlineLyrics==enabled) return
  active.onlineLyrics=enabled;active.lyricRevision++;active.lyrics.cancel();active.lyricAttemptAt=0L
  if (!enabled) current.get()?.let { current.set(it.copy(track=it.track.copy(lyrics=emptyList()))) }
 }

 @Synchronized fun stop() {
  val active=session ?: return
  session=null
  current.set(null)
  active.worker.shutdownNow()
  active.artwork.close()
  active.lyrics.close()
  val adapter=active.backend
  if (adapter!=null) Thread({ try { adapter.close() } catch (_:Exception) {} },"Aperture Media Close").apply { isDaemon=true }.start()
 }

 @Synchronized fun command(action:MediaAction,positionMs:Long=0,expectedTrackId:String?=null) {
  val active=session ?: return
  val selected=current.get()?.takeIf { System.nanoTime()-it.track.observedAt in 0L until staleAt } ?: return
  if (expectedTrackId!=null && selected.track.id!=expectedTrackId) return
  if (!selected.track.controls.allows(action) || active.queued>=8 || (action==MediaAction.seek && selected.track.durationMs<=0L)) return
  val safePosition=positionMs.coerceIn(0L,selected.track.durationMs.coerceAtLeast(0L))
  active.queued++
  try {
   active.worker.execute {
    try {
     if (!valid(active) || current.get()?.let { it.revision==selected.revision && it.track.controls.allows(action) }!=true) return@execute
     if (active.backend?.command(selected.source,selected.track.id,action,safePosition)==true) poll(active)
    } catch (_:Exception) {} finally { synchronized(this) { active.queued-- } }
   }
  } catch (_:Exception) { active.queued-- }
 }

 @Synchronized private fun valid(active:Session)=session===active

 private fun backend(active:Session):MediaBackend? {
  if (active.initialized) return active.backend
  val os=System.getProperty("os.name","").lowercase(Locale.ROOT)
  val adapter=when {
   os.contains("mac") -> MacMedia()
   os.contains("linux") -> LinuxMedia()
   os.contains("windows") -> WindowsMedia()
   else -> null
  }
  synchronized(this) {
   if (valid(active)) { active.initialized=true;active.backend=adapter;return adapter }
  }
  adapter?.close()
  return null
 }

 private fun poll(active:Session) {
  if (!valid(active)) return
  try {
   val adapter=backend(active) ?: return
   val previous=current.get()
   val values=adapter.read()
   val chosen=values.firstOrNull { it.track.playing && it.source==previous?.source } ?:
    values.firstOrNull { it.track.playing } ?: values.firstOrNull { it.source==previous?.source } ?: values.firstOrNull()
   synchronized(this) {
    if (!valid(active)) return
    val prior=current.get()
    if (chosen==null) {
     if (prior!=null) { active.revision++;active.artwork.cancel();active.lyrics.cancel() }
     current.set(null)
     return
    }
    val same=prior?.source==chosen.source && prior.track.id==chosen.track.id
    if (!same) {
     active.revision++
     active.artwork.cancel();active.lyrics.cancel()
     active.artAttemptAt=0L;active.lyricAttemptAt=0L
    }
    val selected=Current(chosen.source,chosen.track.copy(
     artwork=chosen.track.artwork ?: prior?.track?.artwork?.takeIf { same },
     lyrics=if (same) prior.track.lyrics else chosen.track.lyrics),active.revision)
    current.set(selected)
    enrich(active,adapter,selected)
   }
  } catch (_:Exception) {
   synchronized(this) {
    if (valid(active) && current.get()?.let { System.nanoTime()-it.track.observedAt>=staleAt }==true) {
     active.revision++;active.artwork.cancel();active.lyrics.cancel();current.set(null)
    }
   }
  }
 }

 private fun enrich(active:Session,adapter:MediaBackend,selected:Current) {
  val now=System.nanoTime()
  if (selected.track.artwork==null && !active.artwork.busy() && (active.artAttemptAt==0L || now-active.artAttemptAt>=30_000_000_000L)) {
   active.artAttemptAt=now
   active.artwork.submit {
    val result=try { adapter.artwork(selected.source,selected.track.id) } catch (_:Exception) { null }
    if (result!=null) publish(active,selected) { it.copy(artwork=result) }
   }
  }
  if (!active.lyrics.busy() && (active.lyricAttemptAt==0L || now-active.lyricAttemptAt>=5_000_000_000L)) {
   active.lyricAttemptAt=now
   val online=active.onlineLyrics
   val revision=active.lyricRevision
   active.lyrics.submit {
    val result=try { active.lyricCache.read(FabricLoader.getInstance().configDir.resolve("aperture").resolve("lyrics"),selected.track,online) }
     catch (_:Exception) { emptyList() }
    synchronized(this) { if (active.lyricRevision==revision) publish(active,selected) { it.copy(lyrics=result) } }
   }
  }
 }

 @Synchronized private fun publish(active:Session,selected:Current,transform:(MediaTrack)->MediaTrack) {
  val latest=current.get() ?: return
  if (!valid(active) || latest.revision!=selected.revision || latest.source!=selected.source || latest.track.id!=selected.track.id) return
  current.set(latest.copy(track=transform(latest.track)))
 }
}
