package why.nully.cry.client.appkit.activity.media

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Callable
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock

internal class WindowsMedia:MediaBackend {
 private data class Identity(val source:String,val title:String,val artist:String,val album:String)
 private val executable=System.getenv("SystemRoot")?.let { Path.of(it,"System32","WindowsPowerShell","v1.0","powershell.exe") }
  ?.takeIf(Files::isExecutable)?.toString()
 private val commandLine=executable?.let {
  val encoded=Base64.getEncoder().encodeToString(script.replace('§','$').toByteArray(Charsets.UTF_16LE))
  listOf(it,"-NoLogo","-NoProfile","-NonInteractive","-EncodedCommand",encoded)
 }
 private val sessions=WindowsMediaWorker("sessions",commandLine)
 private val images=WindowsMediaWorker("artwork",commandLine)
 @Volatile private var identities:Map<String,Identity> = emptyMap()

 override fun read():List<MediaSample> {
  val raw=sessions.request(JsonObject().apply { addProperty("op","read") },65536,5200)
  val rows=parse(raw)
  identities=rows.associate { it.first.track.id to it.second }
  return rows.map { it.first }
 }

 private fun parse(raw:JsonElement?):List<Pair<MediaSample,Identity>> {
  val array=raw?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
  return try {
   array.take(6).mapNotNull { item ->
    val obj=item.asJsonObject
    fun field(name:String)=obj.get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
    val identity=Identity(field("source").take(512),field("title").take(512),field("artist").take(512),field("album").take(512))
    if (identity.source.isBlank() || identity.title.isBlank()) return@mapNotNull null
    val key="windows:"+LocalLyrics.digest(listOf(identity.source,identity.title,identity.artist,identity.album).joinToString("\u001f"))
    val duration=field("duration").toDoubleOrNull()?.takeIf(Double::isFinite)?.coerceIn(0.0,604_800_000.0)?.toLong() ?: 0L
    val position=field("position").toDoubleOrNull()?.takeIf(Double::isFinite)?.coerceIn(0.0,duration.takeIf { it>0 }?.toDouble() ?: 604_800_000.0)?.toLong() ?: 0L
    val controls=MediaControls(field("previous")=="true",field("playPause")=="true",field("next")=="true",field("seek")=="true" && duration>0L)
    MediaSample(identity.source,MediaTrack(key,identity.title,identity.artist,identity.album,duration,position,field("playing")=="true",controls=controls)) to identity
   }
  } catch (_:Exception) { emptyList() }
 }

 private fun request(operation:String,identity:Identity)=JsonObject().apply {
  addProperty("op",operation);addProperty("source",identity.source);addProperty("title",identity.title)
  addProperty("artist",identity.artist);addProperty("album",identity.album)
 }

 override fun command(source:String,id:String,action:MediaAction,positionMs:Long):Boolean {
  val identity=identities[id]?.takeIf { it.source==source } ?: return false
  val raw=sessions.request(request("command",identity).apply {
   addProperty("action",action.name);addProperty("position",positionMs.coerceIn(0L,604_800_000L))
  },1024,3300)
  return raw?.isJsonPrimitive==true && raw.asJsonPrimitive.isBoolean && raw.asBoolean
 }

 override fun artwork(source:String,id:String):MediaArtwork? {
  val identity=identities[id]?.takeIf { it.source==source } ?: return null
  val result=images.request(request("artwork",identity),MediaImages.limit*2,5200)
  val encoded=result?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString ?: return null
  return try { MediaImages.decode(LocalLyrics.digest(id),Base64.getDecoder().decode(encoded)) } catch (_:Exception) { null }
 }

 override fun close() {
  sessions.close();images.close();identities=emptyMap()
 }

