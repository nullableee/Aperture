package why.nully.cry.client.core.settings

import com.google.gson.JsonPrimitive
import java.util.Collections

data class ChoiceOption(val id:String,val label:String) {
 init {
  require(id.matches(Regex("[a-z][a-zA-Z0-9._-]*")) && label.isNotBlank())
 }
}

open class ChoiceSetting(id:String,label:String,default:String,options:List<ChoiceOption>,description:String=""):
 Setting<String>(id,label,default,description) {
 val options:List<ChoiceOption> = Collections.unmodifiableList(ArrayList(options))
 private val ids=this.options.map { it.id }.toSet()

 init { require(ids.size==this.options.size && default in ids) }

 override fun normalize(value:String)=if (value in ids) value else default
 override fun encode()=JsonPrimitive(value)
 override fun decode(json:JsonPrimitive) { if (json.isString) value=json.asString }
}

internal class ExternalChoiceSetting(id:String,label:String,default:String,options:List<ChoiceOption>,description:String,
 private val read:()->String,private val write:(String)->Boolean):ChoiceSetting(id,label,default,options,description) {
 override val storedWithModule=false
 override var value:String
  get()=read()
  set(value) { write(normalize(value)) }
}
