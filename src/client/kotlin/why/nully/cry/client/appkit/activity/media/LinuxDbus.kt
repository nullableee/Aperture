package why.nully.cry.client.appkit.activity.media

import org.freedesktop.dbus.DBusMatchRule
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.Error
import org.freedesktop.dbus.types.Variant
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@DBusInterfaceName("org.mpris.MediaPlayer2.Player")
interface MprisPlayer:DBusInterface {
 fun Previous()
 fun PlayPause()
 fun Next()
 fun SetPosition(track:DBusPath,position:Long?)
}

internal data class MprisReading(val sample:MediaSample,val artwork:String?,val owner:String="",val path:String="",val canControl:Boolean=true,val canSeek:Boolean=true,val canPrevious:Boolean=true,val canNext:Boolean=true,val canPlay:Boolean=true,val canPause:Boolean=true)

internal object MprisMetadata {
 private val sourcePattern=Regex("[A-Za-z0-9_.-]{1,128}")
 private val objectPattern=Regex("/(?:[A-Za-z0-9_]+(?:/[A-Za-z0-9_]+)*)?")
 fun validSource(source:String)=sourcePattern.matches(source)
 fun validPath(path:String)=objectPattern.matches(path)
 private fun unwrap(value:Any?):Any?=if (value is Variant<*>) value.value else value
 private fun str(value:Any?):String=unwrap(value)?.let { if (it is DBusPath) it.path else it.toString() }.orEmpty()
 private fun clean(value:String)=value.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(256)
 private fun position(value:Any?):Long=(unwrap(value) as? Number)?.toLong()?.div(1000L)?.coerceIn(0L,604_800_000L) ?: 0L
 private fun flag(p:Map<*,*>,name:String)=(unwrap(p[name]) as? Boolean)==true

 fun fromProperties(source:String,owner:String,properties:Map<*,*>,now:Long=System.nanoTime()):MprisReading? {
  if (!validSource(source)) return null
  val raw=unwrap(properties["Metadata"]) as? Map<*,*> ?: return null
  val artists=unwrap(raw["xesam:artist"])
  val artist=when (artists) {
   is Collection<*> -> artists.take(8).joinToString(", ") { str(it) }
   is Array<*> -> artists.take(8).joinToString(", ") { str(it) }
   else -> str(artists)
  }
  val title=str(raw["xesam:title"])
  val album=str(raw["xesam:album"])
  val trackPath=str(raw["mpris:trackid"])
  val state=str(properties["PlaybackStatus"])
  if (title.isBlank() || state !in setOf("Playing","Paused")) return null
  val duration=position(raw["mpris:length"])
  val trackId=LocalLyrics.digest(listOf(trackPath,title,artist,album).joinToString("\u001f"))
  val id=source+":"+trackId
  val art=allowedArtwork(source,str(raw["mpris:artUrl"]))
  val canControl=flag(properties,"CanControl")
  val canSeek=flag(properties,"CanSeek")
  val canPrevious=flag(properties,"CanGoPrevious")
  val canNext=flag(properties,"CanGoNext")
  val canPlay=flag(properties,"CanPlay")
  val canPause=flag(properties,"CanPause")
  val playing=state=="Playing"
  val controls=MediaControls(canControl && canPrevious,canControl && (if (playing) canPause else canPlay),canControl && canNext,
   canControl && canSeek && duration>0L && validPath(trackPath) && trackPath!="/org/mpris/MediaPlayer2/TrackList/NoTrack")
  val track=MediaTrack(id,clean(title),clean(artist),clean(album),duration,
   position(properties["Position"]).coerceAtMost(duration.takeIf { it>0 } ?: Long.MAX_VALUE),playing,observedAt=now,controls=controls)
  return MprisReading(MediaSample(source,track),art,owner,trackPath,canControl,canSeek,canPrevious,canNext,canPlay,canPause)
 }

 fun fromPlayerctl(source:String,fields:List<String>,now:Long=System.nanoTime()):MprisReading? {
  if (!validSource(source) || fields.size!=8 || fields[1].isBlank() || fields[6] !in setOf("Playing","Paused")) return null
  val id=source+":"+LocalLyrics.digest(fields.take(4).joinToString("\u001f"))
  fun ms(value:String)=(value.toDoubleOrNull()?.takeIf(Double::isFinite)?.div(1000.0) ?: 0.0).coerceIn(0.0,604_800_000.0).toLong()
  val duration=ms(fields[4])
  return MprisReading(MediaSample(source,MediaTrack(id,clean(fields[1]),clean(fields[2]),clean(fields[3]),duration,
   ms(fields[5]).coerceAtMost(duration.takeIf { it>0 } ?: Long.MAX_VALUE),fields[6]=="Playing",observedAt=now)),allowedArtwork(source,fields[7]))
 }

