package why.nully.cry.client.core.functions.ui

import com.mojang.blaze3d.platform.InputConstants
import meteordevelopment.orbit.EventHandler
import meteordevelopment.orbit.EventPriority
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.Screen
import why.nully.cry.client.Aperture
import why.nully.cry.client.appkit.activity.IslandActivities
import why.nully.cry.client.appkit.activity.IslandActivity
import why.nully.cry.client.appkit.activity.IslandKind
import why.nully.cry.client.appkit.activity.ScreenshotPreview
import why.nully.cry.client.appkit.activity.media.NowPlaying
import why.nully.cry.client.appkit.views.DynamicIslandView
import why.nully.cry.client.appkit.windows.ClickGuiScreen
import why.nully.cry.client.appkit.windows.IslandPreview
import why.nully.cry.client.core.events.EventRender2D
import why.nully.cry.client.core.events.EventTick
import why.nully.cry.client.core.functions.Category
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.settings.BooleanSetting
import why.nully.cry.client.core.settings.ChoiceOption
import why.nully.cry.client.core.settings.ExternalChoiceSetting
import why.nully.cry.client.core.settings.ExternalFloatSetting
import why.nully.cry.client.core.config.BlurPreference
import why.nully.cry.client.core.config.AppearancePreference
import why.nully.cry.client.core.config.AppearanceStore
import why.nully.cry.client.core.config.GlassPreference

class DynamicIsland:Function("Dynamic Island",Category.hud,"Live activities in a compact animated island",defaultKey=InputConstants.KEY_F7) {
 private val appearance=setting(ExternalChoiceSetting("appearance","Appearance (all Aperture UI)","system",
  listOf(ChoiceOption("system","System"),ChoiceOption("dark","Dark"),ChoiceOption("light","Light")),
  "Follow the desktop appearance or override it throughout Aperture",
  { AppearanceStore.preference.name },{ AppearanceStore.choose(AppearancePreference.valueOf(it)) }))
 private val glass=setting(ExternalChoiceSetting("glass","Glass material","liquid",
  listOf(ChoiceOption("frosted","Frosted Glass"),ChoiceOption("liquid","Liquid Glass")),
  "Choose between matte blur and refractive Liquid Glass",
  { AppearanceStore.glassPreference.name },{ AppearanceStore.chooseGlass(GlassPreference.valueOf(it)) }))
 private val blur=setting(ExternalFloatSetting("blur","Glass blur multiplier",BlurPreference.DEFAULT,BlurPreference.MIN,BlurPreference.MAX,BlurPreference.STEP,
  "Adjust the blur shared by Frosted Glass and Liquid Glass",
  { AppearanceStore.blurMultiplier },{ AppearanceStore.chooseBlur(it) }))
 private val idle=setting(BooleanSetting("idle","Show idle capsule",true,"Keep a minimal island visible when no activities are running"))
 private val timers=setting(BooleanSetting("timers","Timers",true,"Show Spotlight countdown and completion"))
 private val stopwatch=setting(BooleanSetting("stopwatch","Stopwatch",true,"Show elapsed time from Spotlight"))
 private val notifications=setting(BooleanSetting("notifications","Module notifications",true,"Show recent module toggles"))
 private val screenshots=setting(BooleanSetting("screenshots","Screenshot preview",true,"Briefly show the saved screenshot in the island"))
 private val expandAlerts=setting(BooleanSetting("expandAlerts","Expand timer alerts",true,"Expand the island when a timer completes")) { timers.value }
 private val music=setting(BooleanSetting("music","Now Playing",true,"Show the current track from a supported local media player"))
 private val onlineLyrics=setting(BooleanSetting("onlineLyrics","Online lyrics (LRCLIB)",false,"Send track title, artist, album and duration to LRCLIB for synchronized lyrics")) { music.value }
 private val view=DynamicIslandView()
 @Volatile private var activities:List<IslandActivity> = emptyList()
 private var pinnedScreen:Screen?=null
 private var lastScreen:Screen?=null
 private var paintedScreen:Screen?=null
 private var painted=false
 private var mediaStarted=false

 override fun onEnable() { refresh() }
 override fun onDisable() {
  ScreenshotPreview.clear()
  if (mediaStarted) NowPlaying.stop()
  mediaStarted=false;activities=emptyList();pinnedScreen=null;lastScreen=null;paintedScreen=null;painted=false;view.reset()
 }

