package why.nully.cry.client.graphics.materials

class GlassSettings internal constructor(preset:GlassMaterial) {
 var tint=preset.tint
 var saturation=preset.saturation
 var luminance=preset.luminance
 var opacity=preset.opacity
 var clarity=preset.clarity
 var edge=preset.edge
 var refraction=preset.refraction
 var dispersion=preset.dispersion
 var bevel=preset.bevel
 var fresnel=preset.fresnel
 var ambientMix=preset.ambientMix
 var adaptiveContrast=preset.adaptiveContrast
 var gloss=preset.gloss
 var shadow=preset.shadow
 var mode=preset.mode
 var gyro=preset.gyro
 var thickness=preset.thickness

 internal fun build()=GlassMaterial(tint,saturation,luminance,opacity,clarity,edge,refraction,dispersion,bevel,fresnel,ambientMix,adaptiveContrast,gloss,shadow,mode,gyro,thickness)
}
