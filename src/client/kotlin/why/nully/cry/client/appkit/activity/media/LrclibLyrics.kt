package why.nully.cry.client.appkit.activity.media

import com.google.gson.JsonParser
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.text.Normalizer
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.random.Random

internal class LrclibLyrics(
 private val request:(URI)->Reply={ http(it) },private val clock:()->Long=System::nanoTime
):LyricsProvider {
 internal data class Reply(val status:Int,val body:String="",val retryAfter:String?=null)
 private data class Entry(val until:Long,val lyrics:List<LyricLine>)
 private val cache=object:LinkedHashMap<LyricsQuery,Entry>(64,0.75f,true) {
  override fun removeEldestEntry(eldest:MutableMap.MutableEntry<LyricsQuery,Entry>?)=size>48
 }
 private var blockedUntil=0L
 private var nextRequest=0L

 @Synchronized override fun read(query:LyricsQuery):List<LyricLine>? {
  if (Thread.currentThread().isInterrupted || !valid(query)) return null
  val key=query.copy(artist=displayName(query.artist),title=displayName(query.title),album=query.album.trim())
  val now=clock()
  cache[key]?.let { if (now-it.until<0L) return it.lyrics else cache.remove(key) }
  if (blockedUntil!=0L && now-blockedUntil<0L || nextRequest!=0L && now-nextRequest<0L) return null
  var first=true
  fun next(url:URI):Reply? {
   if (!first && !pace()) return null
   first=false
   val reply=fetch(url)
   return reply.takeUnless { it.status==429 || it.status==503 || Thread.currentThread().isInterrupted }
  }
  var status=404
  var result:List<LyricLine>?=null
  for (candidate in variants(key)) {
   val url=uri(candidate) ?: continue
   var reply=next(url) ?: return null
   status=reply.status
   result=if (status==200) parse(candidate,reply.body) else null
   if (!result.isNullOrEmpty()) break
   if (status !in setOf(200,404)) break
   val search=searchUri(candidate) ?: continue
   reply=next(search) ?: return null
   status=reply.status
   if (status !in setOf(200,404)) break
   val id=if (status==200) select(candidate,reply.body) else null
   if (id!=null) {
    reply=next(URI.create("https://lrclib.net/api/get/$id")) ?: return null
    status=reply.status
    result=if (status==200) parse(candidate,reply.body) else null
    if (!result.isNullOrEmpty() || status !in setOf(200,404)) break
   }
  }
  val ttl=when {
   result!=null && result.isNotEmpty() -> 3_600L
   status==404 || status==200 -> 600L
   else -> 30L
  }
  val lines=result.orEmpty()
  cache[key]=Entry(clock()+TimeUnit.SECONDS.toNanos(ttl),lines)
  return lines
 }

 private fun fetch(uri:URI):Reply {
  val reply=if (Thread.currentThread().isInterrupted) Reply(0) else try { request(uri) } catch (_:Exception) { Reply(0) }
  val completed=clock()
  nextRequest=completed+500_000_000L
  if (reply.status==429 || reply.status==503) {
   val delay=retryDelay(reply.retryAfter)
   blockedUntil=completed+TimeUnit.SECONDS.toNanos(delay)+TimeUnit.MILLISECONDS.toNanos(Random.nextLong(100,501))
  }
  return reply
 }

 private fun pace():Boolean=try { Thread.sleep(500);!Thread.currentThread().isInterrupted }
 catch (_:InterruptedException) { Thread.currentThread().interrupt();false }

 companion object {
  val shared=LrclibLyrics()
  private const val limit=1024*1024
  private val header="Aperture/1.0 (https://github.com/nullableee/Aperture)"
  private val decoration=Regex("^[\\s☆★✩✪✫✬✭✮✯✰✦✧♡♥♱†]+|[\\s☆★✩✪✫✬✭✮✯✰✦✧♡♥♱†]+$")
  private val whitespace=Regex("\\s+")
  internal fun displayName(value:String)=Normalizer.normalize(value,Normalizer.Form.NFKC).replace(decoration,"").trim().ifBlank { value.trim() }
  private fun normalized(value:String)=displayName(value).lowercase(Locale.ROOT).replace(whitespace," ")
  private fun safeField(value:String)=value.length<=512 && value.none(Char::isISOControl)
  private fun valid(query:LyricsQuery)=query.artist.isNotBlank() && query.title.isNotBlank() &&
   safeField(query.artist) && safeField(query.title) && safeField(query.album) && query.durationMs in 1000..3_600_000L

  private val artistSeparator=Regex("\\s+[-–—]\\s+")
  private val producerCredit=Regex("(?i)\\s*(?:\\(\\s*prod(?:uced)?\\.?\\s+(?:by\\s+)?[^()]+\\)|\\[\\s*prod(?:uced)?\\.?\\s+(?:by\\s+)?[^\\[\\]]+\\]|\\s+[-–—]\\s+prod(?:uced)?\\.?\\s+(?:by\\s+)?.+)$")

  private val featuredCredit=Regex("(?i)\\s+(?:w/\\s*|(?:feat(?:uring)?|ft)\\.?\\s+).+$|\\s*[\\[(]\\s*(?:w/\\s*|(?:feat(?:uring)?|ft)\\.?\\s+)[^\\]\\)]+[\\])]$")

  private val aliasSuffix=Regex("\\s*\\(([^()]{1,80})\\)$")
  private val versionWords=Regex("(?i)\\b(?:live|remix|remaster(?:ed)?|sped|slowed|reverb|instrumental|acoustic|demo|edit|radio|extended|version|cover|clean|explicit|part|reprise|intro|outro|alternate|mix|take)\\b|\\b(?:pt|vol)\\.?")
  private val artistJoin=Regex("(?i)\\s*(?:,|&|;|\\s+(?:feat(?:uring)?|ft)\\.?\\s+|\\s+x\\s+)\\s*")
  private fun withoutCredits(value:String)=value.replace(producerCredit,"").trim().replace(featuredCredit,"").trim().ifBlank { value.trim() }
  private fun baseAlias(value:String):String? {
   val suffix=aliasSuffix.find(value) ?: return null
   if (versionWords.containsMatchIn(suffix.groupValues[1]) || suffix.groupValues[1].any(Char::isDigit)) return null
   return value.substring(0,suffix.range.first).trim().takeIf(String::isNotBlank)
  }
  private fun titleQuality(query:String,record:String):Int {
   val q=normalized(query);val r=normalized(record)
   if (q==r) return 3
   val qc=withoutCredits(query);val rc=withoutCredits(record)
   if (normalized(qc)==normalized(rc)) return 2
   val qa=normalized(baseAlias(qc) ?: qc);val ra=normalized(baseAlias(rc) ?: rc)
   return if (qa.isNotBlank() && qa==ra) 1 else 0
  }
  private fun artistQuality(query:String,record:String):Int {
   if (normalized(query)==normalized(record)) return 2
   val q=artistJoin.split(query).map(::normalized).filter { it.isNotBlank() }
   val r=artistJoin.split(record).map(::normalized).filter { it.isNotBlank() }
   return if (q.any { it in r }) 1 else 0
  }

  internal fun variants(query:LyricsQuery):List<LyricsQuery> {
   val original=query.copy(artist=displayName(query.artist),title=displayName(query.title),album=query.album.trim())
   val cleanTitle=withoutCredits(original.title)
   val creditRemoved=cleanTitle.isNotBlank() && cleanTitle!=original.title
   val parts=artistSeparator.split(cleanTitle,limit=2)
   val album=original.album.takeUnless { normalized(it)==normalized(original.title) }.orEmpty()
   val derived=if (parts.size==2 && parts[0].isNotBlank() && parts[1].isNotBlank())
    original.copy(artist=displayName(parts[0]),title=displayName(parts[1]),album=album)
   else if (creditRemoved) original.copy(title=cleanTitle,album=album) else null
   val preferred=if (creditRemoved || (derived!=null && original.album.isNotBlank() && album.isBlank())) derived ?: original else original
   val alias=baseAlias(preferred.title)?.let { preferred.copy(title=it) }
   return listOfNotNull(preferred,alias,derived,original).filter(::valid).distinct().take(3)
  }

  internal fun uri(query:LyricsQuery):URI? {
   if (!valid(query)) return null
   val values=linkedMapOf("track_name" to query.title.trim(),"artist_name" to query.artist.trim(),
    "duration" to (query.durationMs/1000.0).roundToLong().toString())
   if (query.album.isNotBlank()) values["album_name"]=query.album.trim()
   val params=values.entries.joinToString("&") { it.key+"="+URLEncoder.encode(it.value,Charsets.UTF_8) }
   return URI.create("https://lrclib.net/api/get?"+params)
  }

  internal fun searchUri(query:LyricsQuery):URI? {
   if (!valid(query)) return null
   val title=URLEncoder.encode(query.title.trim(),Charsets.UTF_8)
   val artist=URLEncoder.encode(query.artist.trim(),Charsets.UTF_8)
   return URI.create("https://lrclib.net/api/v2/search?track_name=$title&artist_name=$artist")
  }

  internal fun select(query:LyricsQuery,body:String):Long? {
   if (body.length>limit) return null
   return try {
    data class Candidate(val id:Long,val title:Int,val artist:Int,val album:Boolean,val difference:Double)
    JsonParser.parseString(body).asJsonArray.take(20).mapNotNull { item ->
     val obj=item.asJsonObject
     fun text(field:String)=obj.get(field)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString.orEmpty()
     val title=titleQuality(query.title,text("trackName"));val artist=artistQuality(query.artist,text("artistName"))
     if (title==0 || artist==0) return@mapNotNull null
     if (obj.get("hasSyncedLyrics")?.let { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean && it.asBoolean }!=true) return@mapNotNull null
     val seconds=obj.get("duration")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble ?: return@mapNotNull null
     val difference=abs(seconds*1000-query.durationMs)
     if (!difference.isFinite() || difference>2500) return@mapNotNull null
     val id=obj.get("id")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asLong?.takeIf { it>0 } ?: return@mapNotNull null
     Candidate(id,title,artist,query.album.isNotBlank() && normalized(text("albumName"))==normalized(query.album),difference)
    }.minWithOrNull(compareByDescending<Candidate> { it.title }.thenByDescending { it.artist }.thenByDescending { it.album }.thenBy { it.difference })?.id
   } catch (_:Exception) { null }
  }

  internal fun parse(query:LyricsQuery,body:String):List<LyricLine>? {
   if (body.length>limit) return null
   return try {
    val obj=JsonParser.parseString(body).asJsonObject
    fun text(field:String)=obj.get(field)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
    if (titleQuality(query.title,text("trackName") ?: return null)==0 || artistQuality(query.artist,text("artistName") ?: return null)==0) return null
    val duration=obj.get("duration")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble ?: return null
    if (!duration.isFinite() || abs(duration*1000-query.durationMs)>2500) return null
    if (obj.get("instrumental")?.let { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean && it.asBoolean }==true) return emptyList()
    val lyrics=text("syncedLyrics") ?: return emptyList()
    LocalLyrics.parse(lyrics).filter { it.atMs<=query.durationMs+2000L }
   } catch (_:Exception) { null }
  }

  internal fun retryDelay(value:String?,nowMs:Long=System.currentTimeMillis()):Long {
   val seconds=value?.trim()?.toLongOrNull() ?: try {
    val deadline=ZonedDateTime.parse(value,DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    ((deadline-nowMs).coerceAtLeast(0L)+999)/1000
   } catch (_:Exception) { 60L }
   return seconds.coerceIn(1L,31_536_000L)
  }

  private fun http(uri:URI):Reply {
   val connection=uri.toURL().openConnection() as HttpURLConnection
   return try {
    connection.instanceFollowRedirects=false
    connection.connectTimeout=2200;connection.readTimeout=2000
    connection.setRequestProperty("User-Agent",header)
    connection.setRequestProperty("Accept","application/json")
    val status=connection.responseCode
    val retry=connection.getHeaderField("Retry-After")
    if (status!=200 || connection.contentLengthLong>limit || connection.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)!="application/json") return Reply(status,retryAfter=retry)
    val end=System.nanoTime()+5_000_000_000L
    connection.inputStream.use { input ->
     val output=ByteArrayOutputStream()
     val buffer=ByteArray(8192)
     while (true) {
      if (Thread.currentThread().isInterrupted || System.nanoTime()-end>=0L) return Reply(0)
      val count=input.read(buffer)
      if (count<0) break
      if (output.size()+count>limit) return Reply(0)
      output.write(buffer,0,count)
     }
     Reply(status,output.toString(Charsets.UTF_8),retry)
    }
   } catch (_:Exception) { Reply(0) } finally { connection.disconnect() }
  }
 }
}
