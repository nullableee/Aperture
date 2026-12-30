package why.nully.cry.client.graphics.materials

enum class GlassMode(val value: Float) { regular(0f), clear(1f), blur(2f) }

data class GlassMaterial @JvmOverloads constructor(
 val tint: Int=0x303B4B61,
 val saturation: Float=0.78f,
 val luminance: Float=0.94f,
 val opacity: Float=1.00f,
 val clarity: Float=0.06f,
 val edge: Float=0.30f,
 val refraction: Float=6f,
 val dispersion: Float=0.20f,
 val bevel: Float=13f,
 val fresnel: Float=0.55f,
 val ambientMix: Float=0.40f,
 val adaptiveContrast: Float=0.70f,
 val gloss: Float=0.66f,
 val shadow: Float=0.21f,
 val mode: GlassMode=GlassMode.regular,
 val gyro: Float=1f,
 val thickness:Float=.78f
) {
 init {
  require(saturation in 0f..2f && luminance in 0f..2f)
  require(opacity in 0f..1f && clarity in 0f..1f && edge in 0f..1f)
  require(refraction in 0f..48f && bevel in 0f..64f && gyro in 0f..1f)
  require(dispersion in 0f..1f && fresnel in 0f..1f && thickness in 0f..1f)
  require(ambientMix in 0f..1f && adaptiveContrast in 0f..1f && gloss in 0f..1f && shadow in 0f..1f)
 }

 fun frosted()=copy(clarity=0f,edge=0f,refraction=0f,dispersion=0f,bevel=0f,fresnel=0f,ambientMix=0f,gloss=0f,shadow=0f,gyro=0f,mode=GlassMode.regular,thickness=0f)

 fun forSize(width:Float,height:Float,reference:Float=64f):GlassMaterial {
  require(width.isFinite() && height.isFinite() && reference.isFinite() && width>0f && height>0f && reference>0f)
  val scale=minOf(width,height)/reference
  return copy(refraction=(refraction*scale).coerceIn(0f,48f),bevel=(bevel*scale).coerceIn(0f,64f))
 }

 companion object {
  val blur=GlassMaterial(tint=0,saturation=1f,luminance=1f,opacity=1f,clarity=0f,edge=0f,refraction=0f,dispersion=0f,bevel=0f,fresnel=0f,ambientMix=0f,adaptiveContrast=0f,gloss=0f,shadow=0f,mode=GlassMode.blur,thickness=0f)
  val regular=GlassMaterial()
  val clear=GlassMaterial(tint=0x103B4B61,saturation=0.98f,luminance=0.98f,clarity=0.88f,edge=0.35f,refraction=8f,dispersion=0.23f,bevel=15f,fresnel=0.65f,ambientMix=0.18f,adaptiveContrast=0.24f,gloss=0.85f,shadow=0.12f,mode=GlassMode.clear,thickness=.95f)
 }
}

data class GlassDraw @JvmOverloads constructor(
 val x: Float,
 val y: Float,
 val width: Float,
 val height: Float,
 val radius: Float,
 val material: GlassMaterial=GlassMaterial.regular,
 val power: Float=4f,
 val blurMultiplier:Float?=null
)
