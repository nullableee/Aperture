package why.nully.cry.client.graphics.rendering.text

import net.minecraft.resources.Identifier
import net.minecraft.server.packs.resources.ResourceManager
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.EnumMap

enum class MsdfFace(internal val asset:String) {
 regular("sf-pro"),display("sf-pro-display-regular"),rounded("sf-pro-rounded-regular"),
 opticalDisplayRegular("sf-pro-optical-display-regular"),opticalDisplayLight("sf-pro-display-light"),
 opticalTextRegular("sf-pro-text-regular"),opticalTextMedium("sf-pro-text-medium"),opticalTextSemibold("sf-pro-text-semibold"),widgetSymbols("widget-symbols");

 internal val optical:Boolean get()=ordinal in opticalDisplayRegular.ordinal..opticalTextSemibold.ordinal
}

enum class MsdfWeight { light,regular,medium,semibold }

internal data class TextRun(val text:String,val x:Float,val y:Float,val size:Float,val color:Int,val weight:Float)

object MsdfText {
 private val atlases=EnumMap<MsdfFace,MsdfAtlas>(MsdfFace::class.java)
 private var resources:ResourceManager?=null
 private val available=EnumMap<MsdfFace,Boolean>(MsdfFace::class.java)
 internal fun open(face:MsdfFace,ext:String):InputStream {
  val name=face.asset+"."+ext
  for (dir in listOf("msdf","font")) {
   val path="$dir/$name"
   resources?.getResource(Identifier.fromNamespaceAndPath("aperture",path))?.orElse(null)?.open()?.let { return it }
   MsdfText::class.java.getResourceAsStream("/assets/aperture/$path")?.let { return it }
  }
  throw FileNotFoundException("Missing Aperture MSDF asset: $name")
 }
 @Synchronized internal fun atlas(face:MsdfFace)=atlases.getOrPut(face) { open(face,"json").bufferedReader().use(MsdfAtlas::read) }
 @Synchronized internal fun resources(value:ResourceManager?) {
  if (resources!==value) { resources=value;atlases.clear();available.clear() }
 }
 @Synchronized fun opticalFace(size:Float,weight:MsdfWeight=MsdfWeight.regular):MsdfFace {
  val display=size>=12f
  val face=if (display) {
   if (weight==MsdfWeight.light) MsdfFace.opticalDisplayLight else MsdfFace.opticalDisplayRegular
  } else when (weight) {
   MsdfWeight.light,MsdfWeight.regular -> MsdfFace.opticalTextRegular
   MsdfWeight.medium -> MsdfFace.opticalTextMedium
   MsdfWeight.semibold -> MsdfFace.opticalTextSemibold
  }
  val exists=available.getOrPut(face) {
   try { open(face,"json").use {};open(face,"png").use {};true } catch (_:FileNotFoundException) { false }
  }
  return if (exists) face else if (display) MsdfFace.display else MsdfFace.regular
 }
 fun measure(text:String,size:Float,face:MsdfFace=MsdfFace.regular)=atlas(face).layout(text,size)
 fun fit(text:String,size:Float,maxWidth:Float,face:MsdfFace=MsdfFace.regular):String?=atlas(face).fit(text,size,maxWidth)
 fun lineHeight(size:Float,face:MsdfFace=MsdfFace.regular)=atlas(face).lineHeight*size
}
