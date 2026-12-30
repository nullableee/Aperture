package why.nully.cry.client.graphics.animation

data class NumericFrame(val value:String,val previous:String?,val progress:Float,val direction:Float)

class NumericTransition {
 private var current:String?=null
 private var previous:String?=null
 private var began=0L
 private var last=0L
 private var progress=1f
 private var direction=1f

 fun reset() {
  current=null;previous=null;progress=1f;direction=1f
 }

 fun update(value:String?,countdown:Boolean,now:Long,reduced:Boolean=UiMotion.reduced) {
  val target=value?.takeIf { seconds(it)!=null }
  val old=current
  val oldTime=old?.let(::seconds)
  val newTime=target?.let(::seconds)
  val delta=now-last
  val elapsed=if (previous!=null) now-began else duration
  if (target==null) { reset();return }
  val nextDirection=if (countdown) -1f else 1f
  if (old!=target) {
   val adjacent=oldTime!=null && newTime!=null && newTime-oldTime==(if (countdown) -1L else 1L)
   val sameShape=old!=null && old.length==target.length && old.indices.all { (old[it]==':')==(target[it]==':') }
   previous=if (!reduced && adjacent && sameShape && delta in 0L..maxGap && elapsed>=duration) old else null
   began=now;progress=if (previous==null) 1f else 0f
  } else if (reduced || delta<0L || delta>maxGap || elapsed !in 0L until duration || direction!=nextDirection) {
   previous=null;progress=1f
  } else if (previous!=null) {
   progress=MotionEase.inOutCubic.sample(elapsed.toFloat()/duration)
  }
  current=target;direction=nextDirection;last=now
 }

 fun frame(value:String)=if (value==current) NumericFrame(value,previous,progress,direction) else NumericFrame(value,null,1f,direction)

 companion object {
  private const val duration=190_000_000L
  private const val maxGap=1_500_000_000L

  @JvmStatic fun seconds(value:String):Long? {
   if (value.length !in 5..16 || value.any { it !in '0'..'9' && it!=':' }) return null
   val m=value.length-5
   val s=value.length-2
   if (value[s-1]!=':' || m!=0 && (m<2 || value[m-1]!=':')) return null
   val minutes=value.substring(m,m+2).toLongOrNull() ?: return null
   val seconds=value.substring(s).toLongOrNull() ?: return null
   if (minutes !in 0L..59L || seconds !in 0L..59L) return null
   val hours=if (m==0) 0L else value.substring(0,m-1).toLongOrNull() ?: return null
   return hours*3600L+minutes*60L+seconds
  }
 }
}
