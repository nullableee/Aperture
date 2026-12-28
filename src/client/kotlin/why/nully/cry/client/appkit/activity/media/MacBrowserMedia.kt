package why.nully.cry.client.appkit.activity.media

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions

internal object MacBrowserMedia {
 private val directoryMode=PosixFilePermissions.fromString("rwx------")
 private val fileMode=PosixFilePermissions.fromString("rw-------")
 private val sessionPattern=Regex("[0-9a-f]{32}")
 private const val limit=8192
 private fun trusted(path:Path,mode:Set<PosixFilePermission>):Boolean {
  return !Files.isSymbolicLink(path) &&
   Files.getOwner(path,LinkOption.NOFOLLOW_LINKS).name==System.getProperty("user.name") &&
   Files.getPosixFilePermissions(path,LinkOption.NOFOLLOW_LINKS)==mode
 }

 private data class Snapshot(val sample:MediaSample,val art:String?)

 fun read(home:Path=Path.of(System.getProperty("user.home",""))):MediaSample? = snapshot(home)?.sample

 fun artwork(id:String):MediaArtwork? {
  val entry=snapshot(Path.of(System.getProperty("user.home","")))?.takeIf { it.sample.track.id==id } ?: return null
  val url=entry.art ?: return null
  val bytes=MediaImages.download(url) ?: return null
  return MediaImages.decode(LocalLyrics.digest(id+":"+url),bytes)
 }

 private fun snapshot(home:Path):Snapshot? {
  val directory=home.resolve("Library/Caches/ApertureBrowserMedia")
  val file=directory.resolve("state.json")
  return try {
   if (!Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS) || !trusted(directory,directoryMode) ||
    directory.toRealPath()!=directory || !Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) ||
    !trusted(file,fileMode) || Files.size(file)>limit) return null
   val bytes=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS).use { it.readNBytes(limit+1) }
   if (bytes.size>limit) return null
   parseSnapshot(bytes.toString(Charsets.UTF_8),System.currentTimeMillis())
  } catch (_:Exception) { null }
 }

 internal fun parse(raw:String,now:Long=System.currentTimeMillis()):MediaSample? = parseSnapshot(raw,now)?.sample

 private fun parseSnapshot(raw:String,now:Long):Snapshot? {
  if (raw.length>limit) return null
  return try {
   val value=JsonParser.parseString(raw) as? JsonObject ?: return null
   fun str(key:String,max:Int):String? {
    val part=value.getAsJsonPrimitive(key) ?: return null
    if (!part.isString) return null
    val text=part.asString
    return text.takeIf { it.length<=max }?.map { if (it.isISOControl()) ' ' else it }?.joinToString("")?.trim()
   }
   fun time(key:String):Long? {
    val part=value.getAsJsonPrimitive(key) ?: return null
    if (!part.isNumber) return null
    return part.asDouble.takeIf { it.isFinite()&&it in 0.0..604800.0 }?.times(1000)?.toLong()
   }
   val session=str("session",32)?.takeIf(sessionPattern::matches) ?: return null
   val stamp=value.getAsJsonPrimitive("time")?.takeIf { it.isNumber }?.asLong ?: return null
   if (stamp !in (now-5_000L)..now) return null
   val playing=value.getAsJsonPrimitive("playing")?.takeIf { it.isBoolean }?.asBoolean ?: return null
   val title=str("title",256)?.takeIf(String::isNotBlank) ?: return null
   val artist=str("artist",256) ?: return null
   val album=str("album",256) ?: return null
   val duration=time("duration") ?: return null
   val elapsed=if (playing) now-stamp else 0
   val position=((time("position") ?: return null)+elapsed).coerceAtMost(duration.takeIf { it>0 } ?: Long.MAX_VALUE)
   val id="browser:"+LocalLyrics.digest(listOf(session,title,artist,album).joinToString("\u001f"))
   val art=str("art",512)?.takeIf { MediaImages.artworkUri(it)!=null }
   Snapshot(MediaSample("browser",MediaTrack(id,title,artist,album,duration,position,playing,controls=MediaControls.readOnly)),art)
  } catch (_:Exception) { null }
 }
}
