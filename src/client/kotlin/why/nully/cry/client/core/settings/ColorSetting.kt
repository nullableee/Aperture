package why.nully.cry.client.core.settings

import com.google.gson.JsonPrimitive
import java.util.Collections
import java.util.Locale

class ColorSetting(id:String,label:String,default:Int,palette:List<Int> = listOf(default),description:String=""):
 Setting<Int>(id,label,default,description) {
 val palette:List<Int> = Collections.unmodifiableList((listOf(default)+palette).distinct())

 override fun encode()=JsonPrimitive(String.format(Locale.ROOT,"#%08X",value))
 override fun decode(json:JsonPrimitive) {
  if (!json.isString) return
  val raw=json.asString
  if (raw.startsWith('#') && raw.length==9) value=raw.drop(1).toUIntOrNull(16)?.toInt() ?: default
 }
}
