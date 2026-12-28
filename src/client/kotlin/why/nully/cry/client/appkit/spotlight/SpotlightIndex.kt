package why.nully.cry.client.appkit.spotlight

import net.minecraft.network.chat.Component
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.settings.BooleanSetting
import why.nully.cry.client.core.settings.ChoiceSetting
import why.nully.cry.client.core.settings.ColorSetting
import why.nully.cry.client.core.settings.FloatSetting
import why.nully.cry.client.core.settings.Setting
import java.util.Locale

internal object SpotlightIndex {
 sealed interface Action {
  data class OpenSetting(val function:Function,val setting:Setting<*>):Action
  data class Toggle(val function:Function,val alias:String):Action
  data class Save(val alias:String,val function:Function):Action
  data class Remove(val alias:String):Action
  data class Fill(val query:String):Action
 }
 data class Hit(val entry:SpotlightUtilities.Entry,val action:Action)
 private data class Ranked(val hit:Hit,val rank:Int)
 private val whitespace=Regex("\\s+")
 private val assign=Regex("^([^\\s=]+)\\s*=\\s*(.*)$")
 private val remove=Regex("^(?:remove|delete)(?:\\s+(.*))?$",RegexOption.IGNORE_CASE)
 private fun norm(value:String)=value.trim().lowercase(Locale.ROOT)
 private fun title(fn:Function)=Component.translatableWithFallback("key.aperture."+fn.id,fn.name).string
 private fun local(fn:Function,setting:Setting<*>,suffix:String,fallback:String)=Component.translatableWithFallback("aperture.setting."+fn.id+"."+setting.id+suffix,fallback).string
 private fun tr(key:String,fallback:String,vararg args:Any)=Component.translatableWithFallback("aperture.gui.spotlight.index."+key,fallback,*args).string
 private fun moduleNames(fn:Function)=listOf(norm(fn.id),norm(fn.id.replace('_',' ')),norm(fn.name),norm(title(fn))).distinct()
 private fun value(fn:Function,setting:Setting<*>):String=when (setting) {
  is BooleanSetting -> Component.translatable(if (setting.value) "options.on" else "options.off").string
  is ChoiceSetting -> setting.options.firstOrNull { it.id==setting.value }?.let { local(fn,setting,".option."+it.id,it.label) } ?: setting.value
  is FloatSetting -> String.format(Locale.ROOT,"%.4f",setting.value).trimEnd('0').trimEnd('.')
  is ColorSetting -> String.format(Locale.ROOT,"#%08X",setting.value)
 }
 private fun key(fn:Function)=fn.id.length.toString()+":"+fn.id
 private fun hit(id:String,title:String,detail:String,icon:String,action:Action,value:String?=null)=Hit(SpotlightUtilities.Entry("index."+id,title,detail,icon,value),action)
 private fun guide(id:String,title:String,detail:String,query:String)=hit("quick."+id,title,detail,"shortcut",Action.Fill(query))
 private fun commandBody(query:String):String? {
  val q=query.trim()
  if (norm(q) in setOf("quick keys","quickkeys","быстрые команды")) return ""
  val head=q.substringBefore(' ')
  return if (norm(head)=="/qk" || norm(head)=="/quickkey") q.substringAfter(' ',"").trim() else null
 }
 fun isCommand(query:String)=commandBody(query)!=null

 fun entries(functions:List<Function>,aliases:Map<String,String>,mode:SpotlightMode,query:String,viewOption:SpotlightViewOption):List<Hit> {
  if (mode!=SpotlightMode.search && mode!=SpotlightMode.settings && mode!=SpotlightMode.actions) return emptyList()
  val q=query.trim()
  if (q.isEmpty()) return emptyList()
  val modules=functions.filter { it.id!="clickgui" && (mode!=SpotlightMode.settings || viewOption!=SpotlightViewOption.enabled || it.enabled) }
  val byId=modules.associateBy { it.id }
  commandBody(q)?.let { if (mode!=SpotlightMode.settings) return commands(modules,aliases,byId,it) }
  if (mode==SpotlightMode.search || mode==SpotlightMode.actions) aliases[norm(q)]?.let(byId::get)?.let { fn ->
   val alias=norm(q)
   val state=Component.translatable(if (fn.enabled) "options.on" else "options.off").string
   return listOf(hit("quick.toggle:"+alias,tr("toggle","Toggle %s",title(fn)),tr("quickDetail","Quick Key · %s",alias),"shortcut",Action.Toggle(fn,alias),state))
  }
  if (mode==SpotlightMode.actions) return emptyList()
  val term=norm(q)
  val words=term.split(whitespace).filter(String::isNotEmpty)
  return modules.flatMap { fn ->
   val parent=moduleNames(fn)
   fn.settings.filter { it.visible }.mapNotNull { setting ->
    val label=local(fn,setting,"",setting.label)
    val terms=listOf(norm(label),norm(setting.label),norm(setting.id),norm(setting.id.replace(Regex("[._-]")," "))).distinct()
    val rank=when {
     terms.any { it==term } -> 0
     terms.any { it.startsWith(term) } -> 1
     terms.any { it.contains(term) } -> 2
     words.all { word -> terms.any { it.contains(word) } } -> 3
     words.any { word -> terms.any { it.contains(word) } } && words.all { word -> (terms+parent).any { it.contains(word) } } &&
      words.any { word -> parent.none { it.contains(word) } && terms.any { it.contains(word) } } -> 4
     else -> return@mapNotNull null
    }
    val description=local(fn,setting,".description",setting.description)
    val detail=if (description.isBlank()) title(fn) else title(fn)+" · "+description
    Ranked(hit("setting:"+key(fn)+":"+setting.id,label,detail,"settings",Action.OpenSetting(fn,setting),value(fn,setting)),rank)
   }
  }.sortedWith(compareBy<Ranked> { it.rank }.thenBy { norm(it.hit.entry.title) }.thenBy { it.hit.entry.id }).take(40).map { it.hit }
 }