 private fun allowedArtwork(source:String,url:String):String? =
  url.takeIf { it.length<=2048 && (MediaImages.artworkUri(it)!=null || MediaImages.browserPath(source,it)!=null) }
}

internal class LinuxMedia:MediaBackend {
 private data class Snapshot(val readings:List<MprisReading>,val direct:Boolean)
 private data class Art(val key:String,val attemptedAt:Long,val image:MediaArtwork?)
 private val direct=LinuxDbus()
 private val fallback=PlayerctlMpris()
 private val latest=AtomicReference(Snapshot(emptyList(),false))
 private val art=AtomicReference<Art?>()

 override fun read():List<MediaSample> {
  val readings=direct.read()
  val snapshot=if (readings!=null) Snapshot(readings,true) else Snapshot(fallback.read(),false)
  latest.set(snapshot)
  return snapshot.readings.map { it.sample }
 }

 override fun command(source:String,id:String,action:MediaAction,positionMs:Long):Boolean {
  val selected=latest.get()
  val reading=selected.readings.firstOrNull { it.sample.source==source && it.sample.track.id==id } ?: return false
  return if (selected.direct) direct.command(reading,action,positionMs) else fallback.command(source,id,action,positionMs)
 }

 override fun artwork(source:String,id:String):MediaArtwork? {
  val url=latest.get().readings.firstOrNull { it.sample.source==source && it.sample.track.id==id }?.artwork ?: return null
  val key=id+":"+url
  val now=System.nanoTime()
  val pending=Art(key,now,null)
  while (true) {
   val prev=art.get()
   if (prev?.key==key && (prev.image!=null || now-prev.attemptedAt<30_000_000_000L)) return prev.image
   if (art.compareAndSet(prev,pending)) break
  }
  val image=(if (url.startsWith("file:")) MediaImages.browserArtwork(source,url) else MediaImages.download(url))?.let {
   MediaImages.decode(LocalLyrics.digest(key),it)
  }
  art.compareAndSet(pending,pending.copy(image=image))
  return image
 }

 override fun close() {
  latest.set(Snapshot(emptyList(),false))
  art.set(null)
  direct.close()
 }
}

internal class LinuxDbus {
 private val closed=AtomicBoolean(false)
 private val dirty=AtomicBoolean(true)
 private val connection=AtomicReference<DBusConnection?>()
 private var daemon:DBus?=null
 private var readings=emptyList<MprisReading>()
 private var observedAt=0L
 private var retryAt=0L
 private var subscribed=false
 private val playerInterface="org.mpris.MediaPlayer2.Player"
 private val playerPath="/org/mpris/MediaPlayer2"
 private val prefix="org.mpris.MediaPlayer2."
 private val waitMs=700L

 private fun address():String? {
  val explicit=System.getenv("DBUS_SESSION_BUS_ADDRESS")?.split(';')?.firstOrNull {
   it.startsWith("unix:path=/") && !it.contains("listen=") && it.length<2048
  }
  if (explicit!=null) return explicit
  val runtime=System.getenv("XDG_RUNTIME_DIR") ?: return null
  val socket=Path.of(runtime).resolve("bus")
  return socket.toString().takeIf { socket.isAbsolute && Files.exists(socket) && !it.any { c -> c==',' || c==';' || c=='%' } }?.let { "unix:path="+it }
 }

 private fun connect():DBusConnection? {
  if (closed.get() || System.nanoTime()-retryAt<0L) return null
  connection.get()?.let { return it }
  val addr=address() ?: return null
  return try {
   val conn=DBusConnectionBuilder.forAddress(addr).withShared(false).transportConfig().withTimeout(1000)
    .withServiceLoaderClassLoader(LinuxDbus::class.java.classLoader).back().build()
   if (closed.get() || !connection.compareAndSet(null,conn)) { conn.close();return null }
   daemon=conn.getRemoteObject("org.freedesktop.DBus","/org/freedesktop/DBus",DBus::class.java,false)
   subscribed=try {
    conn.addSigHandler(DBusMatchRule(Properties.PropertiesChanged::class.java,null,playerPath)) { event:Properties.PropertiesChanged ->
     if (event.interfaceName==playerInterface) dirty.set(true)
    }
    conn.addSigHandler(DBus.NameOwnerChanged::class.java) { event -> if (event.name.startsWith(prefix)) dirty.set(true) }
    true
   } catch (_:Exception) { false }
   dirty.set(true)
   conn
  } catch (_:Exception) { fail();null }
  catch (_:LinkageError) { fail();null }
 }

 private fun fail() {
  retryAt=System.nanoTime()+30_000_000_000L
  daemon=null;readings=emptyList();subscribed=false;dirty.set(true)
  connection.getAndSet(null)?.let { try { it.close() } catch (_:Exception) {} }
 }

