package why.nully.cry.client.graphics.rendering

import com.mojang.blaze3d.pipeline.RenderTarget
import why.nully.cry.client.appkit.activity.media.MediaArtwork
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.materials.GlassDraw
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.materials.GlassRenderer
import why.nully.cry.client.graphics.materials.GlassSettings
import why.nully.cry.client.graphics.rendering.effects.GenieDraw
import why.nully.cry.client.graphics.rendering.effects.GenieIsland
import why.nully.cry.client.graphics.rendering.effects.GenieRenderer
import why.nully.cry.client.graphics.rendering.effects.PresentationBlurRenderer
import why.nully.cry.client.graphics.rendering.images.ArtworkBatch
import why.nully.cry.client.graphics.rendering.images.ArtworkDraw
import why.nully.cry.client.graphics.rendering.shapes.LiquidBatch
import why.nully.cry.client.graphics.rendering.shapes.LiquidDraw
import why.nully.cry.client.graphics.rendering.shapes.ShapeBatch
import why.nully.cry.client.graphics.rendering.shapes.ShapeDraw
import why.nully.cry.client.graphics.rendering.shapes.StrokeBatch
import why.nully.cry.client.graphics.rendering.shapes.StrokeDraw
import why.nully.cry.client.graphics.rendering.text.MsdfBatch
import why.nully.cry.client.graphics.rendering.text.MsdfFace
import why.nully.cry.client.graphics.rendering.text.TextRun
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class Render2D internal constructor(val width:Float,val height:Float,val scale:Float) {
 private sealed interface Command
 private class Solids(val clip:ClipRect?,val items:MutableList<ShapeDraw>):Command
 private class Strokes(val clip:ClipRect?,val items:MutableList<StrokeDraw>):Command
 private class Artwork(val clip:ClipRect?,val item:ArtworkDraw):Command
 private class Glass(val clip:ClipRect?,val item:GlassDraw):Command
 private data object Backdrop:Command
 private class Liquids(val clip:ClipRect?,val items:MutableList<LiquidDraw>):Command
 private class Genie(val clip:ClipRect?,val item:GenieDraw,val contents:List<Command>,val glass:Boolean):Command

 private class PresentationBlur(val clip:ClipRect,val step:Float,val contents:List<Command>,val glass:Boolean):Command
 private class Text(val clip:ClipRect?,val face:MsdfFace,val runs:MutableList<TextRun>):Command

 private val owner=Thread.currentThread()
 private var open=true
 private var dx=0f
 private var dy=0f
 private var bounds:ClipRect?=null
 private val commands=ArrayList<Command>(4)
 private var hasGlass=false
 private var inCapture=false

 fun rect(x:Float,y:Float,width:Float,height:Float,color:Int) {
  shape(ShapeDraw(x,y,width,height,topLeft=color))
 }

 fun roundedRect(x:Float,y:Float,width:Float,height:Float,radius:Float,color:Int) {
  shape(ShapeDraw(x,y,width,height,radius,topLeft=color))
 }

 fun squircle(x:Float,y:Float,width:Float,height:Float,radius:Float,color:Int,power:Float=4f) {
  shape(ShapeDraw(x,y,width,height,radius,power,topLeft=color))
 }

 fun gradientRect(x:Float,y:Float,width:Float,height:Float,topLeft:Int,topRight:Int,bottomRight:Int,bottomLeft:Int,radius:Float=0f,power:Float=2f) {
  shape(ShapeDraw(x,y,width,height,radius,power,topLeft,topRight,bottomRight,bottomLeft))
 }

 fun stroke(x:Float,y:Float,width:Float,height:Float,radius:Float,lineWidth:Float,color:Int,power:Float=2f) {
  shape(ShapeDraw(x,y,width,height,radius,power,topLeft=0,strokeWidth=lineWidth,strokeColor=color))
 }

 fun shadow(x:Float,y:Float,width:Float,height:Float,radius:Float,sigma:Float,color:Int,power:Float=4f) {
  if (sigma.isFinite() && sigma>0f && color ushr 24!=0) shape(ShapeDraw(x,y,width,height,radius,power,topLeft=color,shadowSigma=sigma))
 }

 fun circle(cx:Float,cy:Float,radius:Float,color:Int) {
  roundedRect(cx-radius,cy-radius,radius*2f,radius*2f,radius,color)
 }

 fun line(x1:Float,y1:Float,x2:Float,y2:Float,width:Float,color:Int) {
  ensureOpen()
  analyticStroke(StrokeDraw.line(dx+x1,dy+y1,dx+x2,dy+y2,width,color))
 }

 fun arc(cx:Float,cy:Float,radius:Float,width:Float,startAngle:Float,sweep:Float,color:Int) {
  ensureOpen()
  analyticStroke(StrokeDraw.arc(dx+cx,dy+cy,radius,width,startAngle,sweep,color))
 }

 private fun analyticStroke(item:StrokeDraw?) {
  if (item==null) return
  val px=if (scale.isFinite() && scale>0f) 1f/scale else 1f
  if (!visible(item.x-px,item.y-px,item.width+2f*px,item.height+2f*px)) return
  val last=commands.lastOrNull()
  if (last is Strokes && last.clip==bounds) last.items.add(item)
  else commands.add(Strokes(bounds,arrayListOf(item)))
 }

 fun artwork(image:MediaArtwork,x:Float,y:Float,width:Float,height:Float,radius:Float,alpha:Float=1f) {
  ensureOpen()
  val item=ArtworkDraw.create(image,dx+x,dy+y,width,height,radius,alpha) ?: return
  val px=if (scale.isFinite() && scale>0f) 1f/scale else 1f
  if (visible(item.x-px,item.y-px,item.width+2f*px,item.height+2f*px)) commands.add(Artwork(bounds,item))
 }

 fun shape(item:ShapeDraw) {
  ensureOpen()
  val x=dx+item.x
  val y=dy+item.y
  val spread=item.shadowExtent
  if (item.width<=0f || item.height<=0f || !item.shadowSigma.isFinite() || !visible(x-spread,y-spread,item.width+2f*spread,item.height+2f*spread) || !item.radius.isFinite() || !item.power.isFinite() || !item.strokeWidth.isFinite()) return
  val moved=if (dx==0f && dy==0f) item else item.copy(x=x,y=y)
  val last=commands.lastOrNull()
  if (last is Solids && last.clip==bounds) last.items.add(moved)
  else commands.add(Solids(bounds,arrayListOf(moved)))
 }

 fun liquidSelection(fromX:Float,toX:Float,y:Float,width:Float,height:Float,progress:Float,top:Int,bottom:Int=top,rim:Int=0x485cafff,deformation:Float=-1f,opacity:Float=1f) {
  ensureOpen()
  if (!fromX.isFinite() || !toX.isFinite() || !height.isFinite() || height<=0f || !progress.isFinite()) return
  val t=progress.coerceIn(0f,1f)
  val distance=toX-fromX
  val direction=if (distance<0f) -1f else 1f
  val amount=when {
   t<=0f || t>=1f -> 0f
   deformation.isFinite() && deformation>=0f -> deformation
   else -> sin(PI*t).toFloat()*(abs(distance)/(height*0.75f)).coerceIn(0f,1f)
  }
  val center=if (t<=0f) fromX else if (t>=1f) toX else fromX+distance*t
  liquidDroplet(center,y,width,height,amount,direction*(2f*t-1f),top,bottom,rim,opacity)
 }

 fun liquidDroplet(centerX:Float,y:Float,width:Float,height:Float,amount:Float,skew:Float,top:Int,bottom:Int=top,rim:Int=0x485cafff,opacity:Float=1f) {
  ensureOpen()
  if (width<=0f || height<=0f || !width.isFinite() || !height.isFinite() || !amount.isFinite() || !skew.isFinite()) return
  if (!opacity.isFinite() || opacity<=0f) return
  val item=LiquidDraw(dx+centerX,dy+y,width,height,amount.coerceIn(0f,1f),skew.coerceIn(-1f,1f),top,bottom,rim,opacity.coerceIn(0f,1f))
  if (!visible(item.centerX-item.extentX,item.y+height*0.5f-item.extentY,item.extentX*2f,item.extentY*2f)) return
  val last=commands.lastOrNull()
  if (last is Liquids && last.clip==bounds) last.items.add(item)
  else commands.add(Liquids(bounds,arrayListOf(item)))
 }

 fun text(text:String,x:Float,y:Float,size:Float,color:Int,face:MsdfFace=MsdfFace.regular,weight:Float=0f) {
  ensureOpen()
  if (text.isEmpty() || color ushr 24==0 || !size.isFinite() || size<=0f || bounds?.empty==true) return
  val px=dx+x;val py=dy+y
  if (!px.isFinite() || !py.isFinite()) return
  val run=TextRun(text,px,py,size,color,if (weight.isFinite()) weight.coerceIn(0f,0.018f) else 0f)
  val last=commands.lastOrNull()
  if (last is Text && last.clip==bounds && last.face==face) last.runs.add(run)
  else commands.add(Text(bounds,face,arrayListOf(run)))
 }

 fun refreshBackdrop() {
  ensureOpen()
  if (commands.lastOrNull()!=Backdrop) commands.add(Backdrop)
 }

 fun blur(x:Float,y:Float,width:Float,height:Float,radius:Float=0f,power:Float=2f) {
  glass(GlassDraw(x,y,width,height,radius,GlassMaterial.blur,power))
 }

 @JvmOverloads fun glass(x:Float,y:Float,width:Float,height:Float,radius:Float,material:GlassMaterial=GlassMaterial.regular,power:Float=4f,blurMultiplier:Float?=null) {
  glass(GlassDraw(x,y,width,height,radius,material,power,blurMultiplier))
 }

 fun glass(x:Float,y:Float,width:Float,height:Float,radius:Float,power:Float=4f,preset:GlassMaterial=GlassMaterial.regular,configure:GlassSettings.()->Unit) {
  ensureOpen()
  glass(GlassDraw(x,y,width,height,radius,GlassSettings(preset).apply(configure).build(),power))
 }

 fun glass(item:GlassDraw) {
  ensureOpen()
  val x=dx+item.x
  val y=dy+item.y
  if (item.material.opacity<=0f || !visible(x,y,item.width,item.height) || !item.radius.isFinite() || !item.power.isFinite()) return
  val moved=if (dx==0f && dy==0f) item else item.copy(x=x,y=y)
  commands.add(Glass(bounds,moved))
  hasGlass=true
 }

 fun genie(x:Float,y:Float,width:Float,height:Float,radius:Float,targetX:Float,targetY:Float,progress:Float,
  targetWidth:Float=18f,targetHeight:Float=6f,power:Float=4f,shadowSigma:Float=0f,shadowOffset:Float=0f,
  shadowColor:Int=0x8c000000.toInt(),islands:List<GenieIsland> = emptyList(),draw:Render2D.()->Unit) {
  ensureOpen()
  check(!inCapture) { "Nested captures are not supported" }
  if (!progress.isFinite() || progress<=0f) { draw();return }
  if (progress>=1f) return
  if (width<=0f || height<=0f || targetWidth<=0f || targetHeight<=0f ||
   !listOf(x,y,width,height,radius,targetX,targetY,targetWidth,targetHeight,power,shadowSigma,shadowOffset).all { it.isFinite() }) { draw();return }
  require(islands.size<=5 && islands.all { i ->
   listOf(i.x,i.y,i.width,i.height,i.radius,i.power).all(Float::isFinite) && i.width>0f && i.height>0f &&
    i.x>=-0.01f && i.y>=-0.01f && i.x+i.width<=width+0.01f && i.y+i.height<=height+0.01f
  })
  val item=GenieDraw(dx+x,dy+y,width,height,radius.coerceIn(0f,minOf(width,height)*0.5f),power.coerceIn(2f,8f),
   dx+targetX,dy+targetY,targetWidth,targetHeight,progress,shadowSigma.coerceIn(0f,128f),shadowOffset.coerceIn(-128f,128f),shadowColor,islands.toList())
  val child=Render2D(this.width,this.height,scale)
  child.dx=dx;child.dy=dy;child.bounds=bounds;child.inCapture=true
  try {
   child.draw()
   if (child.commands.isNotEmpty()) commands.add(Genie(bounds,item,child.commands.toList(),child.hasGlass))
  } finally { child.finish() }
 }

 fun presentationBlur(x:Float,y:Float,width:Float,height:Float,step:Float,draw:Render2D.()->Unit) {
  ensureOpen()
  check(!inCapture) { "Nested captures are not supported" }
  if (!step.isFinite() || step<=0f || width<=0f || height<=0f || !listOf(x,y,width,height).all(Float::isFinite)) { draw();return }
  val area=ClipRect(dx+x,dy+y,dx+x+width,dy+y+height)
   .intersect(bounds ?: ClipRect(0f,0f,this.width,this.height))
  if (area.empty) return
  val child=Render2D(this.width,this.height,scale)
  child.dx=dx;child.dy=dy;child.bounds=bounds;child.inCapture=true
  try {
   child.draw()
   if (child.commands.isNotEmpty()) commands.add(PresentationBlur(area,step.coerceAtMost(12f),child.commands.toList(),child.hasGlass))
  } finally { child.finish() }
 }

 fun translate(x:Float,y:Float,draw:Render2D.()->Unit) {
  ensureOpen()
  require(x.isFinite() && y.isFinite())
  val oldX=dx;val oldY=dy
  dx+=x;dy+=y
  try { draw() } finally { dx=oldX;dy=oldY }
 }

 fun clip(x:Float,y:Float,width:Float,height:Float,draw:Render2D.()->Unit) {
  ensureOpen()
  require(x.isFinite() && y.isFinite() && width.isFinite() && height.isFinite())
  val rect=ClipRect(dx+x,dy+y,dx+x+width,dy+y+height)
  val old=bounds
  bounds=(old ?: ClipRect(0f,0f,this.width,this.height)).intersect(rect)
  try { draw() } finally { bounds=old }
 }

 private fun visible(x:Float,y:Float,w:Float,h:Float):Boolean {
  if (!x.isFinite() || !y.isFinite() || !w.isFinite() || !h.isFinite() || w<=0f || h<=0f || !(x+w).isFinite() || !(y+h).isFinite()) return false
  val b=bounds
  return if (b==null) x<width && y<height && x+w>0f && y+h>0f
  else !b.empty && x<b.right && y<b.bottom && x+w>b.left && y+h>b.top
 }

 private fun ensureOpen() { check(open && Thread.currentThread()===owner) { "Canvas is only valid inside its render event" } }

 private fun readsBackdrop(queued:List<Command>,start:Int):Boolean {
  for (i in start until queued.size) when (queued[i]) {
   is Glass -> return true
   Backdrop,is PresentationBlur,is Genie -> return false
   else -> {}
  }
  return false
 }

 private fun renderCommands(target:RenderTarget,queued:List<Command>,glass:Boolean) {
  fun capture(start:Int):Boolean {
   if (!glass || !readsBackdrop(queued,start)) return false
   GlassRenderer.beginFrame(target)
   return true
  }
  var active=capture(0)
  try {
   for ((index,command) in queued.withIndex()) when (command) {
    is Liquids -> LiquidBatch.draw(target,width,height,command.items,command.clip)
    is Solids -> ShapeBatch.draw(target,width,height,command.items,command.clip)
    is Strokes -> StrokeBatch.draw(target,width,height,command.items,command.clip)
    is Artwork -> ArtworkBatch.draw(target,width,height,command.item,command.clip)
    is Text -> MsdfBatch.draw(target,width,height,command.face,command.runs,command.clip)
    is Glass -> GlassRenderer.draw(target,width,height,command.item,command.clip)
    Backdrop -> {
     if (active) GlassRenderer.endFrame()
     active=capture(index+1)
    }
    is PresentationBlur -> {
     if (active) { GlassRenderer.endFrame();active=false }
     PresentationBlurRenderer.draw(target,width,height,command.clip,command.step) { image -> renderCommands(image,command.contents,command.glass) }
     active=capture(index+1)
    }
    is Genie -> {
     if (active) { GlassRenderer.endFrame();active=false }
     GenieRenderer.draw(target,width,height,command.item,command.clip) { image -> renderCommands(image,command.contents,command.glass) }
     active=capture(index+1)
    }
   }
  } finally { if (active) GlassRenderer.endFrame() }
 }

 internal fun submit(target:RenderTarget) {
  ensureOpen()
  open=false
  if (commands.isNotEmpty()) renderCommands(target,commands,hasGlass)
 }

 internal fun finish() { open=false;commands.clear() }
}
