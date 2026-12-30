package why.nully.cry.client.appkit.views

import why.nully.cry.client.appkit.spotlight.SpotlightMode
import why.nully.cry.client.appkit.spotlight.SpotlightViewOption
import why.nully.cry.client.core.functions.Category
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.settings.BooleanSetting
import why.nully.cry.client.core.settings.FloatSetting
import why.nully.cry.client.core.settings.ChoiceSetting
import why.nully.cry.client.core.settings.ColorSetting

sealed interface ClickTarget {
 data object Close:ClickTarget
 data object Minimize:ClickTarget
 data object Zoom:ClickTarget
 data object Titlebar:ClickTarget
 data object Back:ClickTarget
 data object Forward:ClickTarget
 data object ModeMenu:ClickTarget
 data object AllSections:ClickTarget
 data object ClearSearch:ClickTarget
 data object Search:ClickTarget
 data class Mode(val mode:SpotlightMode):ClickTarget
 data class ViewOption(val option:SpotlightViewOption):ClickTarget
 data class Utility(val id:String):ClickTarget
 data class Section(val category:Category):ClickTarget
 data class Settings(val function:Function):ClickTarget
 data object SettingsDismiss:ClickTarget
 data object SettingsDone:ClickTarget
 data object SettingsReset:ClickTarget
 data class SettingToggle(val setting:BooleanSetting):ClickTarget
 data class SettingSlider(val setting:FloatSetting):ClickTarget
 data class SettingChoice(val setting:ChoiceSetting,val direction:Int=1):ClickTarget
 data class SettingChoiceOption(val setting:ChoiceSetting,val optionId:String):ClickTarget
 data object SettingChoiceDismiss:ClickTarget
 data class SettingColor(val setting:ColorSetting,val color:Int):ClickTarget
 data class Toggle(val function:Function):ClickTarget
 data class Bind(val function:Function):ClickTarget
}

data class ClickGuiState(
 val functions:List<Function>,
 val bindings:Map<Function,String>,
 val category:Category=Category.visual,
 val query:String="",
 val searchFocused:Boolean=false,
 val capturing:Function?=null,
 val focus:ClickTarget?=null,
 val scroll:Float=0f,
 val closing:Boolean=false,
 val caret:Int=query.length,
 val selection:Int=caret,
 val zoomed:Boolean=false,
 val dragX:Float=0f,
 val dragY:Float=0f,
 val canGoBack:Boolean=false,
 val canGoForward:Boolean=false,
 val settings:Function?=null,
 val settingsClosing:Boolean=false,
 val settingsFocus:ClickTarget?=null,
 val settingsScroll:Float=0f,
 val dockDragX:Float?=null,
 val presentationVisibility:Float?=null,
 val presentationActive:Boolean=false,
 val selectedResult:Function?=null,
 val mode:SpotlightMode=SpotlightMode.search,
 val selectedUtility:String?=null,
 val feedback:String?=null,
 val moduleCategory:Category?=null,
 val modeMenuOpen:Boolean=false,
 val viewOption:SpotlightViewOption=SpotlightViewOption.default(mode),
 val presentationScaleProgress:Float?=null,
 val quickKeys:Map<String,String> = emptyMap(),
 val choiceMenu:ChoiceSetting?=null,
 val choiceFocus:String?=null,
 val choiceScroll:Float=0f,
 val heldSlider:ClickTarget.SettingSlider?=null
)

internal class ClickNavigation(initial:Category=Category.visual) {
 private val path=mutableListOf(initial)
 private var index=0
 val current get()=path[index]
 val canGoBack get()=index>0
 val canGoForward get()=index+1<path.size

 fun open(category:Category) {
  if (current==category) return
  path.subList(index+1,path.size).clear()
  path+=category
  if (path.size>64) path.removeAt(0)
  index=path.lastIndex
 }

 fun step(forward:Boolean):Boolean {
  val next=index+if (forward) 1 else -1
  if (next !in path.indices) return false
  index=next
  return true
 }
}
