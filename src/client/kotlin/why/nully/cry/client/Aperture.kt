package why.nully.cry.client

import java.lang.invoke.MethodHandles
import meteordevelopment.orbit.EventBus
import meteordevelopment.orbit.IEventBus
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.network.chat.Component
import why.nully.cry.client.appkit.spotlight.SpotlightUtilities
import why.nully.cry.client.core.config.SettingsConfig
import org.slf4j.LoggerFactory
import why.nully.cry.client.core.bindings.FunctionBindings
import why.nully.cry.client.core.events.EventTick
import why.nully.cry.client.core.functions.FunctionRegistry
import why.nully.cry.client.appkit.windows.ClickGuiPreview

enum class Aperture {
 instance;

 val eventBus: IEventBus=EventBus().apply {
  registerLambdaFactory("why.nully.cry.client.") { _,type ->
   MethodHandles.privateLookupIn(type,MethodHandles.lookup())
  }
 }
 val functions=FunctionRegistry(eventBus)
 val bindings=FunctionBindings()
 private val timerToast=SystemToast.SystemToastId(5000L)
 private val config by lazy { SettingsConfig(FabricLoader.getInstance().configDir.resolve("aperture")) }
 @Volatile private var started=false
 val initialized:Boolean get()=started

 fun registerBindings() {
  functions.initialize()
  bindings.register(functions.all)
 }

 @Synchronized fun initialize() {
  if (started) return
  functions.initialize()
  config.load(functions.all)
  started=true
  LoggerFactory.getLogger("Aperture").info("Aperture initialized")
 }

 fun saveSettings():Boolean=started && config.save(functions.all)

 fun tick() {
  if (!started) return
  bindings.tick()
  SpotlightUtilities.tick()?.let {
   SystemToast.addOrUpdate(Minecraft.getInstance().gui.toastManager(),timerToast,Component.translatable("aperture.gui.spotlight.timer"),Component.translatable("aperture.gui.spotlight.timerFinished"))
  }
  eventBus.post(EventTick)
  ClickGuiPreview.tick(this)
 }
}
