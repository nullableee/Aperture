package why.nully.cry.client.core.config

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.slf4j.LoggerFactory
import why.nully.cry.client.core.functions.Function
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

internal class SettingsConfig(directory:Path) {
 private val file=directory.resolve("settings.json")
 private val gson=GsonBuilder().setPrettyPrinting().create()
 private val logger=LoggerFactory.getLogger("Aperture/Settings")
 private var snapshot:JsonObject?=null
 private var newerVersion=false

 @Synchronized fun load(functions:List<Function>) {
  functions.forEach { fn -> fn.settings.filter { it.storedWithModule }.forEach { it.reset() } }
  snapshot=null;newerVersion=false
  if (!Files.isRegularFile(file)) return
  try {
   require(Files.size(file)<=2L*1024L*1024L) { "Settings file is too large" }
   val json=Files.newBufferedReader(file).use { JsonParser.parseReader(it).asJsonObject }
   val version=json.get("version")
   require(version!=null && version.isJsonPrimitive && version.asJsonPrimitive.isNumber && version.asDouble.isFinite()) { "Invalid settings version" }
   if (version.asDouble!=1.0) {
    newerVersion=true
    logger.warn("Unsupported settings version; leaving {} untouched",file)
    return
   }
   val modules=child(json,"functions")
   for (fn in functions) {
    val module=child(modules,fn.id)
    for (setting in fn.settings) if (setting.storedWithModule) setting.restore(module?.get(setting.id))
   }
   snapshot=json
  } catch (error:Exception) {
   functions.forEach { fn -> fn.settings.filter { it.storedWithModule }.forEach { it.reset() } }
   logger.warn("Could not load {}, using defaults: {}",file,error.message)
  }
 }

 @Synchronized fun save(functions:List<Function>):Boolean {
  if (newerVersion) return false
  var temporary:Path?=null
  try {
   val json=snapshot?.deepCopy() ?: JsonObject()
   json.addProperty("version",1)
   val modules=child(json,"functions") ?: JsonObject().also { json.add("functions",it) }
   for (fn in functions) {
    if (fn.settings.none { it.storedWithModule }) continue
    val module=child(modules,fn.id) ?: JsonObject().also { modules.add(fn.id,it) }
    for (setting in fn.settings) {
     if (setting.storedWithModule) module.add(setting.id,setting.encode()) else module.remove(setting.id)
    }
   }
   if (json==snapshot && Files.isRegularFile(file)) return true
   Files.createDirectories(file.parent)
   val tmp=Files.createTempFile(file.parent,".settings-",".tmp")
   temporary=tmp
   Files.newBufferedWriter(tmp).use { gson.toJson(json,it) }
   FileChannel.open(tmp,StandardOpenOption.WRITE).use { it.force(true) }
   Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
   snapshot=json
   return true
  } catch (error:Exception) {
   logger.warn("Could not save {}: {}",file,error.message)
   return false
  } finally {
   if (temporary!=null) try { Files.deleteIfExists(temporary) } catch (error:Exception) {
    logger.warn("Could not remove temporary settings file: {}",error.message)
   }
  }
 }

 private fun child(parent:JsonObject?,key:String):JsonObject?=parent?.get(key)?.takeIf { it.isJsonObject }?.asJsonObject
}
