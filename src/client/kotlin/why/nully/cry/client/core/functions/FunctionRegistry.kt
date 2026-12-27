package why.nully.cry.client.core.functions

import meteordevelopment.orbit.IEventBus
import org.reflections.Reflections
import org.reflections.scanners.Scanners
import org.reflections.util.ClasspathHelper
import org.reflections.util.ConfigurationBuilder
import org.reflections.util.FilterBuilder
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.Locale

class FunctionRegistry(private val bus: IEventBus) {
 @Volatile private var entries: List<Function>?=null
 val all: List<Function> get()=entries.orEmpty()

 @Synchronized fun initialize() {
  if (entries!=null) return
  val base=Function::class.java
  val pkg=base.packageName
  val loader=base.classLoader
  val urls=ClasspathHelper.forPackage(pkg,loader).toMutableSet()
  base.protectionDomain.codeSource?.location?.let(urls::add)
  check(urls.isNotEmpty()) { "No classpath roots for $pkg" }
  val config=ConfigurationBuilder().setUrls(urls).addClassLoaders(loader)
   .setScanners(Scanners.SubTypes).filterInputsBy(FilterBuilder().includePackage(pkg))
  val found=Reflections(config).getSubTypesOf(base).asSequence()
   .filter { it.packageName==pkg || it.packageName.startsWith("$pkg.") }
   .filterNot { it.isInterface || Modifier.isAbstract(it.modifiers) || it.isSynthetic || it.isAnonymousClass || it.isLocalClass }
   .sortedBy { it.name }.map(::instantiate).toList()

  val names=HashSet<String>()
  for (fn in found) require(names.add(key(fn.name))) { "Duplicate function name: ${fn.name}" }
  for (fn in found) fn.attach(bus)
  entries=Collections.unmodifiableList(found)
 }

 operator fun get(name: String): Function?=all.firstOrNull { key(it.name)==key(name) }
 operator fun <T: Function> get(type: Class<T>): T?=all.firstOrNull { it.javaClass==type }?.let(type::cast)
 fun byCategory(category: Category): List<Function> = all.filter { it.category==category }

 private fun key(name: String)=name.trim().lowercase(Locale.ROOT)

 private fun instantiate(type: Class<out Function>): Function {
  try {
   val singleton=type.declaredFields.firstOrNull {
    it.name=="INSTANCE" && it.type==type && Modifier.isStatic(it.modifiers) && Modifier.isPublic(it.modifiers)
   }
   if (singleton!=null) return type.cast(singleton.get(null))
   return type.getConstructor().newInstance()
  } catch (error: ReflectiveOperationException) {
   throw IllegalStateException("Cannot register ${type.name}: expected a Kotlin object or a public no-arg class",error)
  }
 }
}
