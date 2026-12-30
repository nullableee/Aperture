package why.nully.cry.client.core.config

import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal data class AppearanceCommandResult(val exit:Int,val output:String)

internal class AppearanceCommand(private val timeoutMillis:Long=1500L) {
 private var closed=false
 private var running:Process?=null

 @Synchronized private fun start(args:List<String>):Process? {
  if (closed || running!=null) return null
  return try {
   ProcessBuilder(args).redirectErrorStream(true).apply { environment()["LC_ALL"]="C" }.start().also { running=it }
  } catch (_:Exception) { null }
 }

 fun run(args:List<String>):AppearanceCommandResult? {
  val process=start(args) ?: return null
  return try {
   process.outputStream.close()
   if (!process.waitFor(timeoutMillis,TimeUnit.MILLISECONDS)) return null
   val stream=process.inputStream
   val count=stream.available()
   if (count>4096) return null
   AppearanceCommandResult(process.exitValue(),String(stream.readNBytes(count),StandardCharsets.UTF_8))
  } catch (_:InterruptedException) {
   Thread.currentThread().interrupt();null
  } catch (_:Exception) { null } finally {
   if (process.isAlive) process.destroyForcibly()
   try { process.inputStream.close() } catch (_:Exception) {}
   try { process.errorStream.close() } catch (_:Exception) {}
   try { process.outputStream.close() } catch (_:Exception) {}
   synchronized(this) { if (running===process) running=null }
  }
 }

 @Synchronized fun close() {
  closed=true
  running?.takeIf { it.isAlive }?.destroyForcibly()
 }
}

internal class SystemAppearanceDetector(
 os:String,desktop:String,private val run:(List<String>)->AppearanceCommandResult?,private val stop:()->Unit={}
) {
 private val platform=os.lowercase(Locale.ROOT)
 private val session=desktop.lowercase(Locale.ROOT)

 fun detect():Appearance?=when {
  platform.startsWith("mac") || platform.startsWith("darwin") -> mac()
  platform.startsWith("windows") -> windows()
  platform.startsWith("linux") -> linux()
  else -> null
 }

 fun close() { stop() }

 private fun mac():Appearance? {
  val result=run(listOf("/usr/bin/defaults","read","-g","AppleInterfaceStyle")) ?: return null
  return when {
   result.exit==0 && result.output.trim()=="Dark" -> Appearance.dark
   result.exit==0 && result.output.trim()=="Light" -> Appearance.light
   result.exit!=0 && "AppleInterfaceStyle" in result.output && "does not exist" in result.output -> Appearance.light
   else -> null
  }
 }

 private fun windows():Appearance? {
  val result=run(listOf("reg.exe","query",
   "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize","/v","AppsUseLightTheme"))
  if (result?.exit!=0) return null
  val value=Regex("""(?im)^\s*AppsUseLightTheme\s+REG_DWORD\s+0x([0-9a-f]+)\s*$""")
   .find(result.output)?.groupValues?.get(1)?.toIntOrNull(16)
  return when (value) { 0 -> Appearance.dark;1 -> Appearance.light;else -> null }
 }

 private fun linux():Appearance? {
  val portal=run(listOf("gdbus","call","--session","--dest","org.freedesktop.portal.Desktop",
   "--object-path","/org/freedesktop/portal/desktop","--method","org.freedesktop.portal.Settings.Read",
   "org.freedesktop.appearance","color-scheme"))
  if (portal?.exit==0) {
   val value=Regex("""^\(\s*<{1,2}\s*uint32\s+(\d+)\s*>{1,2}\s*,\s*\)$""").matchEntire(portal.output.trim())?.groupValues?.get(1)
   if (value=="1") return Appearance.dark
   if (value=="2") return Appearance.light
  }
  if ("gnome" in session) {
   val value=run(listOf("gsettings","get","org.gnome.desktop.interface","color-scheme"))
   if (value?.exit==0) when (value.output.trim().removeSurrounding("'")) {
    "prefer-dark" -> return Appearance.dark
    "prefer-light","default" -> return Appearance.light
   }
  }
  if ("kde" in session || "plasma" in session) {
   for (program in listOf("kreadconfig6","kreadconfig5")) {
    val result=run(listOf(program,"--file","kdeglobals","--group","Colors:Window","--key","BackgroundNormal"))
    if (result?.exit!=0) continue
    val channels=result.output.trim().split(',').map { it.trim().toIntOrNull() }
    if (channels.size!=3 || channels.any { it==null || it !in 0..255 }) continue
    val (r,g,b)=channels.map { checkNotNull(it) }
    return if (.2126*r+.7152*g+.0722*b<128.0) Appearance.dark else Appearance.light
   }
  }
  return null
 }

 companion object {
  fun host():SystemAppearanceDetector {
   val command=AppearanceCommand()
   val desktop=listOfNotNull(System.getenv("XDG_CURRENT_DESKTOP"),System.getenv("DESKTOP_SESSION")).joinToString(":")
   return SystemAppearanceDetector(System.getProperty("os.name",""),desktop,command::run,command::close)
  }
 }
}

internal class SystemAppearanceMonitor(
 private val detect:()->Appearance?,private val intervalNanos:Long=4_000_000_000L,
 private val dispatch:(Runnable)->Unit={ Thread.ofVirtual().name("Aperture/SystemAppearance").start(it) }
) {
 @Volatile var last=Appearance.dark
  private set
 private val busy=AtomicBoolean()
 @Volatile private var closed=false
 private var next:Long?=null

 @Synchronized fun tick(active:Boolean,now:Long=System.nanoTime()) {
  if (closed || !active) { next=null;return }
  if (next?.let { now-it<0L }==true || !busy.compareAndSet(false,true)) return
  next=now+intervalNanos
  try {
   dispatch(Runnable {
    try { if (!closed) detect()?.let { if (!closed) last=it } } catch (_:Exception) {} finally { busy.set(false) }
   })
  } catch (_:Exception) { busy.set(false) }
 }

 @Synchronized fun close() { closed=true;next=null }
}
