package why.nully.cry.client.appkit.activity

import meteordevelopment.orbit.EventHandler
import meteordevelopment.orbit.EventPriority
import meteordevelopment.orbit.IEventBus
import net.minecraft.network.chat.Component
import why.nully.cry.client.appkit.activity.media.MediaTrack
import why.nully.cry.client.appkit.activity.media.MediaArtwork
import why.nully.cry.client.appkit.spotlight.SpotlightUtilities
import why.nully.cry.client.appkit.spotlight.SpotlightUtilityModel
import why.nully.cry.client.core.events.ModuleToggled
import java.util.Locale

enum class IslandKind { timer,stopwatch,module,music,screenshot }

data class IslandActivity(
 val id:String,
 val kind:IslandKind,
 val title:String,
 val detail:String,
 val value:String,
 val progress:Float?,
 val active:Boolean,
 val media:MediaTrack?=null,
 val thumbnail:MediaArtwork?=null
)

object IslandActivities {
 private val model=IslandActivityModel(SpotlightUtilities::activitySnapshot)
 private var installedOn:IEventBus?=null

 @Synchronized internal fun install(bus:IEventBus) {
  if (installedOn===bus) return
  check(installedOn==null) { "Island activity listener already installed" }
  bus.subscribe(this)
  installedOn=bus
 }

 fun snapshot(russian:Boolean=false,now:Long=System.nanoTime()):List<IslandActivity> = model.snapshot(russian,now)

 @EventHandler(priority=EventPriority.HIGHEST)
 private fun moduleChanged(event:ModuleToggled) {
  model.moduleChanged(event.id,event.name,event.enabled,event.atNanos)
 }
}

internal class IslandActivityModel(private val utilities:(Long)->SpotlightUtilityModel.ActivitySnapshot) {
 private data class ModuleChange(val id:String,val name:String,val enabled:Boolean,val time:Long)
 private var module:ModuleChange?=null

 @Synchronized fun moduleChanged(id:String,name:String,enabled:Boolean,now:Long) {
  if (id in excluded || id.isBlank() || name.isBlank()) return
  if (module?.let { now-it.time<0L }==true) return
  module=ModuleChange(id,name,enabled,now)
 }

 fun snapshot(russian:Boolean,now:Long):List<IslandActivity> {
  val state=utilities(now)
  val result=ArrayList<IslandActivity>(4)
  val timerTitle=if (russian) "Таймер" else "Timer"
  val watchTitle=if (russian) "Секундомер" else "Stopwatch"
  val completed=state.finishedAt?.let { now-it in 0L until finishedLifetime }==true
  if (completed) result+=IslandActivity("timer",IslandKind.timer,timerTitle,
   if (russian) "Время вышло" else "Time’s up","00:00",1f,false)
  val change=latestModule(now)
  if (change!=null) {
   val title=Component.translatableWithFallback("key.aperture."+change.id,change.name).string
   val value=if (change.enabled) if (russian) "Вкл." else "On" else if (russian) "Выкл." else "Off"
   val detail=if (change.enabled) if (russian) "Модуль включён" else "Module enabled" else if (russian) "Модуль выключен" else "Module disabled"
   result+=IslandActivity("module:"+change.id,IslandKind.module,title,detail,value,null,change.enabled)
  }
  if (!completed) state.remaining?.let { remaining ->
   val progress=if (state.duration>0L) (1.0-remaining.toDouble()/state.duration).coerceIn(0.0,1.0).toFloat() else 0f
   result+=IslandActivity("timer",IslandKind.timer,timerTitle,
    if (russian) "Обратный отсчёт" else "Countdown",format(remaining,true),progress,true)
  }
  state.stopwatch?.let { elapsed ->
   val detail=if (state.stopwatchRunning) if (russian) "Идёт отсчёт" else "Running" else if (russian) "Приостановлен" else "Paused"
   result+=IslandActivity("stopwatch",IslandKind.stopwatch,watchTitle,detail,format(elapsed,false),null,state.stopwatchRunning)
  }
  return result
 }

 @Synchronized private fun latestModule(now:Long):ModuleChange? {
  val current=module ?: return null
  val age=now-current.time
  if (age<0L) return null
  if (age>=moduleLifetime) { module=null;return null }
  return current
 }

 private fun format(value:Long,roundUp:Boolean):String {
  val total=(value/nanos).coerceAtLeast(0L)+if (roundUp && value>0L && value%nanos!=0L) 1L else 0L
  val h=total/3600
  val m=total/60%60
  val s=total%60
  return if (h>0) String.format(Locale.ROOT,"%d:%02d:%02d",h,m,s) else String.format(Locale.ROOT,"%02d:%02d",m,s)
 }

 companion object {
  private const val nanos=1_000_000_000L
  private const val finishedLifetime=5L*nanos
  private const val moduleLifetime=2_800_000_000L
  private val excluded=setOf("clickgui","click_gui","dynamic_island","dynamicisland")
 }
}
