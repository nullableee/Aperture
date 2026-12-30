package why.nully.cry.client.appkit.views

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.graphics.rendering.text.MsdfFace
import why.nully.cry.client.graphics.rendering.text.MsdfText
import why.nully.cry.client.graphics.rendering.text.MsdfWeight
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.max
import kotlin.math.min

internal fun opacity(color:Int,value:Float)=((color ushr 24)*value.coerceIn(0f,1f)).roundToInt().shl(24) or (color and 0xffffff)

internal fun blend(a:Int,b:Int,t:Float):Int {
 val v=t.coerceIn(0f,1f)
 fun c(n:Int):Int {
  val x=(a ushr n) and 255
  return (x+(((b ushr n) and 255)-x)*v).roundToInt() shl n
 }
 return c(24) or c(16) or c(8) or c(0)
}

internal class ClickGuiFrame @JvmOverloads constructor(val ox:Float,val oy:Float,val scale:Float,val alpha:Float,private val defaultFace:MsdfFace=MsdfFace.regular,private val optical:Boolean=false,val colors:GuiPalette=GuiPalette.current) {
 private sealed interface Shape {
  data class Fill(val r:PanelRect,val radius:Float,val color:Int):Shape
  data class Shadow(val r:PanelRect,val radius:Float,val sigma:Float,val color:Int):Shape
  data class Line(val r:PanelRect,val radius:Float,val width:Float,val color:Int):Shape
  data class Glass(val r:PanelRect,val radius:Float,val material:GlassMaterial):Shape
  data class Gradient(val r:PanelRect,val radius:Float,val top:Int,val bottom:Int):Shape
  data class Liquid(val centerX:Float,val y:Float,val width:Float,val height:Float,val deformation:Float,val top:Int,val bottom:Int,val rim:Int,val opacity:Float):Shape
 }
 private data class Layer(val shape:Shape,val clip:PanelRect?)
 private data class Text(val value:String,val x:Float,val y:Float,val size:Float,val width:Float,val color:Int,val face:MsdfFace,val weight:Float,val centered:Boolean,val clip:PanelRect?)
 private data class Edit(val value:String,val x:Float,val y:Float,val width:Float,val caret:Int,val selection:Int,val cursor:Boolean,val size:Float,val color:Int,val caretColor:Int,val selectionColor:Int,val face:MsdfFace,val clip:PanelRect?,val completion:String="",val completionColor:Int=0)
 private var edit:Edit?=null
 private data class Hit(val target:ClickTarget,val rect:PanelRect,val clip:PanelRect?)
 private val surface=ArrayList<Layer>(100)
 private val labels=ArrayList<Text>(36)
 private val actions=ArrayList<Hit>(24)
 var clip:PanelRect?=null
 var dimColor=colors.dim

