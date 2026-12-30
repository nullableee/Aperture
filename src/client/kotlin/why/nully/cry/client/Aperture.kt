package why.nully.cry.client

import why.nully.cry.client.graphics.rendering.world.WorldRenderer
import why.nully.cry.client.graphics.rendering.world.SpatialControlInput
import java.lang.invoke.MethodHandles
import meteordevelopment.orbit.EventBus
import meteordevelopment.orbit.IEventBus
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.loader.api.FabricLoader
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.network.chat.Component
import why.nully.cry.client.appkit.activity.IslandActivities
import why.nully.cry.client.appkit.spotlight.SpotlightUtilities
import why.nully.cry.client.appkit.spotlight.QuickKeysStore
import why.nully.cry.client.core.config.SettingsConfig
import why.nully.cry.client.core.config.AppearanceStore
import org.slf4j.LoggerFactory
import why.nully.cry.client.core.bindings.FunctionBindings
import why.nully.cry.client.core.events.EventTick
import why.nully.cry.client.core.functions.FunctionRegistry
import why.nully.cry.client.core.functions.ui.DynamicIsland
import why.nully.cry.client.appkit.windows.ClickGuiPreview
import why.nully.cry.client.appkit.windows.IslandPreview
import why.nully.cry.client.appkit.windows.SetupAssistantScreen
import why.nully.cry.client.appkit.windows.LockScreen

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
 internal val quickKeys by lazy { QuickKeysStore(FabricLoader.getInstance().configDir.resolve("aperture")) }
 @Volatile private var started=false
 val initialized:Boolean get()=started

 fun registerBindings() {
  functions.initialize()
  bindings.register(functions.all)
 }

 @Synchronized fun initialize() {
  if (started) return
  IslandActivities.install(eventBus)
  functions.initialize()
  config.load(functions.all)
  AppearanceStore.load()
  ClientLifecycleEvents.CLIENT_STOPPING.register { AppearanceStore.close() }
  WorldRenderer.install(eventBus)
  SpatialControlInput.install()
  ScreenEvents.BEFORE_INIT.register { _,screen,_,_ ->
   if (screen is ChatScreen) ScreenMouseEvents.allowMouseClick(screen).register { current,event ->
    !event.isLeftMouse || functions[DynamicIsland::class.java]?.click(current,event.x().toFloat(),event.y().toFloat())!=true
   }
  }
  started=true
  LoggerFactory.getLogger("Aperture").info("Aperture initialized")
 }

 fun saveSettings():Boolean=started && config.save(functions.all)

 fun tick() {
  if (!started) return
  AppearanceStore.poll()
  val client=Minecraft.getInstance()
  if (client.isGameLoadFinished() && client.gui.overlay()==null && client.level==null) {
   val title=client.gui.screen() as? TitleScreen
   if (title!=null) {
    if (!AppearanceStore.configured) client.gui.setScreen(SetupAssistantScreen(title))
    else LockScreen.create(client,title)?.let(client.gui::setScreen)
   }
  }
  bindings.tick()
  SpotlightUtilities.tick()?.let {
   if (functions[DynamicIsland::class.java]?.presentsTimer()!=true) SystemToast.addOrUpdate(Minecraft.getInstance().gui.toastManager(),timerToast,Component.translatable("aperture.gui.spotlight.timer"),Component.translatable("aperture.gui.spotlight.timerFinished"))
  }
  eventBus.post(EventTick)
  ClickGuiPreview.tick(this)
  IslandPreview.tick(this)
 }
}
