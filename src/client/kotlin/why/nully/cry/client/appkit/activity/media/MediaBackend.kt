package why.nully.cry.client.appkit.activity.media

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.HttpURLConnection
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageInputStream
import kotlin.math.roundToInt

internal data class MediaSample(val source:String,val track:MediaTrack)
internal interface MediaBackend {
 fun read():List<MediaSample>
 fun command(source:String,id:String,action:MediaAction,positionMs:Long):Boolean
 fun artwork(source:String,id:String):MediaArtwork?=null
}

internal object MediaProcess {
 fun run(args:List<String>,limit:Int=32768,timeout:Long=2200):String? {
  val p=try { ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.DISCARD).start() } catch (_:Exception) { return null }
  val output=ByteArrayOutputStream()
  val end=System.nanoTime()+timeout*1_000_000L
  return try {
   p.outputStream.close()
   p.inputStream.use { input ->
    val buf=ByteArray(8192)
    while (true) {
     if (Thread.currentThread().isInterrupted || System.nanoTime()-end>=0L) return null
     val available=input.available()
     if (available==0) {
      if (!p.isAlive) break
      p.waitFor(15,TimeUnit.MILLISECONDS)
      continue
     }
     val n=input.read(buf,0,minOf(available,buf.size))
     if (n<0) break
     if (output.size()+n>limit) return null
     output.write(buf,0,n)
    }
   }
   if (p.waitFor(50,TimeUnit.MILLISECONDS) && p.exitValue()==0) output.toString(Charsets.UTF_8).trimEnd('\r','\n') else null
  } catch (_:Exception) { null } finally { if (p.isAlive) p.destroyForcibly() }
 }
}

internal object MediaImages {
 const val limit=2*1024*1024
 fun artworkUri(value:String):URI? {
  return try {
   val uri=URI(value)
   if (uri.scheme!="https" || uri.port!=-1 || uri.userInfo!=null || uri.fragment!=null || uri.query!=null) return null
   val allowed=when (uri.host) {
    "i.scdn.co" -> uri.rawPath.matches(Regex("/image/[a-fA-F0-9]{20,128}"))
    "i1.sndcdn.com" -> uri.rawPath.matches(Regex("/[A-Za-z0-9._-]{1,240}\\.(?:jpg|jpeg|png)",RegexOption.IGNORE_CASE))
    else -> false
   }
   uri.takeIf { allowed }
  } catch (_:Exception) { null }
 }

 fun browserPath(source:String,value:String,home:Path=Path.of(System.getProperty("user.home",""))):Path? {
  return try {
   val uri=URI(value)
   if (uri.scheme!="file" || uri.rawAuthority!=null || uri.query!=null || uri.fragment!=null) return null
   val file=Path.of(uri)
   if (!file.isAbsolute || file.normalize()!=file) return null
   val player=source.lowercase(Locale.ROOT)
   val name=file.fileName.toString()
   val firefox=player.startsWith("firefox") || player.startsWith("zen")
   if (firefox) {
    val allowed=listOf(".mozilla/firefox/firefox-mpris",".config/mozilla/firefox/firefox-mpris",
     ".var/app/org.mozilla.firefox/.mozilla/firefox/firefox-mpris",".zen/firefox-mpris")
    if (!name.matches(Regex("[0-9]{1,24}_[0-9]{1,24}\\.png")) || allowed.none { file.parent==home.resolve(it) }) return null
   } else if (player.startsWith("chromium") || player.startsWith("chrome") || player.startsWith("google-chrome")) {
    if (file.parent!=Path.of("/tmp") || !name.matches(Regex("\\.org\\.chromium\\.Chromium\\.[a-zA-Z0-9]{4,24}"))) return null
   } else return null
   file
  } catch (_:Exception) { null }
 }

