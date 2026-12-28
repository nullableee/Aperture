package why.nully.cry.client.appkit.activity.media

import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64

internal class WindowsMedia:MediaBackend {
 private data class Identity(val source:String,val title:String,val artist:String,val album:String)
 private val executable=System.getenv("SystemRoot")?.let { Path.of(it,"System32","WindowsPowerShell","v1.0","powershell.exe") }
  ?.takeIf(Files::isExecutable)?.toString()
 private val identities=HashMap<String,Identity>()
 private var artKey=""
 private var artAttemptAt=0L
 private var cachedArt:MediaArtwork?=null
 private val manager="""
  §ErrorActionPreference='Stop'
  [Console]::OutputEncoding=[Text.Encoding]::UTF8
  Add-Type -AssemblyName System.Runtime.WindowsRuntime
  §managerType=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]
  §mediaType=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties,Windows.Media.Control,ContentType=WindowsRuntime]
  §asTask=[System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { §_.Name -eq 'AsTask' -and §_.IsGenericMethod -and §_.GetParameters().Length -eq 1 -and §_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
  function Await(§operation,§type) {
   §task=§asTask.MakeGenericMethod(§type).Invoke(§null,@(§operation))
   if (-not §task.Wait(1400)) { throw 'Timeout' }
   return §task.Result
  }
  §manager=Await (§managerType::RequestAsync()) §managerType
 """.trimIndent()

 private fun run(script:String,limit:Int=65536):String? {
  val path=executable ?: return null
  val encoded=Base64.getEncoder().encodeToString((manager+"\n"+script).replace('§','$').toByteArray(Charsets.UTF_16LE))
  return MediaProcess.run(listOf(path,"-NoLogo","-NoProfile","-NonInteractive","-EncodedCommand",encoded),limit,5000)
 }

 override fun read():List<MediaSample> {
  identities.clear()
  val raw=run("""
   §rows=@()
   foreach (§session in §manager.GetSessions() | Select-Object -First 6) {
    try {
     §state=§session.GetPlaybackInfo().PlaybackStatus.ToString()
     if (§state -ne 'Playing' -and §state -ne 'Paused') { continue }
     §info=Await (§session.TryGetMediaPropertiesAsync()) §mediaType
     §timeline=§session.GetTimelineProperties()
     §duration=[math]::Max(0,(§timeline.EndTime-§timeline.StartTime).TotalMilliseconds)
     §position=[math]::Max(0,(§timeline.Position-§timeline.StartTime).TotalMilliseconds)
     if (§state -eq 'Playing') {
      §position+=[math]::Max(0,([DateTimeOffset]::UtcNow-§timeline.LastUpdatedTime).TotalMilliseconds)
     }
     §rows+=@{source=§session.SourceAppUserModelId;title=§info.Title;artist=§info.Artist;album=§info.AlbumTitle;duration=§duration;position=§position;playing=(§state -eq 'Playing')}
    } catch {}
   }
   ConvertTo-Json -InputObject §rows -Compress -Depth 3
  """.trimIndent()) ?: return emptyList()
  return parse(raw).also { list ->
   for ((sample,identity) in list) identities[sample.track.id]=identity
  }.map { it.first }
 }

 private fun parse(raw:String):List<Pair<MediaSample,Identity>> = try {
  val array=JsonParser.parseString(raw).asJsonArray
  array.take(6).mapNotNull { item ->
   val obj=item.asJsonObject
   fun field(name:String)=obj.get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
   val identity=Identity(field("source").take(512),field("title").take(512),field("artist").take(512),field("album").take(512))
   if (identity.source.isBlank() || identity.title.isBlank()) return@mapNotNull null
   val key="windows:"+LocalLyrics.digest(listOf(identity.source,identity.title,identity.artist,identity.album).joinToString("\u001f"))
   val duration=field("duration").toDoubleOrNull()?.takeIf(Double::isFinite)?.coerceIn(0.0,604_800_000.0)?.toLong() ?: 0L
   val position=field("position").toDoubleOrNull()?.takeIf(Double::isFinite)?.coerceIn(0.0,duration.takeIf { it>0 }?.toDouble() ?: 604_800_000.0)?.toLong() ?: 0L
   MediaSample(identity.source,MediaTrack(key,identity.title,identity.artist,identity.album,duration,position,field("playing")=="true")) to identity
  }
 } catch (_:Exception) { emptyList() }

 private fun literal(value:String)="[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('"+Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))+"'))"

 private fun match(identity:Identity)= """
  §session=§manager.GetSessions() | Where-Object { §_.SourceAppUserModelId -ceq (${literal(identity.source)}) } | Select-Object -First 1
  if (§null -eq §session) { return }
  §info=Await (§session.TryGetMediaPropertiesAsync()) §mediaType
  if (§info.Title -cne (${literal(identity.title)}) -or §info.Artist -cne (${literal(identity.artist)}) -or §info.AlbumTitle -cne (${literal(identity.album)})) { return }
 """.trimIndent()

 override fun command(source:String,id:String,action:MediaAction,positionMs:Long):Boolean {
  val identity=identities[id]?.takeIf { it.source==source } ?: return false
  val operation=when (action) {
   MediaAction.previous -> "§session.TrySkipPreviousAsync()"
   MediaAction.playPause -> "§session.TryTogglePlayPauseAsync()"
   MediaAction.next -> "§session.TrySkipNextAsync()"
   MediaAction.seek -> "§session.TryChangePlaybackPositionAsync([long](§session.GetTimelineProperties().StartTime.Ticks+${positionMs.coerceIn(0L,604_800_000L)*10_000L}))"
  }
  return run(match(identity)+"\nif (Await ("+operation+") ([bool])) { 'ok' }")=="ok"
 }

 override fun artwork(source:String,id:String):MediaArtwork? {
  val identity=identities[id]?.takeIf { it.source==source } ?: return null
  val now=System.nanoTime()
  if (id==artKey && (cachedArt!=null || now-artAttemptAt<30_000_000_000L)) return cachedArt
  artKey=id;artAttemptAt=now;cachedArt=null
  val raw=run(match(identity)+"\n"+"""
   if (§null -eq §info.Thumbnail) { return }
   §streamType=[Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime]
   §readerType=[Windows.Storage.Streams.DataReader,Windows.Storage.Streams,ContentType=WindowsRuntime]
   §stream=Await (§info.Thumbnail.OpenReadAsync()) §streamType
   try {
    if (§stream.Size -lt 1 -or §stream.Size -gt ${MediaImages.limit}) { return }
    §reader=§readerType::new(§stream.GetInputStreamAt(0))
    try {
     §length=Await (§reader.LoadAsync([uint32]§stream.Size)) ([uint32])
     §bytes=New-Object byte[] §length
     §reader.ReadBytes(§bytes)
     [Convert]::ToBase64String(§bytes)
    } finally { §reader.Dispose() }
   } finally { §stream.Dispose() }
  """.trimIndent(),MediaImages.limit*2) ?: return null
  cachedArt=try { MediaImages.decode(LocalLyrics.digest(id),Base64.getDecoder().decode(raw)) } catch (_:Exception) { null }
  return cachedArt
 }
}