 private fun commands(modules:List<Function>,aliases:Map<String,String>,byId:Map<String,Function>,body:String):List<Hit> {
  if (body.isEmpty()) {
   val rows=aliases.toSortedMap().map { (alias,id) ->
    val name=byId[id]?.let(::title) ?: id
    hit("quick.list:"+alias,alias+"  →  "+name,tr("listDetail","Enter to select removal"),"shortcut",Action.Fill("/qk remove "+alias))
   }
   return listOf(guide("add",tr("add","Create Quick Key"),tr("addHelp","Type /qk key = module"),"/qk key = ")) + rows
  }
  val deletion=remove.matchEntire(body)
  if (deletion!=null) {
   val term=norm(deletion.groupValues[1])
   return aliases.toSortedMap().filterKeys { it.startsWith(term) }.map { (alias,id)->
    hit("quick.remove:"+alias,tr("remove","Remove Quick Key · %s",alias),tr("removeDetail","Remove shortcut for %s",byId[id]?.let(::title) ?: id),"shortcut",Action.Remove(alias))
   }.ifEmpty { listOf(guide("list",tr("noKey","No matching Quick Key"),tr("listHelp","Show all Quick Keys"),"/qk")) }
  }
  val assignment=assign.matchEntire(body)
  if (assignment!=null) {
   val alias=norm(assignment.groupValues[1])
   if (!QuickKeysStore.validAlias(alias)) return listOf(guide("invalid",tr("invalid","Invalid Quick Key"),tr("aliasHelp","Use 1–16 Latin letters, digits, _ or -, starting with a letter"),"/qk key = "))
   if (aliases.containsKey(alias)) return listOf(guide("duplicate",tr("duplicate","Quick Key already exists · %s",alias),tr("duplicateHelp","Remove it before assigning it again"),"/qk remove "+alias))
   if (aliases.size>=QuickKeysStore.limit) return listOf(guide("limit",tr("limit","Quick Key limit reached"),tr("listHelp","Show all Quick Keys"),"/qk"))
   val term=norm(assignment.groupValues[2])
   val words=term.split(whitespace).filter(String::isNotBlank)
   return modules.mapNotNull { fn->
    val names=moduleNames(fn)
    val rank=when {
     term.isEmpty() -> 3
     names.any { it==term } -> 0
     names.any { it.startsWith(term) } -> 1
     words.all { word -> names.any { it.contains(word) } } -> 2
     else -> return@mapNotNull null
    }
    Ranked(hit("quick.save:"+alias+":"+key(fn),tr("assign","Assign %s to %s",alias,title(fn)),tr("assignDetail","Press Enter to save; typing does not toggle the module"),"shortcut",Action.Save(alias,fn)),rank)
   }.sortedWith(compareBy<Ranked> { it.rank }.thenBy { norm(it.hit.entry.title) }).take(40).map { it.hit }.ifEmpty {
    listOf(guide("missing",tr("noModule","No matching module"),tr("chooseModule","Choose an existing module"),"/qk "+alias+" = "))
   }
  }
  val alias=norm(body)
  if (QuickKeysStore.validAlias(alias)) return if (aliases.containsKey(alias)) listOf(guide("existing",tr("duplicate","Quick Key already exists · %s",alias),tr("duplicateHelp","Remove it before assigning it again"),"/qk remove "+alias))
   else listOf(guide("new",tr("create","Create Quick Key · %s",alias),tr("chooseModule","Choose an existing module"),"/qk "+alias+" = "))
  return listOf(guide("help",tr("add","Create Quick Key"),tr("addHelp","Type /qk key = module"),"/qk key = "))
 }
}
