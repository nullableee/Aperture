package why.nully.cry.client.graphics.rendering

import com.mojang.blaze3d.pipeline.RenderTarget
import why.nully.cry.client.graphics.composition.ClipRect
import why.nully.cry.client.graphics.materials.GlassDraw
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.materials.GlassRenderer
import why.nully.cry.client.graphics.rendering.shapes.ShapeBatch
import why.nully.cry.client.graphics.rendering.shapes.ShapeDraw

class Render2D internal constructor(val width:Float,val height:Float,val scale:Float) {
 private sealed interface Command
 private class Solids(val clip:ClipRect?,val items:MutableList<ShapeDraw>):Command
 private class Glass(val clip:ClipRect?,val item:GlassDraw):Command

 private val owner=Thread.currentThread()
 private var open=true
 private var dx=0f
 private var dy=0f
 private var bounds:ClipRect?=null
 private val commands=ArrayList<Command>(4)
 private var hasGlass=false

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

 fun circle(cx:Float,cy:Float,radius:Float,color:Int) {
  roundedRect(cx-radius,cy-radius,radius*2f,radius*2f,radius,color)
 }

 fun shape(item:ShapeDraw) {
  ensureOpen()
  val x=dx+item.x
  val y=dy+item.y
  if (!visible(x,y,item.width,item.height) || !item.radius.isFinite() || !item.power.isFinite() || !item.strokeWidth.isFinite()) return
  val moved=if (dx==0f && dy==0f) item else item.copy(x=x,y=y)
  val last=commands.lastOrNull()
  if (last is Solids && last.clip==bounds) last.items.add(moved)
  else commands.add(Solids(bounds,arrayListOf(moved)))
 }

 fun blur(x:Float,y:Float,width:Float,height:Float,radius:Float=0f,power:Float=2f) {
  glass(GlassDraw(x,y,width,height,radius,GlassMaterial.blur,power))
 }

 fun glass(x:Float,y:Float,width:Float,height:Float,radius:Float,material:GlassMaterial=GlassMaterial(),power:Float=4f) {
  glass(GlassDraw(x,y,width,height,radius,material,power))
 }

 fun glass(item:GlassDraw) {
  ensureOpen()
  val x=dx+item.x
  val y=dy+item.y
  if (!visible(x,y,item.width,item.height) || !item.radius.isFinite() || !item.power.isFinite()) return
  val moved=if (dx==0f && dy==0f) item else item.copy(x=x,y=y)
  commands.add(Glass(bounds,moved))
  hasGlass=true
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

 internal fun submit(target:RenderTarget) {
  ensureOpen()
  open=false
  if (commands.isEmpty()) return
  if (hasGlass) GlassRenderer.beginFrame(target)
  try {
   for (command in commands) when (command) {
    is Solids -> ShapeBatch.draw(target,width,height,command.items,command.clip)
    is Glass -> GlassRenderer.draw(target,width,height,command.item,command.clip)
   }
  } finally { if (hasGlass) GlassRenderer.endFrame() }
 }

 internal fun finish() { open=false;commands.clear() }
}
