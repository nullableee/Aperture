package why.nully.cry.client.core.functions

import meteordevelopment.orbit.IEventBus

abstract class Function @JvmOverloads protected constructor(
 val name: String,
 val category: Category,
 val description: String=""
) {
 private var eventBus: IEventBus?=null
 var enabled=false
  private set

 init { require(name.isNotBlank()) { "Function name must not be blank" } }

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
 }

 fun disable() {
  if (!enabled) return
  checkNotNull(eventBus).unsubscribe(this)
  enabled=false
  onDisable()
 }

 fun toggle() { if (enabled) disable() else enable() }

 protected open fun onEnable() {}
 protected open fun onDisable() {}
}
