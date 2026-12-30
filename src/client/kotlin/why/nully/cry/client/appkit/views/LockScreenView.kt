package why.nully.cry.client.appkit.views

import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.core.config.Appearance
import why.nully.cry.client.core.config.GlassPreference
import why.nully.cry.client.graphics.animation.MotionClock
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.MotionSpringStyle
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.graphics.rendering.text.MsdfText
import why.nully.cry.client.graphics.rendering.text.MsdfWeight
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal enum class LockAction { singleplayer,multiplayer,realms,options,vanilla,quit }

internal data class LockScreenLayout(val width:Float,val height:Float,val scale:Float,val multiplayerRows:Int,val realmsRows:Int,val escapeWidth:Float,val quitWidth:Float) {
 private val multiplayerOffset=reasonHeight(multiplayerRows)
 private val contentHeight=153f+multiplayerOffset+reasonHeight(realmsRows)
 private val top=(height*.53f-contentHeight*scale*.5f).coerceIn(3f*scale,(height-(contentHeight+39f)*scale).coerceAtLeast(3f*scale))
 val titleY=top+20f*scale
 val centerX=width*.5f
 private fun rect(x:Float,y:Float,w:Float,h:Float)=PanelRect(centerX+x*scale,top+y*scale,w*scale,h*scale)
 fun target(action:LockAction)=when(action) {
  LockAction.singleplayer -> rect(-104f,48f,208f,29f)
  LockAction.multiplayer -> rect(-104f,85f,208f,29f)
  LockAction.realms -> rect(-104f,128f+multiplayerOffset,100f,25f)
  LockAction.options -> rect(4f,128f+multiplayerOffset,100f,25f)
  LockAction.vanilla -> PanelRect(8f*scale,height-28f*scale,escapeWidth*scale,21f*scale)
  LockAction.quit -> PanelRect(width-(8f+quitWidth)*scale,height-28f*scale,quitWidth*scale,21f*scale)
 }
 fun reason(action:LockAction)=when(action) {
  LockAction.multiplayer -> rect(-104f,119f,208f,10f*multiplayerRows)
  LockAction.realms -> rect(-104f,158f+multiplayerOffset,208f,10f*realmsRows)
  else -> null
 }
 fun hit(x:Float,y:Float)=LockAction.entries.firstOrNull { target(it).contains(x,y) }
 fun crop(sourceW:Int,sourceH:Int):PanelRect {
  val ratio=(width/height.coerceAtLeast(1f))/(sourceW.toFloat()/sourceH)
  val w=min(1f,ratio);val h=min(1f,1f/ratio)
  return PanelRect((1f-w)*.5f,(1f-h)*.5f,w,h)
 }
 companion object {
  private fun reasonHeight(rows:Int)=if (rows==0) 0f else 5f+10f*rows
  fun fit(w:Float,h:Float,multiplayerRows:Int,realmsRows:Int,escapeWidth:Float,quitWidth:Float)=LockScreenLayout(w,h,
   minOf(1.05f,(h-4f).coerceAtLeast(1f)/(198f+reasonHeight(multiplayerRows)+reasonHeight(realmsRows)),(w-4f).coerceAtLeast(1f)/maxOf(224f,escapeWidth+quitWidth+24f)),multiplayerRows,realmsRows,escapeWidth,quitWidth)
 }
}

internal class LockScreenView {
 private val clock=MotionClock()
 private val hovers=LockAction.entries.associateWith { MotionSpring.preset(0f,MotionSpringStyle.smooth,.22f) }
 private var layout:LockScreenLayout?=null
 private var multiplayerReason:String?=null
 private var realmsReason:String?=null
 private var escapeWidth=98f
 private var quitWidth=47f
 private var escapeLabel=""
 private var quitLabel=""
 private var multiplayerLines=emptyList<String>()
 private var realmsLines=emptyList<String>()
 var hovered:LockAction?=null
  private set

 fun frame(width:Int,height:Int,x:Float,y:Float,focus:LockAction?,multiplayer:String?,realms:String?,escape:String,quit:String,now:Long=System.nanoTime()):LockScreenLayout {
  val dt=clock.tick(now).coerceAtMost(.1f)
  if (multiplayerReason!=multiplayer || realmsReason!=realms) {
   multiplayerReason=multiplayer;realmsReason=realms
   multiplayerLines=wrap(multiplayer)
   realmsLines=if (realms==multiplayer) emptyList() else wrap(realms)
  }
  if (escapeLabel!=escape || quitLabel!=quit) {
   escapeLabel=escape;quitLabel=quit
   val face=MsdfText.opticalFace(9.6f,MsdfWeight.regular)
   escapeWidth=(MsdfText.measure(escape,9.6f,face)+14f).coerceIn(28f,132f)
   quitWidth=(MsdfText.measure(quit,9.6f,face)+14f).coerceIn(28f,132f)
  }
  val l=LockScreenLayout.fit(width.toFloat(),height.toFloat(),multiplayerLines.size,realmsLines.size,escapeWidth,quitWidth)
  layout=l;hovered=l.hit(x,y)
  val selected=focus ?: hovered
  for ((a,spring) in hovers) spring.step(if (a==selected && enabled(a)) 1f else 0f,dt)
  return l
 }
 fun hit(x:Float,y:Float)=layout?.hit(x,y)
 private fun enabled(a:LockAction)=when(a) {
  LockAction.multiplayer -> multiplayerReason==null
  LockAction.realms -> realmsReason==null
  else -> true
 }

