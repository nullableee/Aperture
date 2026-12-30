package why.nully.cry.client.appkit.activity.media

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.security.MessageDigest
import java.util.Locale

enum class MediaAction { previous,playPause,next,seek }

data class MediaControls(val previous:Boolean=true,val playPause:Boolean=true,val next:Boolean=true,val seek:Boolean=true) {
 fun allows(action:MediaAction)=when (action) {
  MediaAction.previous -> previous
  MediaAction.playPause -> playPause
  MediaAction.next -> next
  MediaAction.seek -> seek
 }
 companion object { val readOnly=MediaControls(false,false,false,false) }
}

data class MediaArtwork(val id:String,val width:Int,val height:Int,val rgba:ByteArray)

data class LyricLine(val atMs:Long,val text:String)

data class MediaTrack(
 val id:String,val title:String,val artist:String,val album:String,val durationMs:Long,val positionMs:Long,
 val playing:Boolean,val artwork:MediaArtwork?=null,val lyrics:List<LyricLine> = emptyList(),
 val observedAt:Long=System.nanoTime(),val controls:MediaControls=MediaControls()
) {
 fun position(now:Long=System.nanoTime()):Long {
  val upper=durationMs.takeIf { it>0L } ?: Long.MAX_VALUE
  val start=positionMs.coerceIn(0L,upper)
  val elapsed=if (playing) ((now-observedAt).coerceAtLeast(0L)/1_000_000L) else 0L
  return start+elapsed.coerceAtMost(upper-start)
 }
}

internal data class LyricsQuery(val artist:String,val title:String,val durationMs:Long,val album:String="")

internal fun interface LyricsProvider {
 fun read(query:LyricsQuery):List<LyricLine>?
}

internal object LocalLyrics {
 private const val maxBytes=256*1024L
 private const val maxLibraryConfigBytes=4096L
 private val time=Regex("\\[(\\d{1,4}):(\\d{2})(?:[.:](\\d{1,3}))?]")
 private val offset=Regex("(?i)^\\[offset:([+-]?\\d{1,9})]$")
 private val illegal=Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

 fun fileName(artist:String,title:String):String =
  (artist+" - "+title).replace(illegal,"_").trim().take(180).trim('.',' ')+".lrc"

 fun digest(value:String):String=MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8))
  .joinToString("") { "%02x".format(Locale.ROOT,it.toInt() and 255) }

 private data class Stamp(val path:Path,val size:Long,val modified:FileTime,val key:Any?)
 private fun localLibrary(directory:Path):Path? {
  val config=directory.resolveSibling("lyrics-library.txt")
  return try {
   val attrs=Files.readAttributes(config,BasicFileAttributes::class.java,LinkOption.NOFOLLOW_LINKS)
   if (!attrs.isRegularFile || attrs.size()>maxLibraryConfigBytes) return null
   val bytes=Files.newInputStream(config,LinkOption.NOFOLLOW_LINKS).use { it.readNBytes(maxLibraryConfigBytes.toInt()+1) }
   if (bytes.size>maxLibraryConfigBytes) return null
   val value=bytes.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trim()
   if (value.isEmpty() || value.any { it.isISOControl() } || value.startsWith("\\\\") || value.startsWith("//")) return null
   Path.of(value).takeIf { it.isAbsolute }?.normalize()
  } catch (_:Exception) { null }
 }

 class Cache(private val provider:LyricsProvider?=null) {
  private var stamp:Stamp?=null
  private var lines:List<LyricLine> = emptyList()

  fun read(directory:Path,track:MediaTrack,useProvider:Boolean=true):List<LyricLine> {
   val names=listOf(fileName(track.artist,track.title),digest(track.id)+".lrc").distinct()
   readAt(directory,names)?.let { return it }
   localLibrary(directory)?.let { library ->
    readAt(library,names)?.let { return it }
   }
   stamp=null;lines=emptyList()
   if (!useProvider) return emptyList()
   return try {
    provider?.read(LyricsQuery(track.artist,track.title,track.durationMs.coerceAtLeast(0L),track.album))?.asSequence()?.take(2048)
     ?.filter { it.atMs>=0 }
     ?.map { LyricLine(it.atMs,it.text.trim().take(512)) }
     ?.filter { it.text.isNotBlank() }
     ?.distinct()?.sortedBy { it.atMs }?.toList() ?: emptyList()
   } catch (_:Exception) { emptyList() }
  }

  private fun readAt(directory:Path,names:List<String>):List<LyricLine>? {
   if (!(try { Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS) } catch (_:Exception) { false })) return null
   for (name in names) {
    try {
     val path=directory.resolve(name)
     val attrs=Files.readAttributes(path,BasicFileAttributes::class.java,LinkOption.NOFOLLOW_LINKS)
     if (!attrs.isRegularFile || attrs.size()>maxBytes) continue
     val next=Stamp(path,attrs.size(),attrs.lastModifiedTime(),attrs.fileKey())
     if (stamp==next) return lines
     val bytes=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS).use { it.readNBytes(maxBytes.toInt()+1) }
     if (bytes.size>maxBytes) continue
     lines=parse(bytes.toString(StandardCharsets.UTF_8))
     stamp=next
     return lines
    } catch (_:Exception) {}
   }
   return null
  }
 }

 fun read(directory:Path,track:MediaTrack)=Cache().read(directory,track)

 fun parse(value:String):List<LyricLine> {
  if (value.length>maxBytes) return emptyList()
  val lines=value.removePrefix("\uFEFF").lineSequence().take(4096).toList()
  val shift=lines.firstNotNullOfOrNull { offset.matchEntire(it.trim())?.groupValues?.get(1)?.toLongOrNull() }?.coerceIn(-3_600_000L,3_600_000L) ?: 0L
  val result=ArrayList<LyricLine>()
  for (line in lines) {
   val tags=time.findAll(line).take(16).toList()
   if (tags.isEmpty() || tags.first().range.first!=0) continue
   val lyric=line.substring(tags.last().range.last+1).trim().take(512)
   if (lyric.isBlank()) continue
   for (t in tags) {
    val m=t.groupValues[1].toLongOrNull() ?: continue
    val s=t.groupValues[2].toIntOrNull()?.takeIf { it<60 } ?: continue
    val fraction=t.groupValues[3].padEnd(3,'0').take(3).toIntOrNull() ?: 0
    val timestamp=(m*60_000L+s*1_000L+fraction+shift).coerceAtLeast(0L)
    result+=LyricLine(timestamp,lyric)
    if (result.size>=2048) return result.distinct().sortedBy { it.atMs }
   }
  }
  return result.distinct().sortedBy { it.atMs }
 }
}
