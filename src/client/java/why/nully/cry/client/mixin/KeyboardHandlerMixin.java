package why.nully.cry.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import why.nully.cry.client.core.bindings.FunctionBindings;

@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
 @WrapMethod(method="keyPress(JILnet/minecraft/client/input/KeyEvent;)V")
 private void aperture$keyPress(long handle,int action,KeyEvent event,Operation<Void> original) {
  boolean previous=FunctionBindings.setRepeatState(action==InputConstants.REPEAT);
  try { original.call(handle,action,event); }
  finally { FunctionBindings.setRepeatState(previous); }
 }
}
