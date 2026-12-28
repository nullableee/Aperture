package why.nully.cry.client.appkit.spotlight

import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.E
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.sqrt

enum class SpotlightMode { search,modules,settings,actions,history }

object SpotlightUtilities {
 data class Entry(val id:String,val title:String,val detail:String,val icon:String,val value:String?=null)

 private val model=SpotlightUtilityModel()
 fun entries(mode:SpotlightMode,query:String,russian:Boolean=false)=model.entries(mode,query).let { values ->
  if (russian) values.map(::localized) else values
 }
 fun entries(mode:SpotlightMode,query:String,russian:Boolean,viewOption:SpotlightViewOption)=entries(mode,query,russian).let {
  if (mode==SpotlightMode.history && viewOption==SpotlightViewOption.oldest) it.asReversed() else it
 }
 fun execute(id:String,query:String,russian:Boolean=false)=model.execute(id,query)?.let {
  if (russian) localFeedback(it) else it
 }
 fun remember(query:String)=model.remember(query)
 fun historyQuery(id:String)=model.historyQuery(id)
 fun tick()=model.tick()
 internal fun activitySnapshot(now:Long)=model.activitySnapshot(now)

 private fun localized(entry:Entry):Entry {
  val title=when (entry.title) {
   "Start Timer" -> "Запустить таймер"
   "Restart Timer" -> "Перезапустить таймер"
   "Cancel Timer" -> "Отменить таймер"
   "Clear Timer" -> "Очистить таймер"
   "Start Stopwatch" -> "Запустить секундомер"
   "Pause Stopwatch" -> "Приостановить секундомер"
   "Resume Stopwatch" -> "Продолжить секундомер"
   "Reset Stopwatch" -> "Сбросить секундомер"
   "Local Time" -> "Местное время"
   "Calculator" -> "Калькулятор"
   "Invalid Expression" -> "Некорректное выражение"
   "Unit Conversion" -> "Конвертер единиц"
   else -> entry.title
  }
  val detail=when (entry.detail) {
   "Recent search" -> "Недавний поиск"
   "Use a duration, e.g. timer 5m" -> "Укажи длительность, например: таймер 5мин"
   "Restart countdown · tm" -> "Начать отсчёт заново · tm"
   "Start countdown · tm" -> "Начать обратный отсчёт · tm"
   "Countdown running" -> "Идёт обратный отсчёт"
   "Stop countdown" -> "Остановить обратный отсчёт"
   "Measure elapsed time · sw" -> "Измерить прошедшее время · sw"
   "Clear elapsed time" -> "Обнулить прошедшее время"
   "Type an expression, e.g. 2*(3+4)" -> "Введи выражение, например: 2*(3+4)"
   "Try 10 km to mi or 20 C to F" -> "Например: 10 km to mi или 20 C to F"
   else -> entry.detail
  }
  return entry.copy(title=if (entry.id.startsWith("history:")) entry.title else title,detail=detail,value=if (entry.value=="Finished") "Готово" else entry.value)
 }

 private fun localFeedback(message:String):String=when {
  message.startsWith("Timer started · ") -> "Таймер запущен · "+message.substringAfter(" · ")
  message.startsWith("Stopwatch paused · ") -> "Секундомер приостановлен · "+message.substringAfter(" · ")
  else -> when (message) {
   "Invalid timer duration" -> "Некорректная длительность таймера"
   "Timer cleared" -> "Таймер сброшен"
   "Stopwatch running" -> "Секундомер запущен"
   "Stopwatch reset" -> "Секундомер сброшен"
   "Invalid expression" -> "Некорректное выражение"
   "Type an expression" -> "Введи выражение"
   "Type a conversion, e.g. 10 km to mi" -> "Введи перевод единиц, например: 10 km to mi"
   else -> message
  }
 }
}