 private fun refresh() {
  val client=Minecraft.getInstance()
  val russian=client.languageManager.selected=="ru_ru"
  val poll=music.value && client.level!=null && !IslandPreview.active
  if (poll!=mediaStarted) {
   mediaStarted=poll
   if (poll) NowPlaying.start() else NowPlaying.stop()
  }
  if (poll) NowPlaying.onlineLyrics(onlineLyrics.value)
  val live=IslandActivities.snapshot(russian).filter {
   when (it.kind) {
    IslandKind.timer -> timers.value
    IslandKind.stopwatch -> stopwatch.value
    IslandKind.module -> notifications.value
    IslandKind.music -> music.value
    IslandKind.screenshot -> screenshots.value
   }
  }
  if (!wantsScreenshotPreview()) ScreenshotPreview.clear()
  val shot=ScreenshotPreview.current()?.let { image ->
   IslandActivity(image.id,IslandKind.screenshot,if (russian) "Снимок" else "Screenshot",
    if (russian) "Сохранён" else "Saved","",null,false,thumbnail=image)
  }
  val track=if (IslandPreview.active) IslandPreview.track() else if (poll) NowPlaying.snapshot() else null
  if (track==null) { activities=listOfNotNull(shot)+live;return }
  val result=ArrayList<IslandActivity>(live.size+2)
  if (shot!=null) result+=shot
  val alert=live.firstOrNull { it.kind==IslandKind.timer && !it.active }
  if (alert!=null) result+=alert
  result+=IslandActivity("music:"+track.id,IslandKind.music,track.title,track.artist,"",null,track.playing,track)
  for (item in live) if (item!==alert) result+=item
  activities=result
 }

 private fun visible(client:Minecraft):Boolean=client.level!=null && client.gui.overlay()==null && !client.gui.hud.isHidden &&
  when(val screen=client.gui.screen()) {
   null,is ChatScreen -> true
   is ClickGuiScreen -> screen.allowsIslandPresentation()
   else -> false
  }

 internal val screenshotPreviewEnabled get()=screenshots.value

 internal fun toggleScreenshotPreview() {
  val previous=screenshots.value
  screenshots.value=!previous
  if (!Aperture.instance.saveSettings()) screenshots.value=previous
 }

 internal fun wantsScreenshotPreview():Boolean=enabled && screenshots.value && !IslandPreview.active && visible(Minecraft.getInstance())

 internal fun presentsTimer():Boolean=enabled && timers.value && Minecraft.getInstance().let { visible(it) && it.gui.screen()==null }

 internal fun click(screen:Screen,x:Float,y:Float):Boolean {
  val client=Minecraft.getInstance()
  if (!enabled || !client.isWindowActive || client.mouseHandler.isMouseGrabbed || client.gui.screen()!==screen || !visible(client) || !painted || paintedScreen!==screen) return false
  if (screen is ClickGuiScreen && !screen.allowsIslandInteraction()) return false
  if (!view.contains(x,y)) { pinnedScreen=null;return false }
  if (activities.isEmpty()) return false
  if (view.click(x,y)) { pinnedScreen=screen;return true }
  pinnedScreen=if (pinnedScreen===screen) null else screen
  return true
 }

 @EventHandler private fun tick(event:EventTick) { refresh() }

 @EventHandler(priority=EventPriority.LOWEST) private fun render(event:EventRender2D) {
  val client=Minecraft.getInstance()
  val screen=client.gui.screen()
  if (lastScreen!==screen || !client.isWindowActive) { pinnedScreen=null;lastScreen=screen;painted=false }
  if (!visible(client)) { painted=false;pinnedScreen=null;return }
  val live=activities
  val media=live.firstOrNull { it.kind==IslandKind.music }
  val pinned=screen!=null && pinnedScreen===screen
  val shown=if (pinned && media!=null && live.firstOrNull()?.kind!=IslandKind.screenshot && live.firstOrNull()!==media) listOf(media)+live.filterNot { it===media } else live
  val window=client.window
  val hover=screen is ChatScreen && media==null && client.isWindowActive && !client.mouseHandler.isMouseGrabbed &&
   view.contains(client.mouseHandler.getScaledXPos(window).toFloat(),client.mouseHandler.getScaledYPos(window).toFloat())
  val expand=IslandPreview.expanded || client.isWindowActive && (screen==null && Aperture.instance.bindings.islandExpanded() || pinned || hover ||
   expandAlerts.value && live.any { it.kind==IslandKind.timer && !it.active })
  view.paint(event.canvas,shown,expand,idle.value)
  paintedScreen=screen;painted=true
 }
}
