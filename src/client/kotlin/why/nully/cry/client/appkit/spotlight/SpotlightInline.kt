package why.nully.cry.client.appkit.spotlight

import net.minecraft.network.chat.Component

internal object SpotlightInline {
 data class Suggestion(val candidate:String,val action:String,val icon:String)
 private fun tr(key:String,fallback:String)=Component.translatableWithFallback("aperture.gui.spotlight.inline."+key,fallback).string
 fun module(title:String)=Suggestion(title,tr("open","Open"),"modules")
 fun utility(entry:SpotlightUtilities.Entry,action:SpotlightIndex.Action?,mode:SpotlightMode):Suggestion {
  val verb=when (action) {
   is SpotlightIndex.Action.OpenSetting -> tr("open","Open")
   is SpotlightIndex.Action.Toggle -> tr("toggle","Toggle")
   is SpotlightIndex.Action.Save -> tr("save","Save")
   is SpotlightIndex.Action.Remove -> tr("remove","Remove")
   is SpotlightIndex.Action.Fill -> tr("fill","Complete")
   null -> if (mode==SpotlightMode.history) tr("restore","Restore") else tr("run","Run")
  }
  val label=entry.value?.takeIf { it.isNotBlank() }?.let { it+" · "+verb } ?: verb
  val title=if (action is SpotlightIndex.Action.Fill) action.query else entry.title
  return Suggestion(title,label,entry.icon)
 }
 fun suffix(query:String,caret:Int,selection:Int,suggestion:Suggestion?):String? {
  val candidate=suggestion?.candidate ?: return null
  if (query.isBlank() || caret!=query.length || selection!=caret || candidate.length<=query.length || candidate.length>96) return null
  if (candidate.any { it=='\n' || it=='\r' } || !candidate.regionMatches(0,query,0,query.length,ignoreCase=true)) return null
  if (candidate[query.length].isLowSurrogate() && candidate[query.length-1].isHighSurrogate()) return null
  return candidate.substring(query.length).takeIf { it.isNotEmpty() }
 }
}