internal class SpotlightUtilityModel(
 private val nanoTime:()->Long=System::nanoTime,
 private val localTime:()->LocalDateTime=LocalDateTime::now
) {
 private data class HistoryItem(val id:String,val query:String)
 private val history=ArrayDeque<HistoryItem>()
 private var historyId=0L
 private var timerStart:Long?=null
 private var timerDuration=0L
 private var timerNotified=false
 private var timerFinishedAt:Long?=null
 private var stopwatchStart:Long?=null
 private var stopwatchElapsed=0L

 @Synchronized fun remember(query:String) {
  val q=query.trim()
  if (q.isEmpty() || q.length>256) return
  history.removeAll { it.query.equals(q,true) }
  history.addFirst(HistoryItem("history:"+ ++historyId,q))
  while (history.size>40) history.removeLast()
 }

 @Synchronized fun historyQuery(id:String)=history.firstOrNull { it.id==id }?.query

 internal data class ActivitySnapshot(
  val remaining:Long?,
  val duration:Long,
  val finishedAt:Long?,
  val stopwatch:Long?,
  val stopwatchRunning:Boolean
 )

 @Synchronized fun activitySnapshot(now:Long):ActivitySnapshot {
  val remaining=timerRemaining(now)
  val elapsed=stopwatchValue(now)
  return ActivitySnapshot(remaining.takeIf { timerStart!=null && it>0L },timerDuration,timerFinishedAt,
   elapsed.takeIf { stopwatchStart!=null || it>0L },stopwatchStart!=null)
 }

 @Synchronized fun tick():String? {
  val now=nanoTime()
  if (timerStart!=null && timerRemaining(now)==0L && !timerNotified) {
   timerNotified=true
   timerFinishedAt=now
   return "Timer finished"
  }
  return null
 }

 @Synchronized fun entries(mode:SpotlightMode,query:String):List<SpotlightUtilities.Entry> {
  if (mode==SpotlightMode.history) return history.filter { it.query.contains(query.trim(),true) }
   .map { entry(it.id,it.query,"Recent search","history") }
  if (mode!=SpotlightMode.search && mode!=SpotlightMode.actions) return emptyList()
  val q=query.trim()
  if (mode==SpotlightMode.search && q.isEmpty()) return emptyList()
  val s=q.lowercase(Locale.ROOT)
  val result=ArrayList<SpotlightUtilities.Entry>()
  val now=nanoTime()
  val all=q.isEmpty()
  val timer=timerQuery(q)
  val cancelTimer=s in setOf("cancel timer","stop timer","clear timer","timer cancel","timer stop","отменить таймер","сбросить таймер","таймер отмена")
  if (timer!=null || all || cancelTimer || matches(s,"timer","tm","таймер","countdown","cancel timer","start timer","clear timer")) {
   val duration=timer?.takeIf(String::isNotBlank)?.let(::durationNanos) ?: if (timer.isNullOrBlank()) defaultDuration else null
   val remaining=timerRemaining(now)
   val running=timerStart!=null && remaining>0L
   val d=when {
    duration==null -> "Use a duration, e.g. timer 5m"
    running && timer.isNullOrBlank() -> "Restart countdown · tm"
    else -> "Start countdown · tm"
   }
   val start=entry("timer.start",if (running && timer.isNullOrBlank()) "Restart Timer" else "Start Timer",d,"timer",duration?.let { formatDuration(it,true) })
   val cancel=entry("timer.cancel",if (running) "Cancel Timer" else "Clear Timer",if (running) "Countdown running" else "Stop countdown","timer",if (running) formatDuration(remaining,true) else if (timerStart!=null) "Finished" else null)
   when {
    cancelTimer -> result+=cancel
    timerStart!=null && timer.isNullOrBlank() -> { result+=cancel;result+=start }
    else -> {
     result+=start
     if (timerStart!=null) result+=cancel
    }
   }
  }
  val resetWatch=s in setOf("reset stopwatch","stopwatch reset","сбросить секундомер")
  val startWatch=s in setOf("start stopwatch","stopwatch start","запустить секундомер")
  val pauseWatch=s in setOf("pause stopwatch","stopwatch pause","stop stopwatch","stopwatch stop","приостановить секундомер")
  if (all || resetWatch || startWatch || pauseWatch || matches(s,"stopwatch","sw","секундомер","stop watch","reset stopwatch","pause stopwatch","start stopwatch")) {
   val running=stopwatchStart!=null
   val toggle=entry("stopwatch.toggle",if (running) "Pause Stopwatch" else if (stopwatchElapsed>0L) "Resume Stopwatch" else "Start Stopwatch",
    "Measure elapsed time · sw","stopwatch",formatDuration(stopwatchValue(now),false))
   val reset=entry("stopwatch.reset","Reset Stopwatch","Clear elapsed time","stopwatch")
   when {
    resetWatch -> result+=reset
    startWatch -> result+=toggle.copy(id="stopwatch.start",title=if (stopwatchElapsed>0L) "Resume Stopwatch" else "Start Stopwatch")
    pauseWatch -> result+=toggle.copy(id="stopwatch.pause",title="Pause Stopwatch")
    else -> { result+=toggle;if (running || stopwatchElapsed>0L) result+=reset }
   }
  }
  if (all || matches(s,"clock","time","date","now","время","дата","часы")) {
   val time=localTime()
   result+=entry("clock","Local Time",time.format(dateFormat),"clock",time.format(clockFormat))
  }
  val equation=equation(q)
  if (equation!=null) {
   val value=Calculator.evaluate(equation)
   result.add(0,entry("calculator",if (value!=null) "Calculator" else "Invalid Expression",equation,"calculator",value?.let(::formatNumber)))
  } else if (all || matches(s,"calculate","calculator","calc","калькулятор")) {
   result+=entry("calculator","Calculator","Type an expression, e.g. 2*(3+4)","calculator")
  }
  val conversion=Conversions.evaluate(q)
  if (conversion!=null) result.add(0,entry("conversion","Unit Conversion",q,"convert",conversion))
  else if (all || matches(s,"convert","conversion","единицы","конвертер")) {
   result+=entry("conversion","Unit Conversion","Try 10 km to mi or 20 C to F","convert")
  }
  return result
 }

 @Synchronized fun execute(id:String,query:String):String? {
  val q=query.trim()
  val now=nanoTime()
  val message=when (id) {
   "timer.start" -> {
    val input=timerQuery(q)
    val d=if (input.isNullOrBlank()) defaultDuration else durationNanos(input)
    if (d==null) "Invalid timer duration"
    else { timerStart=now;timerDuration=d;timerNotified=false;timerFinishedAt=null;"Timer started · "+formatDuration(d,true) }
   }
   "timer.cancel" -> {
    timerStart=null;timerDuration=0L;timerNotified=false;timerFinishedAt=null
    "Timer cleared"
   }
   "stopwatch.toggle","stopwatch.start","stopwatch.pause" -> {
    val start=if (id=="stopwatch.toggle") stopwatchStart==null else id=="stopwatch.start"
    if (start) {
     if (stopwatchStart==null) stopwatchStart=now
     "Stopwatch running"
    } else {
     stopwatchElapsed=stopwatchValue(now)
     stopwatchStart=null
     "Stopwatch paused · "+formatDuration(stopwatchElapsed,false)
    }
   }
   "stopwatch.reset" -> {
    stopwatchElapsed=0L
    stopwatchStart=null
    "Stopwatch reset"
   }
   "clock" -> localTime().format(clockFormat)
   "calculator" -> equation(q)?.let { Calculator.evaluate(it)?.let(::formatNumber) ?: "Invalid expression" } ?: "Type an expression"
   "conversion" -> Conversions.evaluate(q) ?: "Type a conversion, e.g. 10 km to mi"
   else -> return historyQuery(id)
  }
  val canonical=when (id) {
   "timer.start" -> "timer"
   "timer.cancel" -> "cancel timer"
   "stopwatch.toggle" -> "stopwatch"
   "stopwatch.start" -> "start stopwatch"
   "stopwatch.pause" -> "pause stopwatch"
   "stopwatch.reset" -> "reset stopwatch"
   "calculator" -> "calc"
   "conversion" -> "convert"
   else -> id
  }
  remember(q.ifBlank { canonical })
  return message
 }

 private fun timerRemaining(now:Long)=timerStart?.let { (timerDuration-(now-it).coerceAtLeast(0L)).coerceAtLeast(0L) } ?: 0L
 private fun stopwatchValue(now:Long)=stopwatchElapsed+(stopwatchStart?.let { (now-it).coerceAtLeast(0L) } ?: 0L)
 private fun timerQuery(q:String):String?=timerPrefix.matchEntire(q)?.groupValues?.get(1)?.trim()
 private fun matches(query:String,vararg options:String)=query.isNotBlank() && options.any { it.startsWith(query) || query==it }
 private fun entry(id:String,title:String,detail:String,icon:String,value:String?=null)=SpotlightUtilities.Entry(id,title,detail,icon,value)

 companion object {
  private const val nanos=1_000_000_000L
  private const val defaultDuration=300L*nanos
  private const val maxDuration=7*24*60*60L*nanos
  private val clockFormat=DateTimeFormatter.ofPattern("HH:mm:ss")
  private val dateFormat=DateTimeFormatter.ofPattern("EEE, d MMM yyyy",Locale.ROOT)
  private val timerPrefix=Regex("^(?:(?:start\\s+)?timer|tm|таймер)(?=\\s|$)\\s*(.*)$",RegexOption.IGNORE_CASE)
  private val durationToken=Regex("(\\d+(?:[.,]\\d+)?)\\s*(hours?|hrs?|h|час(?:а|ов)?|ч|minutes?|mins?|m|мин(?:ут(?:а|ы)?)?|seconds?|secs?|s|сек(?:унд(?:а|ы)?)?|с)",RegexOption.IGNORE_CASE)
  private val colonDuration=Regex("\\d{1,5}:\\d{1,2}(?::\\d{1,2})?")
  private val numberDuration=Regex("\\d+(?:[.,]\\d+)?")

  internal fun durationNanos(input:String):Long? {
   val q=input.trim().lowercase(Locale.ROOT)
   if (q.isEmpty() || q.length>80) return null
   val seconds=when {
    colonDuration.matches(q) -> {
     val parts=q.split(':').map { it.toLong() }
     if (parts.drop(1).any { it>=60L }) return null
     parts.fold(0L) { total,value->total*60+value }.toDouble()
    }
    numberDuration.matches(q) -> q.replace(',','.').toDoubleOrNull()?.times(60) ?: return null
    else -> {
     var end=0
     var total=0.0
     val seen=HashSet<Long>()
     for (match in durationToken.findAll(q)) {
      if (q.substring(end,match.range.first).isNotBlank()) return null
      val amount=match.groupValues[1].replace(',','.').toDoubleOrNull() ?: return null
      val unit=match.groupValues[2].lowercase(Locale.ROOT)
      val mult=when {
       unit.startsWith('h') || unit.startsWith('ч') -> 3600L
       unit.startsWith('m') || unit.startsWith("мин") -> 60L
       else -> 1L
      }
      if (!seen.add(mult)) return null
      total+=amount*mult
      end=match.range.last+1
     }
     if (q.substring(end).isNotBlank() || end==0) return null
     total
    }
   }
   val ns=seconds*nanos
   if (!ns.isFinite() || ns<1_000_000.0 || ns>maxDuration.toDouble()) return null
   return ns.toLong()
  }

  private fun formatDuration(value:Long,roundUp:Boolean):String {
   val seconds=if (roundUp) ceil(value.toDouble()/nanos).toLong() else value/nanos
   val h=seconds/3600
   val m=(seconds/60)%60
   val s=seconds%60
   return if (h>0) String.format(Locale.ROOT,"%d:%02d:%02d",h,m,s) else String.format(Locale.ROOT,"%02d:%02d",m,s)
  }

  private fun equation(query:String):String? {
   if (query.length>128 || query.isBlank()) return null
   val pref=Regex("^(?:=|calc(?:ulator|ulate)?(?=\\s|$)|калькулятор(?=\\s|$))\\s*(.+)$",RegexOption.IGNORE_CASE).matchEntire(query)
   if (pref!=null) return pref.groupValues[1]
   val math=query.replace(Regex("sqrt|pi|e",RegexOption.IGNORE_CASE),"")
   if (query.any(Char::isDigit) && math.matches(Regex("[\\d\\s.+,*/^%()−×÷\\-]+"))) return query
   if (query.startsWith("sqrt(",true)) return query
   return null
  }

  internal fun formatNumber(value:Double):String {
   if (value==0.0) return "0"
   val number=BigDecimal.valueOf(value).round(java.math.MathContext(12)).stripTrailingZeros()
   return if (kotlin.math.abs(value)>=1e12 || kotlin.math.abs(value)<1e-6) number.toString() else number.toPlainString()
  }
 }
}