 private fun call(conn:DBusConnection,target:DBusInterface,method:String,vararg args:Any):Any? {
  val pending=conn.callMethodAsync(target,method,*args)
  val reply=pending.call.getReply(waitMs) ?: throw java.io.IOException("MPRIS request timed out")
  if (reply is Error) throw reply.exception
  return pending.reply
 }

 fun read(force:Boolean=false):List<MprisReading>? {
  val conn=connect() ?: return null
  val now=System.nanoTime()
  if (!force && !dirty.getAndSet(false) && now-observedAt<(if (subscribed) 4_000_000_000L else 1_000_000_000L)) return readings
  val bus=daemon ?: return null
  return try {
   val names=(call(conn,bus,"ListNames") as? Array<*>)?.filterIsInstance<String>() ?: return null
   val next=ArrayList<MprisReading>()
   for (name in names.filter { it.startsWith(prefix) }.take(12)) {
    val source=name.removePrefix(prefix)
    if (!MprisMetadata.validSource(source)) continue
    try {
     val owner=call(conn,bus,"GetNameOwner",name) as? String ?: continue
     if (!owner.startsWith(":")) continue
     val remote=conn.getRemoteObject(owner,playerPath,Properties::class.java,false)
     val props=call(conn,remote,"GetAll",playerInterface) as? Map<*,*> ?: continue
     val reading=MprisMetadata.fromProperties(source,owner,props) ?: continue
     next+=reading
     if (next.size>=6) break
    } catch (e:java.io.IOException) { throw e }
    catch (_:Exception) {}
   }
   readings=next.toList();observedAt=now
   readings
  } catch (_:Exception) { fail();null }
 }

 fun command(selected:MprisReading,action:MediaAction,positionMs:Long):Boolean {
  val fresh=read(true)?.firstOrNull {
   it.sample.source==selected.sample.source && it.sample.track.id==selected.sample.track.id && it.owner==selected.owner
  } ?: return false
  val track=fresh.sample.track
  if (!fresh.canControl || !when (action) {
    MediaAction.previous -> fresh.canPrevious
    MediaAction.next -> fresh.canNext
    MediaAction.playPause -> if (track.playing) fresh.canPause else fresh.canPlay
    MediaAction.seek -> fresh.canSeek && track.durationMs>0 && MprisMetadata.validPath(fresh.path) && fresh.path!="/org/mpris/MediaPlayer2/TrackList/NoTrack"
   }) return false
  val conn=connection.get() ?: return false
  return try {
   val remote=conn.getRemoteObject(fresh.owner,playerPath,MprisPlayer::class.java,false)
   val pending=when (action) {
    MediaAction.previous -> conn.callMethodAsync(remote,"Previous")
    MediaAction.next -> conn.callMethodAsync(remote,"Next")
    MediaAction.playPause -> conn.callMethodAsync(remote,"PlayPause")
    MediaAction.seek -> conn.callMethodAsync(remote,"SetPosition",DBusPath(fresh.path),positionMs.coerceIn(0L,track.durationMs)*1000L)
   }
   val reply=pending.call.getReply(waitMs) ?: throw java.io.IOException("MPRIS control timed out")
   dirty.set(true)
   reply !is Error
  } catch (e:java.io.IOException) { fail();false }
  catch (_:Exception) { false }
 }

 fun close() {
  closed.set(true);connection.getAndSet(null)?.let { try { it.close() } catch (_:Exception) {} }
 }
}

internal class PlayerctlMpris {
 private val executable=listOf("/usr/bin/playerctl","/usr/local/bin/playerctl").firstOrNull { Files.isExecutable(Path.of(it)) }
 private val separator='\u001f'
 private fun run(vararg args:String)=executable?.let { MediaProcess.run(listOf(it)+args,timeout=800) }

 fun read():List<MprisReading> {
  val names=run("--list-all")?.lineSequence()?.filter(MprisMetadata::validSource)?.take(6)?.toList() ?: return emptyList()
  val template=listOf("{{mpris:trackid}}","{{title}}","{{artist}}","{{album}}","{{mpris:length}}","{{position}}","{{status}}","{{mpris:artUrl}}").joinToString(separator.toString())
  return names.mapNotNull { name ->
   run("--player="+name,"metadata","--format",template)?.split(separator)?.let { MprisMetadata.fromPlayerctl(name,it) }
  }
 }

 fun command(source:String,id:String,action:MediaAction,positionMs:Long):Boolean {
  if (!MprisMetadata.validSource(source) || read().none { it.sample.source==source && it.sample.track.id==id }) return false
  val args=when (action) {
   MediaAction.previous -> listOf("previous")
   MediaAction.playPause -> listOf("play-pause")
   MediaAction.next -> listOf("next")
   MediaAction.seek -> listOf("position",String.format(Locale.ROOT,"%.3f",positionMs/1000.0))
  }
  return run("--player="+source,*args.toTypedArray())!=null
 }
}