 fun shadow(r:PanelRect,radius:Float,sigma:Float,color:Int) { surface+=Layer(Shape.Shadow(r,radius,sigma,color),clip) }
 fun fill(r:PanelRect,radius:Float,color:Int) { surface+=Layer(Shape.Fill(r,radius,color),clip) }
 fun stroke(r:PanelRect,radius:Float,width:Float,color:Int) { surface+=Layer(Shape.Line(r,radius,width,color),clip) }
 fun gradient(r:PanelRect,radius:Float,top:Int,bottom:Int) { surface+=Layer(Shape.Gradient(r,radius,top,bottom),clip) }
 fun glass(r:PanelRect,radius:Float,material:GlassMaterial) { surface+=Layer(Shape.Glass(r,radius,material),clip) }
 fun liquidSelection(centerX:Float,y:Float,width:Float,height:Float,deformation:Float,top:Int,bottom:Int,rim:Int,opacity:Float=1f) { surface+=Layer(Shape.Liquid(centerX,y,width,height,deformation,top,bottom,rim,opacity),clip) }
 private fun face(size:Float,weight:MsdfWeight,rounded:Boolean=false)=when {
  rounded -> MsdfFace.rounded
  optical -> MsdfText.opticalFace(size*em,weight)
  weight!=MsdfWeight.regular && size>=1.3f && defaultFace==MsdfFace.regular -> MsdfFace.display
  else -> defaultFace
 }
 private fun inkBias(face:MsdfFace,size:Float,weight:MsdfWeight):Float {
  if (!optical) return if (weight==MsdfWeight.medium || weight==MsdfWeight.semibold) 0.008f else 0f
  val small=((12f-size)/6f).coerceIn(0f,1f)*0.004f
  return when (face) {
   MsdfFace.opticalDisplayLight -> 0.014f+small
   MsdfFace.opticalDisplayRegular -> 0.0125f+small
   MsdfFace.opticalTextRegular -> 0.0115f+small
   MsdfFace.opticalTextMedium -> 0.0085f+small
   MsdfFace.opticalTextSemibold -> 0.005f+small
   else -> when (weight) {
    MsdfWeight.light -> 0.006f+small
    MsdfWeight.regular -> 0.009f+small
    MsdfWeight.medium,MsdfWeight.semibold -> 0.013f+small
   }
  }
 }
 fun width(s:String,size:Float,rounded:Boolean=false,weight:MsdfWeight=MsdfWeight.regular)=MsdfText.measure(s,size*em,face(size,weight,rounded))
 fun label(s:String,x:Float,y:Float,size:Float,width:Float,color:Int,medium:Boolean=false,centered:Boolean=false,rounded:Boolean=false,lineCenter:Boolean=false,weight:MsdfWeight=if (medium) MsdfWeight.medium else MsdfWeight.regular) {
  if (s.isEmpty() || width<=0f || size<=0f) return
  val face=face(size,weight,rounded)
  val fontSize=size*em
  val top=if (lineCenter) y-MsdfText.lineHeight(fontSize,face)*0.5f else y
  val bias=inkBias(face,fontSize,weight)
  labels+=Text(singleLine.replace(s," "),x,top,fontSize,width,color,face,bias,centered,clip)
 }
 fun edit(s:String,x:Float,y:Float,width:Float,caret:Int,selection:Int,cursor:Boolean,size:Float=1f,color:Int=colors.editInk,caretColor:Int=colors.editCaret,selectionColor:Int=colors.editSelection,lineCenter:Boolean=false) {
  if (width<=0f || size<=0f) return
  val fontSize=size*em
  val face=face(size,MsdfWeight.regular)
  val top=if (lineCenter) y-MsdfText.lineHeight(fontSize,face)*0.5f else y
  edit=Edit(s,x,top,width,boundary(s,caret),boundary(s,selection),cursor,fontSize,color,caretColor,selectionColor,face,clip)
 }
 fun complete(suffix:String,color:Int) {
  val e=edit ?: return
  if (e.caret==e.value.length && e.selection==e.caret && suffix.isNotEmpty()) edit=e.copy(completion=suffix,completionColor=color)
 }
 fun action(target:ClickTarget,r:PanelRect) { actions+=Hit(target,r,clip) }
 fun hit(px:Float,py:Float):ClickTarget? {
  val x=(px-ox)/scale
  val y=(py-oy)/scale
  return actions.asReversed().firstOrNull { it.rect.contains(x,y) && it.clip?.contains(x,y)!=false }?.target
 }

 private fun Edit.advance(i:Int)=if (i==0) 0f else MsdfText.measure(value.substring(0,i),size,face)
 private fun Edit.shift(caretWidth:Float)=max(0f,caretWidth+1f-width)

 fun editPosition(screenX:Float):Int? {
  val e=edit ?: return null
  val px=(screenX-ox)/scale-e.x+e.shift(e.advance(e.caret))
  val value=e.value
  if (px<=0f || value.isEmpty()) return 0
  var lo=0
  var hi=value.codePointCount(0,value.length)
  while (lo<hi) {
   val mid=(lo+hi)/2
   val start=value.offsetByCodePoints(0,mid)
   val end=value.offsetByCodePoints(start,1)
   if (px<(e.advance(start)+e.advance(end))*0.5f) hi=mid else lo=mid+1
  }
  return value.offsetByCodePoints(0,lo)
 }

 private fun clipped(canvas:Render2D,r:PanelRect?,draw:Render2D.()->Unit) {
  if (r==null) draw(canvas) else canvas.clip(ox+r.x*scale,oy+r.y*scale,r.w*scale,r.h*scale,draw)
 }