internal object Calculator {
 fun evaluate(input:String):Double? {
  if (input.length>128 || input.isBlank()) return null
  return try {
   Parser(input.lowercase(Locale.ROOT).replace('−','-').replace('×','*').replace('÷','/').replace(',','.')).parse()
  } catch (_:IllegalArgumentException) { null }
 }

 private class Parser(private val s:String) {
  private var pos=0
  private var depth=0
  fun parse():Double {
   val n=expression()
   space()
   require(pos==s.length)
   return number(n)
  }
  private fun space() { while (pos<s.length && s[pos].isWhitespace()) pos++ }
  private fun take(c:Char):Boolean {
   space()
   if (pos>=s.length || s[pos]!=c) return false
   pos++
   return true
  }
  private fun number(n:Double):Double { require(n.isFinite());return n }
  private fun expression():Double {
   var n=term()
   while (true) n=when {
    take('+') -> number(n+term())
    take('-') -> number(n-term())
    else -> return n
   }
  }
  private fun term():Double {
   var n=unary()
   while (true) n=when {
    take('*') -> number(n*unary())
    take('/') -> number(n/unary())
    else -> return n
   }
  }
  private fun unary():Double {
   require(++depth<=32)
   val result=when {
    take('+') -> unary()
    take('-') -> -unary()
    else -> power()
   }
   depth--
   return result
  }
  private fun power():Double {
   var n=primary()
   while (take('%')) n/=100
   if (take('^')) {
    val exp=unary()
    require(kotlin.math.abs(exp)<=1000)
    n=number(n.pow(exp))
   }
   return n
  }
  private fun primary():Double {
   if (take('(')) {
    val n=expression()
    require(take(')'))
    return n
   }
   space()
   if (s.startsWith("sqrt",pos)) {
    pos+=4
    require(take('('))
    val n=number(sqrt(expression()))
    require(take(')'))
    return n
   }
   if (s.startsWith("pi",pos)) { pos+=2;return PI }
   if (s.startsWith("e",pos)) { pos++;return E }
   val begin=pos
   while (pos<s.length && (s[pos].isDigit() || s[pos]=='.')) pos++
   require(pos>begin)
   if (pos<s.length && s[pos]=='e') {
    pos++
    if (pos<s.length && (s[pos]=='+' || s[pos]=='-')) pos++
    val exponent=pos
    while (pos<s.length && s[pos].isDigit()) pos++
    require(pos>exponent)
   }
   return number(s.substring(begin,pos).toDoubleOrNull() ?: throw IllegalArgumentException())
  }
 }
}

