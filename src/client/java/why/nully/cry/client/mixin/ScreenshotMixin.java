package why.nully.cry.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.File;
import java.util.function.Consumer;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.appkit.activity.ScreenshotPreview;

@Mixin(Screenshot.class)
abstract class ScreenshotMixin {
 @WrapOperation(
  method="grab(Lnet/minecraft/client/Minecraft;Z)V",
  at=@At(value="INVOKE",target="Lnet/minecraft/client/Screenshot;grab(Ljava/io/File;Lcom/mojang/blaze3d/pipeline/RenderTarget;Ljava/util/function/Consumer;)V")
 )
 private static void aperture$ordinaryScreenshot(File directory, RenderTarget target, Consumer<Component> callback, Operation<Void> original) {
  original.call(directory,target,ScreenshotPreview.wrap(callback));
 }

 @Inject(
  method="lambda$grab$3(Lcom/mojang/blaze3d/platform/NativeImage;Ljava/io/File;Ljava/util/function/Consumer;)V",
  at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/platform/NativeImage;writeToFile(Ljava/io/File;)V",shift=At.Shift.AFTER)
 )
 private static void aperture$savedScreenshot(NativeImage image, File file, Consumer<Component> callback, CallbackInfo ci) {
  ScreenshotPreview.saved(callback,image);
 }
}