 fun browserArtwork(source:String,value:String,home:Path=Path.of(System.getProperty("user.home",""))):ByteArray? {
  val file=browserPath(source,value,home) ?: return null
  return try {
   var prefix=file.root
   for (part in file) {
    prefix=prefix.resolve(part)
    if (Files.isSymbolicLink(prefix)) return null
   }
   if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || file.toRealPath()!=file ||
    Files.getOwner(file,LinkOption.NOFOLLOW_LINKS).name!=System.getProperty("user.name") || Files.size(file)>limit) return null
   val bytes=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS).use { it.readNBytes(limit+1) }
   if (bytes.size>limit) return null
   val png=byteArrayOf(-119,80,78,71,13,10,26,10)
   val valid=bytes.size>=8 && bytes.copyOfRange(0,8).contentEquals(png) ||
    bytes.size>=3 && bytes[0]==(-1).toByte() && bytes[1]==(-40).toByte() && bytes[2]==(-1).toByte()
   bytes.takeIf { valid }
  } catch (_:Exception) { null }
 }

 fun download(value:String):ByteArray? {
  val uri=artworkUri(value) ?: return null
  val connection=try { uri.toURL().openConnection() as HttpURLConnection } catch (_:Exception) { return null }
  return try {
   connection.instanceFollowRedirects=false
   connection.connectTimeout=1800;connection.readTimeout=1600
   connection.setRequestProperty("Accept","image/jpeg,image/png")
   if (connection.responseCode!=200 || connection.contentLengthLong>limit ||
    connection.contentType?.substringBefore(';') !in setOf("image/jpeg","image/png")) return null
   val start=System.nanoTime()
   connection.inputStream.use { input ->
    val buf=ByteArray(8192);val out=ByteArrayOutputStream()
    while (true) {
     if (Thread.currentThread().isInterrupted || System.nanoTime()-start>3_000_000_000L) return null
     val count=input.read(buf)
     if (count<0) break
     if (out.size()+count>limit) return null
     out.write(buf,0,count)
    }
    out.toByteArray()
   }
  } catch (_:Exception) { null } finally { connection.disconnect() }
 }

 fun decode(id:String,bytes:ByteArray):MediaArtwork? {
  if (bytes.isEmpty() || bytes.size>limit) return null
  return try {
   MemoryCacheImageInputStream(ByteArrayInputStream(bytes)).use { input ->
    val readers=ImageIO.getImageReaders(input)
    if (!readers.hasNext()) return null
    val reader=readers.next()
    try {
     reader.input=input
     if (reader.formatName.lowercase(Locale.ROOT) !in setOf("jpeg","jpg","png")) return null
     val w=reader.getWidth(0);val h=reader.getHeight(0)
     if (w !in 1..4096 || h !in 1..4096 || w.toLong()*h>8_388_608L) return null
     val params=reader.defaultReadParam
     val sample=maxOf(w,h)/256
     if (sample>1) params.setSourceSubsampling(sample,sample,0,0)
     val src=reader.read(0,params)
     val scale=minOf(128.0/w,128.0/h,1.0)
     val width=(w*scale).roundToInt().coerceAtLeast(1);val height=(h*scale).roundToInt().coerceAtLeast(1)
     val image=BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB)
     val g=image.createGraphics()
     try {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR)
      g.drawImage(src,0,0,width,height,null)
     } finally { g.dispose() }
     val out=ByteArray(width*height*4)
     var i=0
     for (y in 0 until height) for (x in 0 until width) {
      val argb=image.getRGB(x,y)
      out[i++]=(argb ushr 16).toByte();out[i++]=(argb ushr 8).toByte()
      out[i++]=argb.toByte();out[i++]=(argb ushr 24).toByte()
     }
     MediaArtwork(id,width,height,out)
    } finally { reader.dispose() }
   }
  } catch (_:Exception) { null }
 }
}

internal class MacMedia:MediaBackend {
 private data class App(val source:String,val name:String,val bundle:String,val millis:Boolean)
 private val apps=listOf(App("music","Music","com.apple.Music",false),App("spotify","Spotify","com.spotify.client",true))
 private val deniedUntil=HashMap<String,Long>()
 private var artKey=""
 private var artAttemptAt=0L
 private var cachedArt:MediaArtwork?=null
 private val sep='\u001f'