 companion object {
  private val script="""
   §ErrorActionPreference='Stop'
   §ProgressPreference='SilentlyContinue'
   [Console]::InputEncoding=[Text.UTF8Encoding]::new(§false)
   [Console]::OutputEncoding=[Text.UTF8Encoding]::new(§false)
   Add-Type -AssemblyName System.Runtime.WindowsRuntime
   §managerType=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]
   §mediaType=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties,Windows.Media.Control,ContentType=WindowsRuntime]
   §streamType=[Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime]
   §readerType=[Windows.Storage.Streams.DataReader,Windows.Storage.Streams,ContentType=WindowsRuntime]
   §asTask=[System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { §_.Name -eq 'AsTask' -and §_.IsGenericMethod -and §_.GetParameters().Length -eq 1 -and §_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
   function Await(§operation,§type,§timeout=1000) {
    §task=§asTask.MakeGenericMethod(§type).Invoke(§null,@(§operation))
    if (-not §task.Wait(§timeout)) { throw 'Timeout' }
    return §task.Result
   }
   function Field(§value) {
    §s=[string]§value
    if (§s.Length -gt 512) { throw 'Metadata too large' }
    return §s
   }
   §manager=Await (§managerType::RequestAsync()) §managerType 2400
   function ReadSessions {
    foreach (§session in §manager.GetSessions() | Select-Object -First 6) {
     try {
      §playback=§session.GetPlaybackInfo()
      §state=§playback.PlaybackStatus.ToString()
      §controls=§playback.Controls
      if (§state -ne 'Playing' -and §state -ne 'Paused') { continue }
      §info=Await (§session.TryGetMediaPropertiesAsync()) §mediaType 500
      §timeline=§session.GetTimelineProperties()
      §duration=[math]::Max(0,(§timeline.EndTime-§timeline.StartTime).TotalMilliseconds)
      §position=[math]::Max(0,(§timeline.Position-§timeline.StartTime).TotalMilliseconds)
      if (§state -eq 'Playing') {
       §position+=[math]::Max(0,([DateTimeOffset]::UtcNow-§timeline.LastUpdatedTime).TotalMilliseconds)
      }
      @{source=(Field §session.SourceAppUserModelId);title=(Field §info.Title);artist=(Field §info.Artist);album=(Field §info.AlbumTitle);duration=§duration;position=§position;playing=(§state -eq 'Playing');
       previous=[bool]§controls.IsPreviousEnabled;next=[bool]§controls.IsNextEnabled;
       playPause=([bool]§controls.IsPlayPauseToggleEnabled -or (§state -eq 'Playing' -and §controls.IsPauseEnabled) -or (§state -ne 'Playing' -and §controls.IsPlayEnabled));
       seek=[bool]§controls.IsPlaybackPositionEnabled}
     } catch {}
    }
   }
   function FindSession(§request) {
    §target=§null
    foreach (§session in §manager.GetSessions() | Select-Object -First 6) {
     try {
      if ((Field §session.SourceAppUserModelId) -cne §request.source) { continue }
      §info=Await (§session.TryGetMediaPropertiesAsync()) §mediaType 700
      if ((Field §info.Title) -ceq §request.title -and (Field §info.Artist) -ceq §request.artist -and (Field §info.AlbumTitle) -ceq §request.album) {
       if (§null -ne §target) { return §null }
       §target=@{session=§session;info=§info}
      }
     } catch {}
    }
    return §target
   }
   function Transport(§request) {
    §target=FindSession §request
    if (§null -eq §target) { return §false }
    §session=§target.session
    §playback=§session.GetPlaybackInfo()
    §controls=§playback.Controls
    switch (§request.action) {
     'previous' {
      if (-not §controls.IsPreviousEnabled) { return §false }
      return (Await (§session.TrySkipPreviousAsync()) ([bool]))
     }
     'playPause' {
      if (§controls.IsPlayPauseToggleEnabled) { return (Await (§session.TryTogglePlayPauseAsync()) ([bool])) }
      if (§playback.PlaybackStatus.ToString() -eq 'Playing') {
       if (§controls.IsPauseEnabled) { return (Await (§session.TryPauseAsync()) ([bool])) }
      } elseif (§controls.IsPlayEnabled) { return (Await (§session.TryPlayAsync()) ([bool])) }
      return §false
     }
     'next' {
      if (-not §controls.IsNextEnabled) { return §false }
      return (Await (§session.TrySkipNextAsync()) ([bool]))
     }
     'seek' {
      if (-not §controls.IsPlaybackPositionEnabled) { return §false }
      §timeline=§session.GetTimelineProperties()
      §duration=[math]::Max(0,(§timeline.EndTime-§timeline.StartTime).TotalMilliseconds)
      if (§duration -le 0) { return §false }
      §position=[math]::Min(§duration,[math]::Max(0,[double]§request.position))
      return (Await (§session.TryChangePlaybackPositionAsync([long](§timeline.StartTime.Ticks+§position*10000))) ([bool]))
     }
     default { return §false }
    }
   }
   function Picture(§request) {
    §target=FindSession §request
    if (§null -eq §target -or §null -eq §target.info.Thumbnail) { return §null }
    §stream=Await (§target.info.Thumbnail.OpenReadAsync()) §streamType 1400
    try {
     if (§stream.Size -lt 1 -or §stream.Size -gt ${MediaImages.limit}) { return §null }
     §reader=§readerType::new(§stream.GetInputStreamAt(0))
     try {
      §length=Await (§reader.LoadAsync([uint32]§stream.Size)) ([uint32]) 1400
      if (§length -lt 1 -or §length -gt ${MediaImages.limit}) { return §null }
      §bytes=New-Object byte[] §length
      §reader.ReadBytes(§bytes)
      return [Convert]::ToBase64String(§bytes)
     } finally { §reader.Dispose() }
    } finally { §stream.Dispose() }
   }
   while (§null -ne (§line=[Console]::ReadLine())) {
    try {
     if (§line.Length -gt 16384) { throw 'Request too large' }
     §request=ConvertFrom-Json -InputObject §line
     §value=§null
     switch (§request.op) {
      'read' { §value=@(ReadSessions) }
      'command' { §value=Transport §request }
      'artwork' { §value=Picture §request }
      default { throw 'Invalid operation' }
     }
     §reply=ConvertTo-Json -InputObject @{ok=§true;value=§value} -Compress -Depth 5
    } catch { §reply='{"ok":false}' }
    [Console]::WriteLine(§reply)
    [Console]::Out.Flush()
   }
  """.trimIndent()
 }
}

