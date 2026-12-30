package why.nully.cry.client.graphics.rendering.text

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.Reader
import kotlin.math.max

internal data class AtlasGlyph(val code:Int,val advance:Float,val left:Float=0f,val top:Float=0f,val right:Float=0f,val bottom:Float=0f,
 val u0:Float=0f,val v0:Float=0f,val u1:Float=0f,val v1:Float=0f)

internal fun interface GlyphSink { fun put(glyph:AtlasGlyph,x:Float,baseline:Float) }

internal class MsdfAtlas private constructor(val width:Int,val height:Int,val range:Float,val edge:Float,val pixelsPerEm:Float,val ascent:Float,val lineHeight:Float,
 private val glyphs:Map<Int,AtlasGlyph>,private val pairs:Map<Long,Float>) {
 private val replacement=glyphs[0xfffd] ?: glyphs.getValue('?'.code)
 private val space=glyphs.getValue(32)

 private fun glyph(cp:Int)=glyphs[cp] ?: if (cp==0xa0 || cp==0x202f) space else replacement
 internal fun supports(cp:Int)=cp in glyphs || cp==0xa0 || cp==0x202f
 internal fun hasInk(cp:Int)=glyph(cp).let { it.right>it.left && it.bottom>it.top }
 private fun kerning(previous:Int,next:Int)=if (previous>=0 && pairs.isNotEmpty()) pairs[key(previous,next)] ?: 0f else 0f

 fun layout(s:String,size:Float,emit:GlyphSink?=null)=layout(s,size,null,emit)

 fun layout(s:String,size:Float,fallback:MsdfAtlas?,emit:GlyphSink?):Float {
  if (s.isEmpty() || !size.isFinite() || size<=0f) return 0f
  var x=0f;var baseline=ascent;var width=0f;var previous=-1;var i=0
  while (i<s.length) {
   val cp=s.codePointAt(i)
   i+=Character.charCount(cp)
   if (cp==10 || cp==13) {
    if (cp==13 && i<s.length && s[i]=='\n') i++
    width=max(width,x);x=0f;baseline+=lineHeight;previous=-1
    continue
   }
   if (cp==9) {
    val tab=space.advance*4f
    if (tab>0f) x=(kotlin.math.floor(x/tab)+1f)*tab
    previous=-1
    continue
   }
   val g=if (supports(cp)) glyph(cp) else fallback?.glyphs?.get(cp) ?: replacement
   x+=kerning(previous,g.code)
   if (emit!=null && g.right>g.left && g.bottom>g.top) emit.put(g,x*size,baseline*size)
   x+=g.advance;previous=g.code
  }
  return max(width,x)*size
 }

 fun fit(s:String,size:Float,maxWidth:Float):String? {
  if (!size.isFinite() || size<=0f || maxWidth.isNaN() || maxWidth<0f) return null
  if (s.isEmpty()) return s
  val ellipsis=glyph('…'.code)
  val ellipsisFits=max(0f,ellipsis.advance)*size<=maxWidth
  var x=0f;var width=0f;var previous=-1;var i=0;var best=0
  val tab=space.advance*4f
  while (i<s.length) {
   val cp=s.codePointAt(i)
   i+=Character.charCount(cp)
   if (cp==10 || cp==13) {
    if (cp==13 && i<s.length && s[i]=='\n') i++
    width=max(width,x);x=0f;previous=-1
   } else if (cp==9) {
    if (tab>0f) x=(kotlin.math.floor(x/tab)+1f)*tab
    previous=-1
   } else {
    val g=glyph(cp)
    x+=kerning(previous,g.code)
    x+=g.advance;previous=g.code
   }
   if (i<s.length && ellipsisFits && max(width,x+kerning(previous,ellipsis.code)+ellipsis.advance)*size<=maxWidth) best=i
  }
  if (max(width,x)*size<=maxWidth) return s
  return if (ellipsisFits) s.substring(0,best)+"…" else null
 }

 companion object {
  private fun key(a:Int,b:Int)=(a.toLong() shl 32) or (b.toLong() and 0xffffffffL)
  private fun JsonObject.f(k:String)=get(k).asFloat.also { require(it.isFinite()) { "Invalid MSDF metric: $k" } }

  fun read(reader:Reader):MsdfAtlas {
   val json=JsonParser.parseReader(reader).asJsonObject
   val info=json.getAsJsonObject("atlas");val metrics=json.getAsJsonObject("metrics")
   require(info["type"].asString in setOf("msdf","mtsdf"))
   val width=info["width"].asInt;val height=info["height"].asInt
   val range=info.f("distanceRange");val em=metrics.f("emSize");val pixelsPerEm=info.f("size")
   require(width>0 && height>0 && range>0f && em>0f && pixelsPerEm>0f)
   val origin=info["yOrigin"]?.asString ?: "bottom"
   require(origin=="top" || origin=="bottom")
   val topDown=origin=="top"
   val sign=if (topDown) 1f else -1f
   val glyphs=HashMap<Int,AtlasGlyph>();val pairs=HashMap<Long,Float>()
   for (entry in json.getAsJsonArray("glyphs")) {
    val g=entry.asJsonObject;val cp=g["unicode"].asInt;val advance=g.f("advance")/em
    val p=g.getAsJsonObject("planeBounds");val a=g.getAsJsonObject("atlasBounds")
    glyphs[cp]=if (p==null || a==null) AtlasGlyph(cp,advance) else {
     fun v(k:String)=if (topDown) a.f(k)/height else 1f-a.f(k)/height
     AtlasGlyph(cp,advance,p.f("left")/em,sign*p.f("top")/em,p.f("right")/em,sign*p.f("bottom")/em,
      a.f("left")/width,v("top"),a.f("right")/width,v("bottom"))
    }
   }
   json.getAsJsonArray("kerning")?.forEach { entry ->
    val p=entry.asJsonObject
    pairs[key(p["unicode1"].asInt,p["unicode2"].asInt)]=p.f("advance")/em
   }
   val middle=if (info.has("distanceRangeMiddle")) info.f("distanceRangeMiddle") else 0f
   return MsdfAtlas(width,height,range,0.5f-middle/range,pixelsPerEm,-sign*metrics.f("ascender")/em,metrics.f("lineHeight")/em,glyphs,pairs)
  }
 }
}