 fun paint(c:Render2D,labelFor:(LockAction)->String,focus:LockAction?,appearance:Appearance,glass:GlassPreference) {
  val l=layout ?: LockScreenLayout.fit(c.width,c.height,multiplayerLines.size,realmsLines.size,escapeWidth,quitWidth)
  val s=l.scale;val cx=l.centerX;val dark=appearance==Appearance.dark
  c.shadow(cx-78f*s,l.titleY-13f*s,156f*s,26f*s,13f*s,21f*s,0x6409161e)
  wordmark(c,l)
  val footer=64f*s
  c.gradientRect(0f,c.height-footer,c.width,footer,0x00101920,0x00101920,0x68101920,0x68101920)
  val primary=listOf(LockAction.singleplayer,LockAction.multiplayer)
  c.refreshBackdrop()
  for (a in primary) {
   val r=l.target(a);val accent=a==LockAction.singleplayer;val on=enabled(a)
   val tint=when {
    !on -> if (dark) 0xa92b3440.toInt() else 0xb3cad1d6.toInt()
    accent -> if (dark) 0xb52c6199.toInt() else 0xc13c70ab.toInt()
    dark -> 0x991a2530.toInt()
    else -> 0xb9e8edf1.toInt()
   }
   val material=GlassMaterial.clear.copy(tint=tint,opacity=1f,clarity=.52f,luminance=if (dark || accent) .71f else 1.07f,
    refraction=4.2f*s,bevel=8.5f*s,dispersion=.09f,adaptiveContrast=if (dark || accent) .52f else 0f,gloss=.62f,thickness=.78f,shadow=.24f,gyro=0f)
   c.glass(r.x,r.y,r.w,r.h,11f*s,if (glass==GlassPreference.liquid) material else material.frosted())
  }
  for (a in LockAction.entries) {
   val r=l.target(a);val on=enabled(a);val hot=hovers.getValue(a).progress
   val major=a in primary;val accent=a==LockAction.singleplayer
   val fg=if (major && !dark && !accent) if (on) 0xff172332.toInt() else 0xff334353.toInt()
    else if (!on) 0xffc7cdd2.toInt() else if (major) 0xfff8fbff.toInt() else 0xfff1f3f6.toInt()
   if (major) {
    c.stroke(r.x,r.y,r.w,r.h,11f*s,.65f*s,if (accent) 0x77d6e8ff else if (dark) 0x55ffffff else 0x88ffffff.toInt(),4f)
    if (hot>.001f) c.squircle(r.x,r.y,r.w,r.h,11f*s,alpha(if (dark || accent) 0x1bffffff else 0x100b1b2c,hot))
    val y=r.y+r.h*.5f
    glyph(c,a,r.x+17f*s,y,s,fg)
    centered(c,labelFor(a),cx,y,12f*s,r.w-56f*s,fg,MsdfWeight.regular,dark || accent)
    c.line(r.right-18f*s,y-3f*s,r.right-15f*s,y,1.3f*s,fg)
    c.line(r.right-15f*s,y,r.right-18f*s,y+3f*s,1.3f*s,fg)
   } else if (a==LockAction.realms || a==LockAction.options) {
    c.shadow(r.x+5f*s,r.y+4f*s,r.w-10f*s,r.h-8f*s,8f*s,9f*s,0x5809141f)
    if (hot>.001f) c.roundedRect(r.x,r.y,r.w,r.h,9f*s,alpha(0x20ffffff,hot))
    glyph(c,a,r.x+13f*s,r.y+r.h*.5f,s*.84f,fg)
    centered(c,labelFor(a),r.x+(r.w+18f*s)*.5f,r.y+r.h*.5f,10.5f*s,r.w-24f*s,fg,MsdfWeight.medium,true)
   } else {
    val text=labelFor(a);val size=9.6f*s
    val face=MsdfText.opticalFace(size,MsdfWeight.regular)
    val tw=min(r.w-14f*s,MsdfText.measure(text,size,face))
    val x=r.x+r.w*.5f
    if (hot>.001f) c.roundedRect(x-tw*.5f-5f*s,r.y+2f*s,tw+10f*s,r.h-4f*s,7f*s,alpha(0x20ffffff,hot))
    centered(c,text,x,r.y+r.h*.5f,size,tw,if (hot>.5f) 0xfff8faff.toInt() else 0xffcfd6dd.toInt(),MsdfWeight.regular,true)
   }
   if (focus==a) c.stroke(r.x-1.6f*s,r.y-1.6f*s,r.w+3.2f*s,r.h+3.2f*s,(if (major) 12.6f else 10f)*s,1.25f*s,0xffd2ecff.toInt(),4f)
  }
  for ((a,lines) in listOf(LockAction.multiplayer to multiplayerLines,LockAction.realms to realmsLines)) {
   if (lines.isEmpty()) continue
   val r=l.reason(a) ?: continue
   c.shadow(r.x,r.y,r.w,r.h,5f*s,8f*s,0x6008121e)
   for ((i,line) in lines.withIndex()) centered(c,line,cx,r.y+(i+.5f)*10f*s,8.5f*s,r.w-4f*s,0xffffded1.toInt(),MsdfWeight.medium,true)
  }
 }

