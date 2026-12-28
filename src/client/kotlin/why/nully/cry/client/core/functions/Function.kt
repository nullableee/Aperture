package why.nully.cry.client.core.functions

import meteordevelopment.orbit.IEventBus
import why.nully.cry.client.appkit.activity.IslandActivities
import why.nully.cry.client.core.settings.Setting
import java.util.Collections
import java.util.Locale

abstract class Function @JvmOverloads protected constructor(
 val name: String,
 val category: Category,
 val description: String="",
 val defaultKey:Int=0
) {
 val id:String=name.trim().lowercase(Locale.ROOT).replace(' ','_')
 private val entries=ArrayList<Setting<*>>()
 val settings:List<Setting<*>> = Collections.unmodifiableList(entries)

 private var eventBus: IEventBus?=null
 var enabled=false
  private set

 init { require(name.isNotBlank()) { "Function name must not be blank" } }

 protected fun <T:Setting<*>> setting(item:T,visibleWhen:()->Boolean={ true }):T {
  check(eventBus==null) { "Register settings before attaching $name" }
  require(entries.none { it.id==item.id }) { "Duplicate setting $name/${item.id}" }
  item.visibility=visibleWhen
  entries+=item
  return item
 }

 fun resetSettings() { settings.forEach { it.reset() } }

 internal fun attach(bus: IEventBus) {
  check(eventBus==null || eventBus===bus) { "$name already belongs to another event bus" }
  eventBus=bus
 }

 fun enable() {
  if (enabled) return
  val bus=checkNotNull(eventBus) { "$name is not registered" }
  bus.subscribe(this)
  enabled=true
  try { onEnable() } catch (error: Throwable) {
   enabled=false
   bus.unsubscribe(this)
   throw error
  }
  if (enabled) IslandActivities.moduleChanged(id,name,true)
 }

 fun disable() {
  if (!enabled) return
  checkNotNull(eventBus).unsubscribe(this)
  enabled=false
  onDisable()
  if (!enabled) IslandActivities.moduleChanged(id,name,false)
 }

 fun toggle() { if (enabled) disable() else enable() }

 protected open fun onEnable() {}
 protected open fun onDisable() {}
}
