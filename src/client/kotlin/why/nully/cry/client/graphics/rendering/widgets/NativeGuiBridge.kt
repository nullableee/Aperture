package why.nully.cry.client.graphics.rendering.widgets

import com.mojang.blaze3d.pipeline.RenderTarget
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.navigation.ScreenRectangle
import why.nully.cry.client.Aperture
import why.nully.cry.client.graphics.materials.GlassPanel
import why.nully.cry.client.graphics.materials.GlassRenderer
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.rendering.shapes.LiquidBatch
import why.nully.cry.client.graphics.rendering.shapes.LiquidDraw
import org.slf4j.LoggerFactory

internal interface NativeGlassMarker {
 val panel:GlassPanel
 fun bounds():ScreenRectangle
}

internal interface NativeLiquidMarker {
 val liquid:LiquidDraw
 val clip:ClipRect
 fun bounds():ScreenRectangle
}

internal class NativeGuiBridge {
 fun interface DrawRange { fun draw(first:Int,last:Int) }
 fun interface PaintLayer { fun paint(layer:Layer):Boolean }
 data class Marker(val index:Int,val layer:Int,val bounds:ScreenRectangle)
 data class Layer(val markers:List<Marker>,val captured:Boolean)
 private data class Entry(val marker:Marker,val panel:GlassPanel?=null,val liquid:NativeLiquidMarker?=null)
 private var layer=0
 private var captures=0
 private var liquids=0
 private var failed=false
 private var retryAfter=0L
 private val entries=ArrayList<Entry>()

 fun reset() {
  if (collector.get()===this) collector.remove()
  entries.clear();layer=0;captures=0;liquids=0;failed=false
 }

 fun beginCollection() { collector.set(this) }
 fun endCollection() { if (collector.get()===this) collector.remove() }

 fun accepts(element:Any)=collector.get()===this && layer>0 && entries.size<MAX_MARKERS && (element is NativeGlassMarker || element is NativeLiquidMarker)

 fun record(index:Int,element:Any) {
  when (element) {
   is NativeGlassMarker -> entries+=Entry(Marker(index,layer,element.bounds()),panel=element.panel)
   is NativeLiquidMarker -> entries+=Entry(Marker(index,layer,element.bounds()),liquid=element)
  }
 }

 fun drawRange(target:RenderTarget,first:Int,last:Int,draw:DrawRange) {
  val minecraft=Minecraft.getInstance()
  val window=minecraft.gameRenderer.gameRenderState().windowRenderState
  if (failed || entries.isEmpty() || (retryAfter!=0L && System.nanoTime()-retryAfter<0L) || !minecraft.isGameLoadFinished() || !Aperture.instance.initialized ||
   window.isMinimized || window.guiScale<=0 || window.width<=0 || window.height<=0 || target.width<=0 || target.height<=0 ||
   target.width.toLong()*target.height>MAX_PIXELS || target.colorTextureView==null) {
   draw.draw(first,last);return
  }
  val selected=entries.filter { it.marker.index in first until last }
  if (selected.isEmpty()) { draw.draw(first,last);return }
  val byIndex=selected.associateBy { it.marker.index }
  val groups=planSurfaces(selected.map { it.marker },selected.filter { it.liquid!=null }.map { it.marker.index }.toSet(),MAX_CAPTURES-captures,1-liquids)
  val width=window.width.toFloat()/window.guiScale;val height=window.height.toFloat()/window.guiScale
  execute(first,last,groups,draw) { group ->
   val drop=byIndex.getValue(group.markers.first().index).liquid
   val painted=try {
    if (drop!=null) {
     liquids++
     LiquidBatch.draw(target,width,height,listOf(drop.liquid),drop.clip)
    } else {
     captures++
     try {
      GlassRenderer.beginFrame(target)
      GlassRenderer.drawBatch(target,width,height,group.markers.map { checkNotNull(byIndex.getValue(it.index).panel) })
     } finally { GlassRenderer.endFrame() }
    }
   } catch (error:Exception) {
    logger.warn("Native widget glass skipped: {}",error.message)
    false
   }
   if (!painted) { failed=true;retryAfter=System.nanoTime()+2_000_000_000L }
   painted
  }
 }

 companion object {
  private const val MAX_CAPTURES=4
  private const val MAX_MARKERS=128
  private const val MAX_PIXELS=16_777_216L
  private val collector=ThreadLocal<NativeGuiBridge>()
  private val logger=LoggerFactory.getLogger("Aperture/NativeGuiBridge")

  @JvmStatic fun nextLayer() { collector.get()?.let { it.layer++ } }

  @JvmStatic fun plan(markers:List<Marker>,budget:Int):List<Layer> {
   val sorted=markers.sortedBy { it.index }
   if (sorted.zipWithNext().any { (a,b) -> a.index==b.index || a.layer>b.layer }) return listOf(Layer(sorted,false))
   var remaining=budget.coerceAtLeast(0)
   return sorted.groupBy { it.layer }.values.map { group ->
    val disjoint=group.indices.all { i -> (i+1 until group.size).none { j -> group[i].bounds.intersects(group[j].bounds) } }
    val captured=remaining>0 && disjoint
    if (captured) remaining--
    Layer(group,captured)
   }
  }

  @JvmStatic fun planSurfaces(markers:List<Marker>,liquidIndices:Set<Int>,glassBudget:Int,liquidBudget:Int):List<Layer> {
   var glass=glassBudget.coerceAtLeast(0)
   var liquid=liquidBudget.coerceAtLeast(0)
   return plan(markers,Int.MAX_VALUE).flatMap { layer ->
    val groups=ArrayList<Layer>()
    var pending=ArrayList<Marker>()
    fun flush() {
     if (pending.isEmpty()) return
     val captured=layer.captured && glass>0
     if (captured) glass--
     groups+=Layer(pending,captured)
     pending=ArrayList()
    }
    for (marker in layer.markers) {
     if (marker.index !in liquidIndices) pending+=marker
     else {
      flush()
      val captured=layer.captured && liquid>0
      if (captured) liquid--
      groups+=Layer(listOf(marker),captured)
     }
    }
    flush()
    groups
   }
  }

  @JvmStatic fun execute(first:Int,last:Int,groups:List<Layer>,draw:DrawRange,paint:PaintLayer) {
   var cursor=first
   var ready=true
   for (group in groups) {
    if (!group.captured || !ready || group.markers.isEmpty()) continue
    val start=group.markers.first().index
    if (cursor<start) draw.draw(cursor,start)
    cursor=start
    if (!paint.paint(group)) { ready=false;continue }
    for (marker in group.markers) {
     if (cursor<marker.index) draw.draw(cursor,marker.index)
     cursor=marker.index+1
    }
   }
   if (cursor<last) draw.draw(cursor,last)
  }
 }
}