 fun paint(canvas:Render2D) {
  if (alpha<=0f) return
  val scale=this.scale
  if (dimColor ushr 24>0) canvas.rect(0f,0f,canvas.width,canvas.height,opacity(dimColor,alpha))
  fun power(r:PanelRect,radius:Float)=if (radius>=min(r.w,r.h)*0.499f) 2f else 4f
  fun draw(s:Shape) {
   when (s) {
    is Shape.Shadow -> {
     val r=s.r
     canvas.shadow(ox+r.x*scale,oy+r.y*scale,r.w*scale,r.h*scale,s.radius*scale,s.sigma*scale,opacity(s.color,alpha),power(r,s.radius))
    }
    is Shape.Fill -> {
     val r=s.r
     canvas.squircle(ox+r.x*scale,oy+r.y*scale,r.w*scale,r.h*scale,s.radius*scale,opacity(s.color,alpha),power(r,s.radius))
    }
    is Shape.Line -> {
     val r=s.r
     canvas.stroke(ox+r.x*scale,oy+r.y*scale,r.w*scale,r.h*scale,s.radius*scale,s.width*scale,opacity(s.color,alpha),power(r,s.radius))
    }
    is Shape.Glass -> {
     val r=s.r
     canvas.glass(ox+r.x*scale,oy+r.y*scale,r.w*scale,r.h*scale,s.radius*scale,s.material.copy(opacity=s.material.opacity*alpha),power(r,s.radius))
    }
    is Shape.Liquid -> canvas.liquidDroplet(ox+s.centerX*scale,oy+s.y*scale,s.width*scale,s.height*scale,abs(s.deformation),s.deformation,s.top,s.bottom,s.rim,opacity=alpha*s.opacity)
    is Shape.Gradient -> {
     val r=s.r
     val t=opacity(s.top,alpha)
     val b=opacity(s.bottom,alpha)
     canvas.gradientRect(ox+r.x*scale,oy+r.y*scale,r.w*scale,r.h*scale,t,t,b,b,s.radius*scale,power(r,s.radius))
    }
   }
  }
  for ((shape,clip) in surface) clipped(canvas,clip) { draw(shape) }
  for (label in labels) {
   val color=opacity(label.color,alpha)
   if (color ushr 24==0) continue
   val value=fitText(label) ?: continue
   val offset=if (label.centered) (label.width-MsdfText.measure(value,label.size,label.face))*0.5f else 0f
   clipped(canvas,label.clip) {
    text(value,ox+(label.x+offset)*scale,oy+label.y*scale,label.size*scale,color,label.face,label.weight)
   }
  }
  val e=edit ?: return
  val caret=e.advance(e.caret)
  val sel=if (e.selection==e.caret) caret else e.advance(e.selection)
  val x=ox+e.x*scale
  val y=oy+e.y*scale
  val origin=x-e.shift(caret)*scale
  val line=MsdfText.lineHeight(e.size,e.face)*scale
  clipped(canvas,e.clip) {
   clip(x,y,e.width*scale,line) {
    if (sel!=caret) rect(origin+min(sel,caret)*scale,y,abs(sel-caret)*scale,line,opacity(e.selectionColor,alpha))
    if (e.value.isNotEmpty()) text(e.value,origin,y,e.size*scale,opacity(e.color,alpha),e.face,inkBias(e.face,e.size,MsdfWeight.regular))
    if (e.completion.isNotEmpty()) text(e.completion,origin+caret*scale,y,e.size*scale,opacity(e.completionColor,alpha),e.face,inkBias(e.face,e.size,MsdfWeight.regular))
    if (e.cursor) rect(origin+caret*scale,y,scale,line,opacity(e.caretColor,alpha))
   }
  }
 }

 companion object {
  private const val em=10f
  private val singleLine=Regex("[\r\n]+")
  private fun boundary(s:String,i:Int):Int {
   val n=i.coerceIn(0,s.length)
   return if (n>0 && n<s.length && s[n].isLowSurrogate() && s[n-1].isHighSurrogate()) n-1 else n
  }
  private fun fitText(label:Text):String? {
   val (s,_,_,size,width,_,face)=label
   return MsdfText.fit(s,size,width,face)
  }
 }
}
