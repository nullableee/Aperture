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
import kotlin.math.roundToInt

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

object BlurPreference {
 const val DEFAULT=1f
 const val MIN=0f
 const val MAX=2f
 const val STEP=0.05f
 fun valid(value:Float)=value.isFinite() && value in MIN..MAX
 fun fromFraction(fraction:Float):Float {
  if (!fraction.isFinite()) return DEFAULT
  return ((fraction.coerceIn(0f,1f)*(MAX-MIN)/STEP).roundToInt()*STEP+MIN).coerceIn(MIN,MAX)
 }
}

internal data class AppearancePreferences(val theme:AppearancePreference,val glass:GlassPreference,val blur:Float=BlurPreference.DEFAULT)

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
  val blur=try {
   obj?.get("blur")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asFloat?.takeIf(BlurPreference::valid)
  } catch (_:NumberFormatException) { null }
  return AppearancePreferences(theme,glass,blur ?: BlurPreference.DEFAULT)
 }

 fun read():AppearancePreference?=readPreferences()?.theme

 fun readPreferences():AppearancePreferences? {
  if (!Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) return preferences(parse(readBytes(file)))
  val data=legacy?.let(::readBytes) ?: return null
  val saved=preferences(parse(data)) ?: return null
  if (publish(data,replace=false)) return saved
  return if (Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) saved else preferences(parse(readBytes(file)))
 }

 @JvmOverloads fun write(theme:AppearancePreference,glass:GlassPreference?=null,blur:Float?=null):Boolean {
  if (blur!=null && !BlurPreference.valid(blur)) return false
  val obj=if (Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) JsonObject()
  else parse(readBytes(file) ?: return false) ?: JsonObject()
  obj.addProperty("theme",theme.name)
  if (glass!=null) obj.addProperty("glass",glass.name)
  if (blur!=null) obj.addProperty("blur",blur)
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
 val blurMultiplier:Float get()=selected.blur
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
  return choose(theme,glassPreference,blurMultiplier)
 }

 @Synchronized fun chooseGlass(glass:GlassPreference):Boolean {
  if (!loaded) load()
  return choose(preference,glass,blurMultiplier)
 }

 @Synchronized fun chooseBlur(blur:Float):Boolean {
  if (!loaded) load()
  return choose(preference,glassPreference,blur)
 }

 @Synchronized fun choose(theme:AppearancePreference,glass:GlassPreference):Boolean {
  if (!loaded) load()
  return choose(theme,glass,blurMultiplier)
 }

 @Synchronized fun choose(theme:AppearancePreference,glass:GlassPreference,blur:Float):Boolean {
  if (!loaded) load()
  if (!config.write(theme,glass,blur)) return false
  selected=AppearancePreferences(theme,glass,blur)
  configured=true
  poll()
  return true
 }

 fun choose(theme:Appearance):Boolean=choose(if (theme==Appearance.light) AppearancePreference.light else AppearancePreference.dark)

 internal fun poll() { monitor.tick(preference==AppearancePreference.system) }
 internal fun close() { monitor.close();detector.close() }
}
