package why.nully.cry.client.appkit.activity.media

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.Locale

enum class MediaAction { previous,playPause,next,seek }

data class MediaArtwork(val id:String,val width:Int,val height:Int,val rgba:ByteArray)

data class LyricLine(val atMs:Long,val text:String)

data class MediaTrack(
 val id:String,val title:String,val artist:String,val album:String,val durationMs:Long,val positionMs:Long,
 val playing:Boolean,val artwork:MediaArtwork?=null,val lyrics:List<LyricLine> = emptyList(),
 val observedAt:Long=System.nanoTime()
) {
 fun position(now:Long=System.nanoTime()):Long {
  val upper=durationMs.takeIf { it>0L } ?: Long.MAX_VALUE
  val start=positionMs.coerceIn(0L,upper)
  val elapsed=if (playing) ((now-observedAt).coerceAtLeast(0L)/1_000_000L) else 0L
  return start+elapsed.coerceAtMost(upper-start)
 }
}

internal object LocalLyrics {
 private const val maxBytes=256*1024L
 private val time=Regex("\\[(\\d{1,4}):(\\d{2})(?:[.:](\\d{1,3}))?]")
 private val offset=Regex("(?i)^\\[offset:([+-]?\\d{1,9})]$")
 private val illegal=Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

 fun fileName(artist:String,title:String):String =
  (artist+" - "+title).replace(illegal,"_").trim().take(180).trim('.',' ')+".lrc"

 fun digest(value:String):String=MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8))
  .joinToString("") { "%02x".format(Locale.ROOT,it.toInt() and 255) }

 private data class Stamp(val path:Path,val size:Long,val modified:Long,val key:Any?)
 class Cache {
  private var stamp:Stamp?=null
  private var lines:List<LyricLine> = emptyList()
  fun read(directory:Path,track:MediaTrack):List<LyricLine> {
   try {
    if (Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS)) {
     val names=listOf(fileName(track.artist,track.title),digest(track.id)+".lrc").distinct()
     for (name in names) {
      val path=directory.resolve(name)
      val attrs=try { Files.readAttributes(path,BasicFileAttributes::class.java,LinkOption.NOFOLLOW_LINKS) } catch (_:Exception) { continue }
      if (!attrs.isRegularFile || attrs.size()>maxBytes) continue
      val next=Stamp(path,attrs.size(),attrs.lastModifiedTime().toMillis(),attrs.fileKey())
      if (stamp==next) return lines
      val bytes=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS).use { it.readNBytes(maxBytes.toInt()+1) }
      if (bytes.size>maxBytes) continue
      stamp=next
      lines=parse(bytes.toString(StandardCharsets.UTF_8))
      return lines
     }
    }
   } catch (_:Exception) {}
   stamp=null;lines=emptyList()
   return lines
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
