package why.nully.cry.client.mixin;

import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.graphics.rendering.widgets.NativeGuiBridge;

@Mixin(GuiRenderState.class)
abstract class GuiRenderStateMixin {
 @Inject(method="traverse(Lnet/minecraft/client/renderer/state/gui/GuiRenderState$Node;Ljava/util/function/Consumer;)V",at=@At("HEAD"))
 private void aperture$nextLayer(CallbackInfo ci) { NativeGuiBridge.nextLayer(); }
}