 private fun wordmark(c:Render2D,l:LockScreenLayout) {
  val s=l.scale;val size=30f*s;val face=MsdfText.opticalFace(size,MsdfWeight.light)
  val width=MsdfText.measure("Aperture",size,face);val x=l.centerX-(width+31f*s)*.5f+11f*s;val y=l.titleY
  val color=0xfff6f7fa.toInt();val radius=11.2f*s
  c.arc(x,y,radius,1.15f*s,0f,6.283185f,color)
  for (i in 0..5) {
   val a=i*1.0471976f-.26f
   c.line(x+cos(a)*radius*.87f,y+sin(a)*radius*.87f,x+cos(a+1.37f)*radius*.39f,y+sin(a+1.37f)*radius*.39f,1.45f*s,color)
  }
  centered(c,"Aperture",x+20f*s+width*.5f,y,size,l.width-38f*s,color,MsdfWeight.light,true)
 }

 private fun glyph(c:Render2D,action:LockAction,x:Float,y:Float,k:Float,fg:Int) {
  fun line(ax:Float,ay:Float,bx:Float,by:Float,t:Float=1.2f)=c.line(x+ax*k,y+ay*k,x+bx*k,y+by*k,t*k,fg)
  fun dot(ax:Float,ay:Float,r:Float)=c.circle(x+ax*k,y+ay*k,r*k,fg)
  fun arc(ax:Float,ay:Float,r:Float,t:Float,start:Float,sweep:Float)=c.arc(x+ax*k,y+ay*k,r*k,t*k,start,sweep,fg)
  when(action) {
   LockAction.singleplayer -> { line(-3.8f,-5.7f,5.4f,0f,1.55f);line(5.4f,0f,-3.8f,5.7f,1.55f);line(-3.8f,5.7f,-3.8f,-5.7f,1.55f) }
   LockAction.multiplayer -> {
    dot(-2.7f,-3.5f,2.1f);dot(3.9f,-2.8f,1.75f)
    arc(-2.7f,4.7f,4.1f,1.45f,3.141593f,3.141593f);arc(3.9f,4.7f,3.4f,1.35f,3.8f,2.48f)
   }
   LockAction.realms -> {
    arc(0f,0f,6.4f,1.2f,0f,6.283185f)
    c.stroke(x-2.9f*k,y-6.4f*k,5.8f*k,12.8f*k,2.9f*k,1.05f*k,fg)
    line(-6.2f,0f,6.2f,0f,1.1f)
   }
   LockAction.options -> {
    arc(0f,0f,3.95f,2.2f,0f,6.283185f)
    for (i in 0..7) {
     val a=i*.7853982f;line(4.3f*cos(a),4.3f*sin(a),6.2f*cos(a),6.2f*sin(a),1.85f)
    }
   }
   else -> {}
  }
 }

 private fun wrap(value:String?):List<String> {
  if (value.isNullOrBlank()) return emptyList()
  val size=8.5f;val face=MsdfText.opticalFace(size,MsdfWeight.medium)
  val lines=ArrayList<String>()
  var rest=value.trim()
  while (rest.isNotEmpty()) {
   if (MsdfText.measure(rest,size,face)<=200f) { lines.add(rest);break }
   var end=0;var space=0
   while (end<rest.length) {
    val next=end+Character.charCount(rest.codePointAt(end))
    if (MsdfText.measure(rest.substring(0,next),size,face)>200f && end>0) break
    if (rest[end].isWhitespace()) space=end
    end=next
   }
   if (space>0) end=space
   lines.add(rest.substring(0,end).trim());rest=rest.substring(end).trimStart()
  }
  return lines
 }
 private fun centered(c:Render2D,value:String,x:Float,y:Float,size:Float,max:Float,color:Int,weight:MsdfWeight,shadow:Boolean=false) {
  if (max<=0f || size<=0f) return
  val face=MsdfText.opticalFace(size,weight);val nominal=MsdfText.measure(value,size,face)
  val actual=if (nominal>max) size*max/nominal else size
  val left=x-MsdfText.measure(value,actual,face)*.5f;val top=y-MsdfText.lineHeight(actual,face)*.5f
  if (shadow) c.text(value,left,top+min(.7f,actual*.065f),actual,0xa6000000.toInt(),face)
  c.text(value,left,top,actual,color,face)
 }
 private fun alpha(color:Int,amount:Float)=((color ushr 24)*amount.coerceIn(0f,1f)).toInt().shl(24) or (color and 0xffffff)
}
