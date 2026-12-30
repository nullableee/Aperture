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

enum class AppearancePreference {
 system,dark,light;

 fun resolve(systemAppearance:Appearance)=when (this) {
  system -> systemAppearance
  dark -> Appearance.dark
  light -> Appearance.light
 }

 fun next()=entries[(ordinal+1)%entries.size]
}

enum class GlassPreference { frosted,liquid }

internal data class AppearancePreferences(val theme:AppearancePreference,val glass:GlassPreference)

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

 private fun field(obj:JsonObject?,name:String)=obj?.get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

 private fun preferences(obj:JsonObject?):AppearancePreferences? {
  val theme=AppearancePreference.entries.firstOrNull { it.name==field(obj,"theme") } ?: return null
  val glass=GlassPreference.entries.firstOrNull { it.name==field(obj,"glass") } ?: GlassPreference.liquid
  return AppearancePreferences(theme,glass)
 }

 fun read():AppearancePreference?=readPreferences()?.theme

 fun readPreferences():AppearancePreferences? {
  if (!Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) return preferences(parse(readBytes(file)))
  val data=legacy?.let(::readBytes) ?: return null
  val saved=preferences(parse(data)) ?: return null
  if (publish(data,replace=false)) return saved
  return if (Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) saved else preferences(parse(readBytes(file)))
 }

 @JvmOverloads fun write(theme:AppearancePreference,glass:GlassPreference?=null):Boolean {
  val obj=if (Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) JsonObject()
  else parse(readBytes(file) ?: return false) ?: JsonObject()
  obj.addProperty("theme",theme.name)
  if (glass!=null) obj.addProperty("glass",glass.name)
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
   else Files.createLink(destination,staging)
   true
  } catch (_:Exception) { false } finally { temporary?.let { try { Files.deleteIfExists(it) } catch (_:Exception) {} } }
 }

 companion object { private const val MAX_BYTES=4096 }
}

object AppearanceStore {
 @Volatile private var selected=AppearancePreferences(AppearancePreference.system,GlassPreference.liquid)
 val preference:AppearancePreference get()=selected.theme
 val glassPreference:GlassPreference get()=selected.glass
 private val detector by lazy { SystemAppearanceDetector.host() }
 private val monitor by lazy { SystemAppearanceMonitor(detector::detect) }
 val systemAppearance:Appearance get()=monitor.last
 val current:Appearance get()=preference.resolve(systemAppearance)
 @Volatile var configured=false
  private set
 private var loaded=false
 private val config by lazy {
  val loader=FabricLoader.getInstance()
  AppearanceConfig(loader.configDir.resolve("aperture/conf.cfg"),loader.gameDir.resolve("conf.cfg"))
 }

 @Synchronized fun load() {
  if (loaded) return
  val saved=config.readPreferences()
  selected=saved ?: AppearancePreferences(AppearancePreference.system,GlassPreference.liquid)
  configured=saved!=null
  loaded=true
  poll()
 }

 @Synchronized fun choose(theme:AppearancePreference):Boolean {
  if (!loaded) load()
  return choose(theme,glassPreference)
 }

 @Synchronized fun chooseGlass(glass:GlassPreference):Boolean {
  if (!loaded) load()
  return choose(preference,glass)
 }

 @Synchronized fun choose(theme:AppearancePreference,glass:GlassPreference):Boolean {
  if (!loaded) load()
  if (!config.write(theme,glass)) return false
  selected=AppearancePreferences(theme,glass)
  configured=true
  poll()
  return true
 }

 fun choose(theme:Appearance):Boolean=choose(if (theme==Appearance.light) AppearancePreference.light else AppearancePreference.dark)

 internal fun poll() { monitor.tick(preference==AppearancePreference.system) }
 internal fun close() { monitor.close();detector.close() }
}
