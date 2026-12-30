package why.nully.cry.client.core.settings

import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive

sealed class Setting<T> protected constructor(val id:String,val label:String,val default:T,val description:String) {
 @Volatile private var entry=default
 internal var visibility:()->Boolean={ true }
 val visible:Boolean get()=visibility()
 internal open val storedWithModule:Boolean get()=true
 open var value:T
  get()=entry
  set(value) { entry=normalize(value) }

 init {
  require(id.matches(Regex("[a-z][a-zA-Z0-9._-]*"))) { "Invalid setting identifier: $id" }
  require(label.isNotBlank())
 }

 fun reset() { value=default }
 protected open fun normalize(value:T):T=value
 internal abstract fun encode():JsonElement
 internal abstract fun decode(json:JsonPrimitive)

 internal fun restore(json:JsonElement?) {
  reset()
  if (json is JsonPrimitive) try { decode(json) } catch (_:IllegalArgumentException) { reset() }
 }

 override fun toString()="$label: $value"
}

class BooleanSetting(id:String,label:String,default:Boolean,description:String=""):Setting<Boolean>(id,label,default,description) {
 override fun encode()=JsonPrimitive(value)
 override fun decode(json:JsonPrimitive) { if (json.isBoolean) value=json.asBoolean }
}
