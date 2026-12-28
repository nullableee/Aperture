package why.nully.cry.client.appkit.spotlight

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.slf4j.LoggerFactory
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.Locale

internal class QuickKeysStore(directory:Path) {
 private val file=directory.resolve("quickkeys.json")
 private val gson=GsonBuilder().setPrettyPrinting().create()
 private val logger=LoggerFactory.getLogger("Aperture/QuickKeys")
 private var aliases=LinkedHashMap<String,String>()
 private var writable=true

 init {
  if (Files.isRegularFile(file)) try {
   require(Files.size(file)<=64L*1024L)
   val root=Files.newBufferedReader(file).use { JsonParser.parseReader(it).asJsonObject }
   require(root.get("version")?.asDouble==1.0)
   val entries=root.getAsJsonObject("keys")
   val next=LinkedHashMap<String,String>()
   for ((key,value) in entries.entrySet()) {
    if (validAlias(key) && value.isJsonPrimitive && value.asJsonPrimitive.isString && validId(value.asString) && next.size<limit) next[key]=value.asString
   }
   aliases=next
  } catch (error:Exception) {
   writable=false
   logger.warn("Could not load {}, leaving it untouched: {}",file,error.message)
  }
 }

 @Synchronized fun snapshot():Map<String,String> = aliases.toMap()

 @Synchronized fun save(alias:String,id:String):Boolean {
  val key=alias.lowercase(Locale.ROOT)
  if (!writable || !validAlias(key) || !validId(id) || aliases.containsKey(key) || aliases.size>=limit) return false
  val next=LinkedHashMap(aliases)
  next[key]=id
  return commit(next)
 }

 @Synchronized fun remove(alias:String):Boolean {
  val key=alias.lowercase(Locale.ROOT)
  if (!writable || !aliases.containsKey(key)) return false
  val next=LinkedHashMap(aliases)
  next.remove(key)
  return commit(next)
 }

 private fun commit(next:LinkedHashMap<String,String>):Boolean {
  var temporary:Path?=null
  try {
   Files.createDirectories(file.parent)
   val keys=JsonObject()
   for ((key,id) in next) keys.addProperty(key,id)
   val json=JsonObject().apply { addProperty("version",1);add("keys",keys) }
   val tmp=Files.createTempFile(file.parent,".quickkeys-",".tmp")
   temporary=tmp
   Files.newBufferedWriter(tmp).use { gson.toJson(json,it) }
   FileChannel.open(tmp,StandardOpenOption.WRITE).use { it.force(true) }
   Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
   aliases=next
   return true
  } catch (error:Exception) {
   logger.warn("Could not save {}: {}",file,error.message)
   return false
  } finally {
   if (temporary!=null) try { Files.deleteIfExists(temporary) } catch (error:Exception) {
    logger.warn("Could not remove temporary Quick Keys file: {}",error.message)
   }
  }
 }

 companion object {
  const val limit=64
  private val aliasPattern=Regex("[a-z][a-z0-9_-]{0,15}")
  private val reserved=setOf("qk","quickkey","quickkeys","search","modules","settings","actions","history","timer","tm","stopwatch","sw","clock","time","calculator","calc","convert","conversion","remove","delete")
  fun validAlias(value:String)=aliasPattern.matches(value) && value !in reserved
  private fun validId(value:String)=value.isNotBlank() && value.length<=128 && value.none(Char::isISOControl) && value!="clickgui"
 }
}
