package why.nully.cry.client.mixin;

import net.minecraft.client.Minecraft;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import why.nully.cry.client.appkit.activity.ScreenshotPreview;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.Aperture;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
 @WrapOperation(
  method="handleGlobalKeyPress(Lcom/mojang/blaze3d/platform/InputConstants$Key;Z)Z",
  at=@At(value="INVOKE",target="Lnet/minecraft/client/Screenshot;grab(Lnet/minecraft/client/Minecraft;Z)V")
 )
 private void aperture$screenshotKey(Minecraft client, boolean debug, Operation<Void> original) {
  boolean previous=ScreenshotPreview.enterKey();
  try { original.call(client,debug); }
  finally { ScreenshotPreview.leaveKey(previous); }
 }

 @Inject(method="run()V",at=@At("HEAD"))
 private void aperture$start(CallbackInfo ci) {
  Aperture.instance.initialize();
 }

 @Inject(method="tick()V",at=@At("HEAD"))
 private void aperture$tick(CallbackInfo ci) {
  Aperture.instance.tick();
 }
}
