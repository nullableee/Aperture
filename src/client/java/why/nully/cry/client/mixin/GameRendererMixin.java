package why.nully.cry.client.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.graphics.composition.UiCompositor;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
 @Inject(method="render()V",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/render/GuiRenderer;render()V",shift=At.Shift.BEFORE))
 private void aperture$backdrop(CallbackInfo ci) {
  UiCompositor.render((GameRenderer)(Object)this,false);
 }

 @Inject(method="render()V",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/render/GuiRenderer;render()V",shift=At.Shift.AFTER))
 private void aperture$overlay(CallbackInfo ci) {
  UiCompositor.render((GameRenderer)(Object)this,true);
 }

 @Inject(method="close()V",at=@At("HEAD"))
 private void aperture$close(CallbackInfo ci) {
  UiCompositor.close();
 }
}