 private fun running(app:App):Boolean =
  MediaProcess.run(listOf("/usr/bin/pgrep","-x",app.name),limit=4096,timeout=500)?.isNotBlank()==true

 private fun script(text:String,vararg arguments:String,limit:Int=32768)=
  MediaProcess.run(listOf("/usr/bin/osascript","-e",text,"--")+arguments,limit=limit)

 private fun observe(app:App):MediaSample? {
  if (!running(app) || (deniedUntil[app.source]?.let { System.nanoTime()-it<0L }==true)) return null
  val id=if (app.millis) "id of t" else "persistent ID of t"
  val raw=script("""
   if application id "${app.bundle}" is not running then return ""
   tell application id "${app.bundle}"
    with timeout of 2 seconds
     set s to player state as text
     if s is "stopped" then return ""
     set t to current track
     set ident to $id as text
     set n to name of t as text
     set a to artist of t as text
     set b to album of t as text
     set d to duration of t as text
     set p to player position as text
     return ident & (ASCII character 31) & n & (ASCII character 31) & a & (ASCII character 31) & b & (ASCII character 31) & d & (ASCII character 31) & p & (ASCII character 31) & s
    end timeout
   end tell
  """.trimIndent()) ?: run { deniedUntil[app.source]=System.nanoTime()+15_000_000_000L;return null }
  val f=raw.split(sep)
  if (f.size!=7 || f[0].isBlank() || f[1].isBlank()) return null
  val playing=f[6].equals("playing",true)
  if (!playing && !f[6].equals("paused",true)) return null
  val duration=milliseconds(f[4],if (app.millis) 1.0 else 1000.0)
  val position=milliseconds(f[5],1000.0)
  val key=app.source+":"+f[0].take(256)
  return MediaSample(app.source,MediaTrack(key,clean(f[1]),clean(f[2]),clean(f[3]),duration,position.coerceAtMost(duration.takeIf { it>0 } ?: Long.MAX_VALUE),playing))
 }

 override fun read():List<MediaSample> = apps.mapNotNull(::observe)

 override fun command(source:String,id:String,action:MediaAction,positionMs:Long):Boolean {
  val app=apps.firstOrNull { it.source==source } ?: return false
  if (!running(app)) return false
  val trackId=if (app.millis) "id of current track" else "persistent ID of current track"
  val operation=when (action) {
   MediaAction.previous -> "previous track"
   MediaAction.playPause -> "playpause"
   MediaAction.next -> "next track"
   MediaAction.seek -> "set player position to ((item 2 of argv) as real) / 1000"
  }
  return script("""
   on run argv
    if application id "${app.bundle}" is not running then return "skip"
    tell application id "${app.bundle}"
     with timeout of 2 seconds
      if ($trackId as text) is not item 1 of argv then return "skip"
      $operation
      return "ok"
     end timeout
    end tell
   end run
  """.trimIndent(),id.removePrefix(source+":"),positionMs.toString())=="ok"
 }

 override fun artwork(source:String,id:String):MediaArtwork? {
  val now=System.nanoTime()
  if (id==artKey && (cachedArt!=null || now-artAttemptAt<30_000_000_000L)) return cachedArt
  artKey=id;artAttemptAt=now;cachedArt=null
  val app=apps.firstOrNull { it.source==source } ?: return null
  if (!running(app)) return null
  val trackId=if (app.millis) "id of current track" else "persistent ID of current track"
  val operation=if (app.millis) "return artwork url of current track" else "return raw data of artwork 1 of current track"
  val raw=script("""
   on run argv
    if application id "${app.bundle}" is not running then return ""
    tell application id "${app.bundle}"
     with timeout of 2 seconds
      if ($trackId as text) is not item 1 of argv then return ""
      $operation
     end timeout
    end tell
   end run
  """.trimIndent(),id.removePrefix(source+":"),limit=MediaImages.limit*2+128) ?: return null
  val bytes=if (app.millis) MediaImages.download(raw) else decodeAppleData(raw)
  cachedArt=bytes?.let { MediaImages.decode(LocalLyrics.digest(id),it) }
  return cachedArt
 }

