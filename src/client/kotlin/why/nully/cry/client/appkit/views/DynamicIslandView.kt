package why.nully.cry.client.appkit.views

import why.nully.cry.client.appkit.activity.IslandActivity
import why.nully.cry.client.appkit.activity.IslandKind
import why.nully.cry.client.appkit.activity.media.MediaTrack
import why.nully.cry.client.appkit.activity.media.MediaAction
import why.nully.cry.client.appkit.activity.media.MediaControls
import why.nully.cry.client.appkit.activity.media.NowPlaying
import why.nully.cry.client.appkit.layout.PanelRect
import why.nully.cry.client.graphics.animation.MotionClock
import why.nully.cry.client.graphics.animation.MotionSpring
import why.nully.cry.client.graphics.animation.MotionSpringStyle
import why.nully.cry.client.graphics.rendering.Render2D
import why.nully.cry.client.graphics.rendering.text.MsdfText
import why.nully.cry.client.graphics.rendering.text.MsdfWeight
import kotlin.math.min
import kotlin.math.max
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.roundToLong

internal class DynamicIslandView(private val mediaCommand:(String,MediaAction,Long)->Unit={ id,action,position ->
 NowPlaying.command(action,position,expectedTrackId=id)
}) {
 private val clock=MotionClock()
 private val width=MotionSpring.preset(74f,MotionSpringStyle.snappy,0.36f,0.02f,0.05f)
 private val height=MotionSpring.preset(17f,MotionSpringStyle.snappy,0.36f,0.02f,0.05f)
 private val presence=MotionSpring.preset(1f,MotionSpringStyle.smooth,0.27f,0.001f,0.01f)
 private val bubble=MotionSpring.preset(0f,MotionSpringStyle.smooth,0.28f,0.01f,0.04f)
 private val content=IslandCrossfade<IslandActivity> { a,b -> a.id==b.id && a.media?.id==b.media?.id }
 private val expandedSecondary=IslandCrossfade<IslandActivity> { a,b -> a.id==b.id && a.media?.id==b.media?.id }
 private val bubbleContent=IslandCrossfade<IslandActivity> { a,b -> a.id==b.id && a.media?.id==b.media?.id }
 private val lyricScroll=MotionSpring.preset(0f,MotionSpringStyle.smooth,0.40f,0.002f,0.015f)
 private var lyricTrack:String?=null
 private var lyricIndex=-1
 private var control:MusicControls?=null
 private var first=true
 private var secondary:PanelRect?=null
 var bounds:PanelRect?=null
  private set

 fun reset() {
  clock.reset()
  width.snap(74f);height.snap(17f);bubble.snap(0f);presence.snap(1f);content.reset();expandedSecondary.reset();bubbleContent.reset()
  lyricTrack=null;lyricIndex=-1;lyricScroll.snap(0f);control=null
  first=true;bounds=null;secondary=null
 }

 fun contains(x:Float,y:Float)=bounds?.contains(x,y)==true || secondary?.contains(x,y)==true

 fun click(x:Float,y:Float):Boolean {
  val target=control ?: return false
  if (!target.rect.contains(x,y)) return false
  val s=target.scale
  val px=(x-target.rect.x)/s
  val py=(y-target.rect.y)/s
  val logicalW=target.rect.w/s
  if (target.duration>0L && py in 53f..67f && px in 14f..(logicalW-14f)) {
   if (!target.controls.seek) return true
   val fraction=((px-14f)/(logicalW-28f)).coerceIn(0f,1f)
   mediaCommand(target.trackId,MediaAction.seek,(target.duration*fraction.toDouble()).roundToLong().coerceIn(0L,target.duration))
   return true
  }
  if (py !in 76f..108f) return false
  val offset=px-logicalW*0.5f
  val action=when {
   abs(offset+42f)<=17f -> MediaAction.previous
   abs(offset)<=17f -> MediaAction.playPause
   abs(offset-42f)<=17f -> MediaAction.next
   else -> return false
  }
  if (!target.controls.allows(action)) return true
  mediaCommand(target.trackId,action,0L)
  return true
 }

 private data class MusicControls(val rect:PanelRect,val scale:Float,val trackId:String,val duration:Long,val controls:MediaControls)

 fun paint(canvas:Render2D,activities:List<IslandActivity>,expanded:Boolean,showIdle:Boolean=true,now:Long=System.nanoTime()) {
  if (canvas.width<36f || canvas.height<24f) { reset();return }
  control=null
  val main=activities.firstOrNull()
  val music=main?.media
  val visible=main!=null || showIdle
  if (first && !visible) return
  val large=expanded && main!=null
  val multiple=activities.size>1
  val targetW=when {
   main==null -> 74f
   large -> if (music!=null) 246f else 208f
   music!=null -> 166f
   main.kind==IslandKind.module -> (measure(main.title,10.5f)+measure(main.value,10f)+51f).coerceIn(112f,188f)
   else -> 116f
  }
  val targetH=when {
   main==null -> 17f
   large -> if (music!=null) if (multiple) 186f else 169f else if (multiple) 88f else 73f
   music!=null -> 31f
   else -> 27f
  }
  val dt=clock.tick(now).coerceAtMost(0.2f)
  if (first) {
   width.snap(targetW);height.snap(targetH);bubble.snap(if (multiple && !large) 1f else 0f)
   first=false
  }
  val visibility=presence.step(if (visible) 1f else 0f,dt).coerceIn(0f,1f)
  if (!visible && presence.settled) { reset();return }
  content.update(main,dt)
  val next=activities.getOrNull(1)
  expandedSecondary.update(next,dt)
  if (next!=null) bubbleContent.update(next,dt) else bubbleContent.advance(dt)
  updateLyrics(music,now,dt)
  val rawW=width.step(targetW,dt).coerceIn(65f,250f)
  val rawH=height.step(targetH,dt).coerceIn(14f,190f)
  val factor=min(1f,min((canvas.width-12f)/max(240f,rawW+32f),(canvas.height-10f)/max(96f,rawH+7f))).coerceAtLeast(0.1f)
  val w=rawW*factor
  val h=rawH*factor
  val b=bubble.step(if (multiple && !large) 1f else 0f,dt).coerceIn(0f,1f)
  val bw=27f*factor*b
  val gap=5f*factor*b
  val x=(canvas.width-w-bw-gap)*0.5f
  val y=7f*factor
  val r=PanelRect(x,y,w,h)
  bounds=if (visible) r else null
  val radius=min(h*0.5f,if (h>35f*factor) 26f*factor else h*0.5f)
  surface(canvas,r,radius,visibility)
  secondary=null
  canvas.clip(r.x,r.y,r.w,r.h) {
   val blend=((h/factor-29f)/32f).coerceIn(0f,1f)
   content.paint { item,alpha ->
    val media=item.media
    if (media!=null) {
     val phase=((rawH-33f)/53f).coerceIn(0f,1f)
     if (phase<0.98f) musicCompact(this,r,media,factor,(1f-phase)*alpha*visibility,now)
     if (phase>0.02f) musicExpanded(this,r,media,factor,phase*alpha*visibility,now)
    } else {
     if (blend<0.98f) compact(this,r,item,factor,(1f-blend)*alpha*visibility)
     if (blend>0.02f) expandedContent(this,r,item,factor,blend*alpha*visibility)
    }
   }
   val rowY=if (music!=null) 173f else 73f
   if (blend>0.02f && rawH>=rowY+6f) expandedSecondary.paint { item,alpha ->
    expandedRow(this,r,item,factor,blend*alpha*visibility,rowY)
   }
   if (large && music!=null && content.currentOpacity>=0.8f && rawH>=114f && rawW>=210f) control=MusicControls(r,factor,music.id,music.durationMs,music.controls)
  }
  if (b>0f) {
   val br=PanelRect(r.right+gap,y+(max(27f*factor,h.coerceAtMost(32f*factor))-bw)*0.5f,bw,bw)
   if (multiple) secondary=br
   surface(canvas,br,bw*0.5f,b*visibility)
   if (b>0.04f) bubbleContent.paint { item,alpha ->
    icon(canvas,br.x+bw*0.5f,br.y+bw*0.5f,12f*factor*b,item,b*alpha*visibility)
   }
  } else if (next==null) bubbleContent.reset()
 }

 private fun surface(c:Render2D,r:PanelRect,radius:Float,alpha:Float) {
  c.shadow(r.x,r.y+0.9f,r.w,r.h,radius,2.4f,opacity(0x43000000,alpha),2f)
  c.roundedRect(r.x,r.y,r.w,r.h,radius,opacity(0xff080808.toInt(),alpha))
  c.stroke(r.x,r.y,r.w,r.h,radius,0.55f,opacity(0x28ffffff,alpha))
 }

 private fun compact(c:Render2D,r:PanelRect,item:IslandActivity,s:Float,alpha:Float) {
  if (alpha<=0f || r.h<19f*s) return
  val cy=r.y+r.h*0.5f
  val color=accent(item)
  icon(c,r.x+13f*s,cy,12f*s,item,alpha)
  val valueSize=if (item.kind==IslandKind.module) 9.5f else 11.5f
  val valueWidth=measure(item.value,valueSize)*s
  val vx=r.right-9f*s-valueWidth
  if (vx>r.x+25f*s) {
   label(c,item.value,vx,cy,valueSize,s,opacity(if (item.kind==IslandKind.module) color else 0xfff8f8fa.toInt(),alpha),valueWidth+1f)
   label(c,item.title,r.x+25f*s,cy,9.5f,s,opacity(0xffb7b7bd.toInt(),alpha),(vx-r.x-29f*s).coerceAtLeast(0f))
  }
 }

 private fun expandedContent(c:Render2D,r:PanelRect,item:IslandActivity,s:Float,alpha:Float) {
  if (r.h<40f*s || alpha<=0f) return
  val x=r.x+13f*s
  val y=r.y+15f*s
  val color=accent(item)
  icon(c,x+6f*s,y,13f*s,item,alpha)
  label(c,item.title,x+18f*s,y,11f,s,opacity(0xfff7f7f9.toInt(),alpha),r.w-54f*s,MsdfWeight.semibold)
  val module=item.kind==IslandKind.module
  val valueWidth=measure(item.value,if (module) 17f else 24f,MsdfWeight.medium)*s
  val detailWidth=r.w-36f*s-valueWidth
  label(c,item.detail,x,r.y+37f*s,10f,s,opacity(0xffa4a4ab.toInt(),alpha),detailWidth)
  val vx=r.right-13f*s-valueWidth
  label(c,item.value,max(x,vx),r.y+38f*s,if (module) 17f else 24f,s,opacity(color,alpha),r.right-12f*s-max(x,vx),MsdfWeight.medium)
  if (item.progress!=null && r.h>=59f*s) {
   val barW=(r.w-26f*s).coerceAtLeast(0f)
   val by=r.y+55f*s
   c.roundedRect(x,by,barW,3f*s,1.5f*s,opacity(0xff35353b.toInt(),alpha))
   val fill=barW*item.progress.coerceIn(0f,1f)
   if (fill>0f) c.roundedRect(x,by,fill,3f*s,1.5f*s,opacity(color,alpha))
  }
 }

 private fun expandedRow(c:Render2D,r:PanelRect,next:IslandActivity,s:Float,alpha:Float,rowY:Float) {
  val x=r.x+13f*s
  val cy=r.y+rowY*s
  c.roundedRect(x,r.y+(rowY-9f)*s,r.w-26f*s,0.5f*s,0.25f*s,opacity(0x30ffffff,alpha))
  icon(c,x+5f*s,cy,10f*s,next,alpha)
  val valueW=measure(next.value,9f)*s
  label(c,next.title,x+14f*s,cy,9f,s,opacity(0xffc7c7cc.toInt(),alpha),r.w-43f*s-valueW)
  label(c,next.value,r.right-13f*s-valueW,cy,9f,s,opacity(accent(next),alpha),valueW+1f)
 }

 private fun accent(item:IslandActivity)=when (item.kind) {
  IslandKind.timer -> 0xffffb343.toInt()
  IslandKind.stopwatch -> if (item.active) 0xff64db87.toInt() else 0xff8e8e93.toInt()
  IslandKind.module -> if (item.active) 0xff65d88d.toInt() else 0xff8e8e93.toInt()
  IslandKind.music -> 0xffe6e5e9.toInt()
 }

 private fun icon(c:Render2D,x:Float,y:Float,size:Float,item:IslandActivity,a:Float) {
  val color=opacity(accent(item),a)
  val k=size/12f
  val ringR=4.8f*k
  if (item.kind==IslandKind.music) {
   val track=item.media
   if (track!=null) cover(c,track,x-size*0.5f,y-size*0.5f,size,size*0.25f,a) else musicNote(c,x,y,size,color)
   return
  }
  if (item.kind==IslandKind.module) {
   c.circle(x,y,5.5f*k,opacity(accent(item),a*0.18f))
   c.stroke(x-ringR,y-ringR,ringR*2f,ringR*2f,ringR,k,color)
   if (item.active) {
    c.line(x-2.2f*k,y,x-0.4f*k,y+1.9f*k,1.1f*k,color)
    c.line(x-0.4f*k,y+1.9f*k,x+2.7f*k,y-2.0f*k,1.1f*k,color)
   } else c.line(x-2f*k,y,x+2f*k,y,1.1f*k,color)
   return
  }
  c.arc(x,y,ringR-0.5f*k,k,0f,(2.0*PI).toFloat(),opacity(accent(item),a*0.44f))
  if (item.kind==IslandKind.timer) {
   val elapsed=item.progress?.coerceIn(0f,1f) ?: 0f
   val sweep=(2.0*PI).toFloat()*(1f-elapsed)
   if (sweep>0f) c.arc(x,y,ringR-0.5f*k,k,(-PI*0.5).toFloat(),sweep,color)
  } else {
   c.arc(x,y,ringR-0.5f*k,k,0f,(2.0*PI).toFloat(),color)
   c.roundedRect(x-1.6f*k,y-6f*k,3.2f*k,0.85f*k,0.42f*k,color)
  }
  c.line(x,y,x,y-2.6f*k,k,color)
  c.line(x,y,x+2f*k,y+0.8f*k,k,color)
 }

 private fun musicCompact(c:Render2D,r:PanelRect,track:MediaTrack,s:Float,alpha:Float,now:Long) {
  if (rawContentTooSmall(r,s,alpha,23f)) return
  val cy=r.y+r.h*0.5f
  cover(c,track,r.x+6f*s,cy-10f*s,20f*s,5f*s,alpha)
  val left=r.x+32f*s
  val available=r.w-60f*s
  label(c,track.title,left,cy-4.1f*s,10f,s,opacity(0xfff1f1f4.toInt(),alpha),available,MsdfWeight.medium)
  val subtitle=track.artist.ifBlank { track.album }
  label(c,subtitle,left,cy+6.6f*s,8f,s,opacity(0xffa4a4ab.toInt(),alpha),available)
  waveform(c,r.right-19f*s,cy,track.playing,s,alpha,now)
 }

 private fun musicExpanded(c:Render2D,r:PanelRect,track:MediaTrack,s:Float,alpha:Float,now:Long) {
  if (rawContentTooSmall(r,s,alpha,60f)) return
  val x=r.x+14f*s
  val coverSize=36f*s
  val textX=x+coverSize+10f*s
  val available=r.right-textX-14f*s
  cover(c,track,x,r.y+12f*s,coverSize,9f*s,alpha)
  label(c,track.title,textX,r.y+20f*s,14f,s,opacity(0xfff7f7f9.toInt(),alpha),available,MsdfWeight.semibold)
  label(c,track.artist,textX,r.y+34f*s,10.5f,s,opacity(0xffb7b7bd.toInt(),alpha),available)
  if (track.album.isNotBlank()) label(c,track.album,textX,r.y+46f*s,8.5f,s,opacity(0xff8f8f95.toInt(),alpha),available)
  val position=track.position(now)
  val duration=track.durationMs
  val barW=(r.w-28f*s).coerceAtLeast(0f)
  if (r.h>=69f*s) {
   val by=r.y+59f*s
   c.roundedRect(x,by,barW,3f*s,1.5f*s,opacity(0xff34343b.toInt(),alpha))
   if (duration>0L) {
    val progress=(position.toDouble()/duration).coerceIn(0.0,1.0).toFloat()
    if (progress>0f) c.roundedRect(x,by,barW*progress,3f*s,1.5f*s,opacity(0xffd5d5da.toInt(),alpha))
    if (track.controls.seek) c.circle(x+barW*progress,by+1.5f*s,2.4f*s,opacity(0xfff5f5f8.toInt(),alpha))
   }
   val elapsed=formatTime(position)
   val leftTime=if (duration>0L) "-"+formatTime((duration-position).coerceAtLeast(0L)) else "--:--"
   val rightW=measure(leftTime,8.5f)*s
   label(c,elapsed,x,r.y+71f*s,8.5f,s,opacity(0xffa8a8af.toInt(),alpha),barW*0.5f)
   label(c,leftTime,r.right-14f*s-rightW,r.y+71f*s,8.5f,s,opacity(0xffa8a8af.toInt(),alpha),rightW+1f)
  }
  if (r.h>=108f*s) {
   val mid=r.x+r.w*0.5f
   val cy=r.y+92f*s
   transport(c,mid-42f*s,cy,s,MediaAction.previous,track.playing,alpha*(if (track.controls.previous) 1f else 0.30f))
   transport(c,mid,cy,s,MediaAction.playPause,track.playing,alpha*(if (track.controls.playPause) 1f else 0.30f))
   transport(c,mid+42f*s,cy,s,MediaAction.next,track.playing,alpha*(if (track.controls.next) 1f else 0.30f))
  }
  if (r.h>=160f*s) lyrics(c,r,track,position,s,alpha)
 }

 private fun rawContentTooSmall(r:PanelRect,s:Float,a:Float,minHeight:Float)=a<=0f || r.h<minHeight*s

 private fun cover(c:Render2D,track:MediaTrack,x:Float,y:Float,size:Float,radius:Float,alpha:Float) {
  val image=track.artwork
  if (image!=null) c.artwork(image,x,y,size,size,radius,alpha)
  else {
   c.gradientRect(x,y,size,size,opacity(0xff5d566d.toInt(),alpha),opacity(0xff443e52.toInt(),alpha),
    opacity(0xff2e293b.toInt(),alpha),opacity(0xff3d374b.toInt(),alpha),radius,2f)
   musicNote(c,x+size*0.5f,y+size*0.5f,size*0.6f,opacity(0xffd7d0e6.toInt(),alpha))
  }
 }

 private fun musicNote(c:Render2D,x:Float,y:Float,size:Float,color:Int) {
  val k=size/12f
  c.line(x+3.1f*k,y-4f*k,x+3.1f*k,y+2.6f*k,1.3f*k,color)
  c.line(x+3.1f*k,y-4f*k,x-1.6f*k,y-2.8f*k,1.6f*k,color)
  c.line(x-1.6f*k,y-2.8f*k,x-1.6f*k,y+3.8f*k,1.3f*k,color)
  c.circle(x+1.6f*k,y+2.6f*k,1.7f*k,color)
  c.circle(x-3.1f*k,y+3.8f*k,1.7f*k,color)
 }

 private fun waveform(c:Render2D,x:Float,y:Float,playing:Boolean,s:Float,alpha:Float,now:Long) {
  val phase=(now%1_500_000_000L).toDouble()/1_500_000_000L*PI*2
  for (i in 0..4) {
   val envelope=if (playing) 3.4f+5.4f*(0.5f+0.5f*sin(phase+i*1.17).toFloat()) else 2f
   val h=envelope*s
   val bx=x+(i-2)*3f*s
   c.roundedRect(bx-0.8f*s,y-h*0.5f,1.6f*s,h,0.8f*s,opacity(0xffcdccd2.toInt(),alpha))
  }
 }

 private fun transport(c:Render2D,x:Float,y:Float,s:Float,action:MediaAction,playing:Boolean,a:Float) {
  val color=opacity(0xfff5f5f8.toInt(),a)
  if (action==MediaAction.playPause) {
   c.circle(x,y,15f*s,opacity(0xfff1f1f4.toInt(),a))
   val dark=opacity(0xff141416.toInt(),a)
   if (playing) {
    c.roundedRect(x-4f*s,y-5.3f*s,2.7f*s,10.6f*s,0.8f*s,dark)
    c.roundedRect(x+1.3f*s,y-5.3f*s,2.7f*s,10.6f*s,0.8f*s,dark)
   } else triangle(c,x+0.9f*s,y,5.6f*s,1f,dark)
  } else {
   val dir=if (action==MediaAction.previous) -1f else 1f
   triangle(c,x-4f*s*dir,y,4.7f*s,dir,color)
   triangle(c,x+4f*s*dir,y,4.7f*s,dir,color)
  }
 }

 private fun triangle(c:Render2D,x:Float,y:Float,r:Float,dir:Float,color:Int) {
  val base=x-dir*r*0.75f
  val tip=x+dir*r
  val stroke=r*0.70f
  c.line(base,y-r*0.70f,tip,y,stroke,color)
  c.line(tip,y,base,y+r*0.70f,stroke,color)
  c.line(base,y-r*0.70f,base,y+r*0.70f,stroke,color)
 }

 private fun updateLyrics(track:MediaTrack?,now:Long,dt:Float) {
  if (track==null || track.lyrics.isEmpty()) {
   lyricTrack=null;lyricIndex=-1;lyricScroll.snap(0f);return
  }
  val index=activeLyric(track,track.position(now))
  val destination=index.coerceAtLeast(0).toFloat()
  if (lyricTrack!=track.id || abs(lyricScroll.value-destination)>4f) lyricScroll.snap(destination)
  else lyricScroll.step(destination,dt)
  lyricTrack=track.id;lyricIndex=index
 }

 private fun activeLyric(track:MediaTrack,position:Long):Int {
  var lo=0;var hi=track.lyrics.size
  while (lo<hi) {
   val mid=(lo+hi) ushr 1
   if (track.lyrics[mid].atMs<=position) lo=mid+1 else hi=mid
  }
  return lo-1
 }

 private fun lyrics(c:Render2D,r:PanelRect,track:MediaTrack,position:Long,s:Float,a:Float) {
  val x=r.x+14f*s
  val w=r.w-28f*s
  val top=r.y+112f*s
  c.roundedRect(x,top,w,0.6f*s,0.3f*s,opacity(0x24ffffff,a))
  if (track.lyrics.isEmpty()) {
   label(c,"No synced lyrics",x,r.y+133f*s,10f,s,opacity(0xff8e8e93.toInt(),a),w)
   label(c,"Add a local LRC file",x,r.y+147f*s,8.5f,s,opacity(0xff626268.toInt(),a),w)
   return
  }
  val index=if (lyricTrack==track.id) lyricIndex else activeLyric(track,position)
  val scroll=if (lyricTrack==track.id) lyricScroll.value.coerceIn(0f,track.lyrics.lastIndex.toFloat()) else index.coerceAtLeast(0).toFloat()
  c.clip(x,top+3f*s,w,46f*s) {
   val center=scroll.toInt()
   for (i in max(0,center-2)..min(track.lyrics.lastIndex,center+2)) {
    val distance=i-scroll
    val cy=r.y+(137f+distance*14f)*s
    val active=if (index<0) 0f else (1f-abs(distance)).coerceIn(0f,1f)
    val color=blend(0xff77777f.toInt(),0xfff7f7f9.toInt(),active)
    val edge=(1f-(abs(distance)-1f).coerceIn(0f,1f)).coerceIn(0f,1f)
    if (edge>0.01f) label(this,track.lyrics[i].text,x,cy,11f,s,opacity(color,a*edge),w,MsdfWeight.medium)
   }
  }
 }

 private fun formatTime(millis:Long):String {
  val total=millis.coerceAtLeast(0L)/1000L
  val hours=total/3600L
  val minutes=(total/60L)%60L
  val seconds=(total%60L).toString().padStart(2,'0')
  return if (hours>0L) "$hours:${minutes.toString().padStart(2,'0')}:$seconds" else "$minutes:$seconds"
 }

 private fun measure(text:String,size:Float,weight:MsdfWeight=MsdfWeight.regular)=MsdfText.measure(text,size,MsdfText.opticalFace(size,weight))
 private fun label(c:Render2D,text:String,x:Float,cy:Float,size:Float,s:Float,color:Int,maxWidth:Float,weight:MsdfWeight=MsdfWeight.regular) {
  if (text.isEmpty() || maxWidth<s*3f) return
  val face=MsdfText.opticalFace(size,weight)
  val em=size*s
  val value=MsdfText.fit(text,em,maxWidth,face) ?: return
  c.text(value,x,cy-MsdfText.lineHeight(em,face)*0.5f,em,color,face,0.006f)
 }
}