internal object Conversions {
 private data class UnitSpec(val dimension:String,val factor:Double,val symbol:String)
 private val units=HashMap<String,UnitSpec>().apply {
  fun unit(d:String,f:Double,symbol:String,vararg names:String) {
   val spec=UnitSpec(d,f,symbol)
   names.forEach { put(it,spec) }
  }
  unit("length",.001,"mm","mm","мм")
  unit("length",.01,"cm","cm","см")
  unit("length",1.0,"m","m","meter","meters","м")
  unit("length",1000.0,"km","km","км")
  unit("length",.0254,"in","in","inch","inches")
  unit("length",.3048,"ft","ft","foot","feet")
  unit("length",.9144,"yd","yd","yard","yards")
  unit("length",1609.344,"mi","mi","mile","miles")
  unit("mass",.001,"g","g","gram","grams","г")
  unit("mass",1.0,"kg","kg","кг")
  unit("mass",.45359237,"lb","lb","lbs","pound","pounds")
  unit("mass",.028349523125,"oz","oz")
  unit("time",.001,"ms","ms","мс")
  unit("time",1.0,"s","s","sec","seconds","с")
  unit("time",60.0,"min","min","mins","minutes","мин")
  unit("time",3600.0,"h","h","hr","hours","ч")
  unit("time",86400.0,"day","d","day","days","д")
  unit("storage",1.0,"B","b","byte","bytes")
  unit("storage",1000.0,"kB","kb")
  unit("storage",1e6,"MB","mb")
  unit("storage",1e9,"GB","gb")
  unit("storage",1e12,"TB","tb")
  unit("storage",1024.0,"KiB","kib")
  unit("storage",1048576.0,"MiB","mib")
  unit("storage",1073741824.0,"GiB","gib")
  unit("storage",1099511627776.0,"TiB","tib")
 }
 private val pattern=Regex("^(?:(?:convert|конвертер)\\s+)?([+-]?\\d+(?:[.,]\\d+)?)\\s*([\\p{L}°]+)\\s*(?:to|in|в|->|=)\\s*([\\p{L}°]+)$",RegexOption.IGNORE_CASE)

