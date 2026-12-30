package why.nully.cry.client.appkit.windows

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component
import why.nully.cry.client.core.bindings.FunctionBindings
import why.nully.cry.client.core.functions.Function

/** Owns binding labels and the keyboard/mouse capture state for the control window. */
internal class ClickGuiBindingController(
 entries:List<Function>,
 private val bindings:FunctionBindings,
 private val launcher:Function,
 private val onCaptureFinished:() -> Unit
) {
 private val labels=entries.associateWithTo(LinkedHashMap(),::label)
 val keys:Map<Function,String> get()=labels
 var capturing:Function?=null
 var closeOnRelease:Int?=null

 fun isLauncher(key:InputConstants.Key)=key==bindings[launcher]

 private fun label(fn:Function):String {
  val key=bindings[fn]
  return if (key==InputConstants.UNKNOWN) Component.translatable("aperture.gui.unbound").string
  else key.displayName.string
 }

 fun acceptKey(key:InputConstants.Key) {
  val fn=capturing ?: return
  bindings.bind(fn,key)
  labels[fn]=label(fn)
  capturing=null
  onCaptureFinished()
 }

 fun handleCapture(event:KeyEvent):Boolean {
  if (capturing==null) return false
  if (!event.repeat()) {
   when (event.key()) {
    InputConstants.KEY_ESCAPE -> {
     capturing=null
     onCaptureFinished()
    }
    InputConstants.KEY_DELETE,InputConstants.KEY_BACKSPACE -> acceptKey(InputConstants.UNKNOWN)
    else -> {
     val key=InputConstants.getKey(event)
     if (key!=InputConstants.UNKNOWN) acceptKey(key)
    }
   }
  }
  return true
 }
}