private class IslandCrossfade<T:Any>(private val same:(T,T)->Boolean) {
 data class Layer<T>(val value:T,var weight:Float)
 private val spring=MotionSpring.preset(1f,MotionSpringStyle.smooth,0.27f,0.001f,0.01f)
 private val outgoing=ArrayList<Layer<T>>(3)
 private var current:T?=null
 private var start=1f
 private var initialized=false
 val currentOpacity:Float get()=if (current==null) 0f else start+(1f-start)*spring.progress

 fun reset() {
  current=null;outgoing.clear();start=1f;initialized=false;spring.snap(1f)
 }

 fun update(value:T?,dt:Float) {
  val previous=current
  if (!initialized) {
   current=value;initialized=true
  } else if (previous==null && value==null || previous!=null && value!=null && same(previous,value)) {
   current=value
  } else {
   val progress=spring.progress
   val previousAlpha=start+(1f-start)*progress
   var nextAlpha=0f
   var index=0
   while (index<outgoing.size) {
    val layer=outgoing[index]
    layer.weight*=1f-progress
    if (value!=null && same(layer.value,value)) {
     nextAlpha+=layer.weight;outgoing.removeAt(index)
    } else if (layer.weight<0.002f) {
     outgoing.removeAt(index)
    } else index++
   }
   if (previous!=null && previousAlpha>=0.002f) outgoing.add(Layer(previous,previousAlpha))
   if (outgoing.size>3) {
    var weakest=0
    for (i in 1 until outgoing.size) if (outgoing[i].weight<outgoing[weakest].weight) weakest=i
    outgoing.removeAt(weakest)
   }
   current=value;start=nextAlpha.coerceIn(0f,1f);spring.snap(0f)
  }
  advance(dt)
 }

 fun advance(dt:Float) {
  spring.step(1f,dt)
  if (spring.settled) { outgoing.clear();start=1f }
 }

 inline fun paint(draw:(T,Float)->Unit) {
  val progress=spring.progress
  for (i in outgoing.indices) {
   val layer=outgoing[i]
   val alpha=layer.weight*(1f-progress)
   if (alpha>=0.002f) draw(layer.value,alpha)
  }
  current?.let {
   val alpha=start+(1f-start)*progress
   if (alpha>=0.002f) draw(it,alpha)
  }
 }
}
