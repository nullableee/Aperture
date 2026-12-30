package why.nully.cry.client.graphics.materials

internal data class GlassBlurPlan(val levels:Int,val blend:Float,val weight:Float) {
 fun sameKernel(other:GlassBlurPlan?)=other!=null && levels==other.levels && blend==other.blend

 companion object {
  const val MAX_LEVELS=5
  fun of(strength:Float,available:Int):GlassBlurPlan {
   val value=if (strength.isFinite()) strength.coerceIn(0f,2f) else 1f
   val limit=available.coerceIn(0,MAX_LEVELS)
   if (value==0f || limit==0) return GlassBlurPlan(0,1f,0f)
   var level=1
   var high=.125f
   while (value>high && level<limit) { high*=2f;level++ }
   if (level==1) return GlassBlurPlan(level,1f,(value/high).coerceIn(0f,1f))
   val blend=((value-high*.5f)/(high*.5f)).coerceIn(0f,1f)
   return GlassBlurPlan(level,blend,1f)
  }
 }
}