internal class WindowsMediaWorker(private val name:String,private val commandLine:List<String>?):AutoCloseable {
 private data class Connection(val process:Process,val input:BufferedInputStream)
 private val connection=AtomicReference<Connection?>()
 private val closed=AtomicBoolean()
 private val lock=ReentrantLock()
 private val worker=ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,ArrayBlockingQueue(1),ThreadFactory { task ->
  Thread(task,"Aperture Windows Media "+name).apply { isDaemon=true }
 })
 @Volatile private var retryAt=0L

 fun request(request:JsonObject,maxBytes:Int,timeout:Long):JsonElement? {
  if (closed.get() || commandLine==null || !lock.tryLock()) return null
  try {
   if (closed.get() || retryAt!=0L && System.nanoTime()-retryAt<0L) return null
   val bytes=(request.toString()+"\n").toByteArray(Charsets.UTF_8)
   if (bytes.size>16384) return null
   val cold=connection.get()?.process?.isAlive!=true
   val future=worker.submit(Callable { transact(bytes,maxBytes) })
   return try {
    future.get(timeout+if (cold) 4500L else 0L,TimeUnit.MILLISECONDS)
   } catch (_:InterruptedException) {
    future.cancel(true);discard();Thread.currentThread().interrupt();null
   } catch (_:Exception) {
    future.cancel(true);discard();retryAt=System.nanoTime()+3_000_000_000L;null
   }
  } catch (_:Exception) { return null } finally { lock.unlock() }
 }

 private fun transact(request:ByteArray,maxBytes:Int):JsonElement? {
  if (closed.get() || Thread.currentThread().isInterrupted) return null
  val io=connection.get()?.takeIf { it.process.isAlive } ?: start() ?: return null
  io.process.outputStream.write(request);io.process.outputStream.flush()
  val line=ByteArrayOutputStream(minOf(maxBytes,4096))
  while (true) {
   val byte=io.input.read()
   if (byte<0) throw IllegalStateException("Media worker exited")
   if (byte==10) break
   if (line.size()>=maxBytes) throw IllegalStateException("Media response too large")
   line.write(byte)
  }
  val obj=JsonParser.parseString(line.toString(Charsets.UTF_8)).asJsonObject
  return obj.get("value").takeIf { obj.get("ok")?.asBoolean==true && it?.isJsonNull==false }
 }

 private fun start():Connection? {
  discard()
  if (closed.get() || Thread.currentThread().isInterrupted) return null
  val cmd=commandLine ?: return null
  val process=ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
  val io=Connection(process,BufferedInputStream(process.inputStream,8192))
  connection.set(io)
  if (closed.get() || Thread.currentThread().isInterrupted) { discard();return null }
  return io
 }

 private fun discard() {
  connection.getAndSet(null)?.process?.destroyForcibly()
 }

 override fun close() {
  if (!closed.compareAndSet(false,true)) return
  discard();worker.shutdownNow()
 }
}
