package why.nully.cry.client.core.config

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.fabricmc.loader.api.FabricLoader
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

enum class Appearance {
 light,dark;

 fun color(dark:Int,light:Int)=if (this==Appearance.light) light else dark
}

internal class AppearanceConfig(private val file:Path,private val legacy:Path?=null) {
 private fun readBytes(path:Path):ByteArray? {
  return try {
   if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS) || Files.size(path)>MAX_BYTES) return null
   Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS).use { it.readNBytes(MAX_BYTES+1) }.takeIf { it.size<=MAX_BYTES }
  } catch (_:Exception) { null }
 }

 private fun parse(data:ByteArray?):JsonObject? {
  return try { data?.let { JsonParser.parseString(it.toString(Charsets.UTF_8)).asJsonObject } }
  catch (_:Exception) { null }
 }

 private fun theme(obj:JsonObject?):Appearance? {
  val field=obj?.get("theme")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString ?: return null
  return Appearance.entries.firstOrNull { it.name==field }
 }

 fun read():Appearance? {
  // Any destination entry, including an invalid or inaccessible one, is authoritative.
  if (!Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) return theme(parse(readBytes(file)))
  val data=legacy?.let(::readBytes) ?: return null
  val saved=theme(parse(data)) ?: return null
  if (publish(data,replace=false)) return saved
  // A concurrent destination creation wins. Otherwise keep using the legacy preference
  // if migration is temporarily impossible; the original is never removed.
  return if (Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) saved else theme(parse(readBytes(file)))
 }

 fun write(theme:Appearance):Boolean {
  val obj=if (Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) JsonObject()
  else parse(readBytes(file) ?: return false) ?: JsonObject()
  obj.addProperty("theme",theme.name)
  val data=(obj.toString()+"\n").toByteArray(Charsets.UTF_8)
  return publish(data,replace=true)
 }

 private fun publish(data:ByteArray,replace:Boolean):Boolean {
  if (data.size>MAX_BYTES) return false
  var temporary:Path?=null
  return try {
   val destination=file.toAbsolutePath().normalize()
   val parent=destination.parent ?: return false
   Files.createDirectories(parent)
   if (!Files.isDirectory(parent,LinkOption.NOFOLLOW_LINKS)) return false
   if (!Files.notExists(destination,LinkOption.NOFOLLOW_LINKS) &&
    (!replace || !Files.isRegularFile(destination,LinkOption.NOFOLLOW_LINKS))) return false
   val staging=Files.createTempFile(parent,".aperture-conf-",".tmp")
   temporary=staging
   Files.write(staging,data,StandardOpenOption.TRUNCATE_EXISTING)
   FileChannel.open(staging,StandardOpenOption.WRITE).use { it.force(true) }
   if (replace) Files.move(staging,destination,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
   // Files.move(ATOMIC_MOVE) may replace an existing target even without REPLACE_EXISTING.
   // A hard link publishes a complete file atomically and fails if the name already exists.
   else Files.createLink(destination,staging)
   true
  } catch (_:Exception) { false } finally { temporary?.let { try { Files.deleteIfExists(it) } catch (_:Exception) {} } }
 }

 companion object { private const val MAX_BYTES=4096 }
}

object AppearanceStore {
 @Volatile var current=Appearance.dark
  private set
 @Volatile var configured=false
  private set
 private var loaded=false
 private val config by lazy {
  val loader=FabricLoader.getInstance()
  AppearanceConfig(loader.configDir.resolve("aperture/conf.cfg"),loader.gameDir.resolve("conf.cfg"))
 }

 @Synchronized fun load() {
  if (loaded) return
  val saved=config.read()
  current=saved ?: Appearance.dark
  configured=saved!=null
  loaded=true
 }

 @Synchronized fun choose(theme:Appearance):Boolean {
  if (!loaded) load()
  if (!config.write(theme)) return false
  current=theme
  configured=true
  return true
 }
}
