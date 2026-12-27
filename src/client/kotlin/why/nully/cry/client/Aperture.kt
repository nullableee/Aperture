package why.nully.cry.client

import java.lang.invoke.MethodHandles
import meteordevelopment.orbit.EventBus
import meteordevelopment.orbit.IEventBus
import org.slf4j.LoggerFactory
import why.nully.cry.client.core.events.EventTick
import why.nully.cry.client.core.functions.FunctionRegistry

enum class Aperture {
 instance;

 val eventBus: IEventBus=EventBus().apply {
  registerLambdaFactory("why.nully.cry.client.") { _,type ->
   MethodHandles.privateLookupIn(type,MethodHandles.lookup())
  }
 }
 val functions=FunctionRegistry(eventBus)
 @Volatile private var started=false
 val initialized:Boolean get()=started

 @Synchronized fun initialize() {
  if (started) return
  functions.initialize()
  started=true
  LoggerFactory.getLogger("Aperture").info("Aperture initialized")
 }

 fun tick() { if (started) eventBus.post(EventTick) }
}
