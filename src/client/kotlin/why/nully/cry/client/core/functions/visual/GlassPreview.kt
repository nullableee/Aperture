package why.nully.cry.client.core.functions.visual

import com.mojang.blaze3d.platform.InputConstants
import meteordevelopment.orbit.EventHandler
import net.minecraft.client.Minecraft
import why.nully.cry.client.appkit.windows.ClickGuiScreen
import why.nully.cry.client.core.events.EventRender2D
import why.nully.cry.client.core.functions.Category
import why.nully.cry.client.core.functions.Function
import why.nully.cry.client.core.settings.BooleanSetting
import why.nully.cry.client.core.settings.ChoiceOption
import why.nully.cry.client.core.settings.ChoiceSetting
import why.nully.cry.client.core.settings.ColorSetting
import why.nully.cry.client.core.settings.FloatSetting
import why.nully.cry.client.graphics.materials.GlassMaterial
import why.nully.cry.client.graphics.rendering.Render2D
import kotlin.math.min

class GlassPreview:Function("GlassPreview",Category.visual,"Preview the Liquid Glass material",defaultKey=InputConstants.KEY_F8) {
 private val mode=setting(ChoiceSetting("mode","Material",when {
  java.lang.Boolean.getBoolean("aperture.previewGlass") -> "controls"
  java.lang.Boolean.getBoolean("aperture.previewBlur") -> "blur"
  else -> "regular"
 },listOf(ChoiceOption("regular","Regular"),ChoiceOption("clear","Clear"),ChoiceOption("blur","Blur"),ChoiceOption("controls","Controls")),"Select the preview material"))
 private val radius=setting(FloatSetting("radius","Corner radius",18f,0f,64f,1f,"Shape curvature in GUI units"))
 private val opacity=setting(FloatSetting("opacity","Opacity",1f,0f,1f,0.05f,"Material opacity"))
 private val refraction=setting(FloatSetting("refraction","Refraction",6f,0f,48f,0.5f,"Light bending at the material edge")) { mode.value!="blur" }
 private val bevel=setting(FloatSetting("bevel","Bevel",13f,0f,64f,0.5f,"Optical depth of the material")) { mode.value!="blur" }
 private val adaptive=setting(BooleanSetting("adaptive","Scale with size",true,"Scale optical depth and refraction with the shape")) { mode.value!="blur" }
 private val gyro=setting(BooleanSetting("gyro","Gyroscope",true,"Move edge highlights with the camera")) { mode.value!="blur" }
 private val tint=setting(ColorSetting("tint","Glass tint",GlassMaterial.regular.tint,listOf(0x00000000,0x405e748d,0x406d5789,0x40567b73,0x60885742,0x90232931.toInt()),"Tint applied to the blurred backdrop")) { mode.value!="blur" }

 @EventHandler private fun render(event:EventRender2D) {
  if (Minecraft.getInstance().gui.screen() is ClickGuiScreen) return
  val canvas=event.canvas
  if (mode.value=="controls") return drawControls(canvas)
  val width=min(420f,canvas.width*0.72f)
  val height=min(240f,canvas.height*0.66f)
  if (width<20f || height<20f) return
  val x=(canvas.width-width)*0.5f
  val y=(canvas.height-height)*0.5f
  val style=when (mode.value) {
   "blur" -> GlassMaterial.blur.copy(opacity=opacity.value)
   "clear" -> material(GlassMaterial.clear,width,height)
   else -> material(GlassMaterial.regular,width,height)
  }
  canvas.glass(x,y,width,height,radius.value,style,4f)
 }

 private fun material(preset:GlassMaterial,width:Float,height:Float):GlassMaterial {
  val custom=preset.copy(tint=tint.value,opacity=opacity.value,refraction=refraction.value,bevel=bevel.value,gyro=if (gyro.value) 1f else 0f)
  return if (adaptive.value) custom.forSize(width,height) else custom
 }

 private fun drawControls(canvas:Render2D) {
  val width=min(224f,canvas.width-20f)
  if (width<136f || canvas.height<84f) return
  val height=68f
  val control=50f
  val panel=width-control-10f
  canvas.translate((canvas.width-width)*0.5f,(canvas.height-height)*0.5f) {
   glass(0f,0f,panel,height,radius.value,material(GlassMaterial.regular,panel,height))
   glass(panel+10f,(height-control)*0.5f,control,control,radius.value,material(GlassMaterial.clear,control,control),2f)
   val alpha=opacity.value
   stroke(panel+10f+(control-14f)*0.5f,(height-14f)*0.5f,14f,14f,7f,1.5f,(217*alpha).toInt().shl(24) or 0xffffff)
   circle(panel+10f+control*0.5f,height*0.5f,2.1f,(230*alpha).toInt().shl(24) or 0xffffff)
  }
 }
}
