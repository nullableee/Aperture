package why.nully.cry.client.core.settings

import com.google.gson.JsonPrimitive
import kotlin.math.round

open class FloatSetting(id:String,label:String,default:Float,val min:Float,val max:Float,val step:Float,description:String=""):
 Setting<Float>(id,label,snap(default,min,max,step),description) {
 init { require(default.isFinite()) }

 val fraction:Float get()=((value.toDouble()-min)/(max.toDouble()-min)).toFloat().coerceIn(0f,1f)
 fun setFraction(f:Float) {
  if (f.isFinite()) value=(min.toDouble()+f.coerceIn(0f,1f)*(max.toDouble()-min)).toFloat()
 }

 override fun normalize(value:Float)=if (value.isFinite()) snap(value,min,max,step) else default
 override fun encode()=JsonPrimitive(value)
 override fun decode(json:JsonPrimitive) { if (json.isNumber) value=json.asFloat }

 companion object {
  private fun snap(value:Float,min:Float,max:Float,step:Float):Float {
   require(min.isFinite() && max.isFinite() && step.isFinite() && max>min && step>0f)
   if (value<=min) return min
   if (value>=max) return max
   val n=(value.toDouble()-min)/step
   return (min.toDouble()+round(n)*step).coerceIn(min.toDouble(),max.toDouble()).toFloat()
  }
 }
}
internal class ExternalFloatSetting(id:String,label:String,default:Float,min:Float,max:Float,step:Float,description:String,
 private val read:()->Float,private val write:(Float)->Boolean):FloatSetting(id,label,default,min,max,step,description) {
 override val storedWithModule=false
 override var value:Float
  get()=read()
  set(value) {
   val next=normalize(value)
   if (next!=read()) write(next)
  }
}