 fun evaluate(query:String):String? {
  if (query.length>128) return null
  val match=pattern.matchEntire(query.trim()) ?: return null
  val value=match.groupValues[1].replace(',','.').toDoubleOrNull() ?: return null
  if (!value.isFinite()) return null
  val from=match.groupValues[2].lowercase(Locale.ROOT)
  val to=match.groupValues[3].lowercase(Locale.ROOT)
  val tempFrom=temperature(from)
  val tempTo=temperature(to)
  val output=if (tempFrom!=null && tempTo!=null) {
   val c=when (tempFrom) { "F" -> (value-32)*5/9;"K" -> value-273.15;else -> value }
   if (c< -273.15-1e-9) return null
   val result=when (tempTo) { "F" -> c*9/5+32;"K" -> c+273.15;else -> c }
   result to if (tempTo=="K") "K" else "°"+tempTo
  } else {
   val a=units[from] ?: return null
   val b=units[to] ?: return null
   if (a.dimension!=b.dimension) return null
   value*a.factor/b.factor to b.symbol
  }
  return output.first.takeIf(Double::isFinite)?.let { SpotlightUtilityModel.formatNumber(it)+" "+output.second }
 }

 private fun temperature(unit:String)=when (if (unit=="°с") "c" else unit.removePrefix("°")) {
  "c","celsius","ц" -> "C"
  "f","fahrenheit","ф" -> "F"
  "k","kelvin" -> "K"
  else -> null
 }
}