 internal fun decodeAppleData(raw:String):ByteArray? {
  val hex=Regex("^«data [A-Za-z0-9]{4}([A-Fa-f0-9]+)»$").matchEntire(raw)?.groupValues?.get(1) ?: return null
  if (hex.length%2!=0 || hex.length>MediaImages.limit*2) return null
  return ByteArray(hex.length/2) { i -> hex.substring(i*2,i*2+2).toInt(16).toByte() }
 }
}

internal class LinuxMedia:MediaBackend {
 private val executable=listOf("/usr/bin/playerctl","/usr/local/bin/playerctl").firstOrNull { Files.isExecutable(Path.of(it)) }
 private val separator='\u001f'
 private val playerName=Regex("[A-Za-z0-9_.-]{1,128}")
 private val artUrls=HashMap<String,String>()
 private var artKey=""
 private var artAttemptAt=0L
 private var cachedArt:MediaArtwork?=null
 private fun run(vararg args:String)=executable?.let { MediaProcess.run(listOf(it)+args,timeout=800) }

 override fun read():List<MediaSample> {
  artUrls.clear()
  val players=run("--list-all")?.lineSequence()?.filter { playerName.matches(it) }?.take(6)?.toList() ?: return emptyList()
  val template=listOf("{{mpris:trackid}}","{{title}}","{{artist}}","{{album}}","{{mpris:length}}","{{position}}","{{status}}","{{mpris:artUrl}}").joinToString(separator.toString())
  return players.mapNotNull { name ->
   val f=run("--player="+name,"metadata","--format",template)?.split(separator) ?: return@mapNotNull null
   if (f.size!=8 || f[1].isBlank() || f[6] !in setOf("Playing","Paused")) return@mapNotNull null
   val trackId=LocalLyrics.digest(f.take(4).joinToString(separator.toString()))
   val duration=milliseconds(f[4],0.001)
   val id=name+":"+trackId.take(256)
   if (MediaImages.artworkUri(f[7])!=null || MediaImages.browserPath(name,f[7])!=null) artUrls[id]=f[7]
   MediaSample(name,MediaTrack(id,clean(f[1]),clean(f[2]),clean(f[3]),duration,
    milliseconds(f[5],0.001).coerceAtMost(duration.takeIf { it>0 } ?: Long.MAX_VALUE),f[6]=="Playing"))
  }
 }

 override fun artwork(source:String,id:String):MediaArtwork? {
  val url=artUrls[id] ?: return null
  val key=id+":"+url
  val now=System.nanoTime()
  if (key==artKey && (cachedArt!=null || now-artAttemptAt<30_000_000_000L)) return cachedArt
  artKey=key;artAttemptAt=now;cachedArt=null
  cachedArt=(if (url.startsWith("file:")) MediaImages.browserArtwork(source,url) else MediaImages.download(url))?.let { MediaImages.decode(LocalLyrics.digest(key),it) }
  return cachedArt
 }

 override fun command(source:String,id:String,action:MediaAction,positionMs:Long):Boolean {
  if (!playerName.matches(source) || read().none { it.source==source && it.track.id==id }) return false
  val args=when (action) {
   MediaAction.previous -> listOf("previous")
   MediaAction.playPause -> listOf("play-pause")
   MediaAction.next -> listOf("next")
   MediaAction.seek -> listOf("position",String.format(Locale.ROOT,"%.3f",positionMs/1000.0))
  }
  return run("--player="+source,*args.toTypedArray())!=null
 }
}

private fun clean(text:String)=text.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(256)

private fun milliseconds(value:String,scale:Double):Long =
 (value.trim().replace(',','.').toDoubleOrNull()?.takeIf(Double::isFinite)?.times(scale) ?: 0.0)
 .coerceIn(0.0,7*24*60*60*1000.0).toLong()
