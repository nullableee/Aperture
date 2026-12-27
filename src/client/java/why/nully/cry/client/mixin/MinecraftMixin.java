package why.nully.cry.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.Aperture;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
 @Inject(method="run()V",at=@At("HEAD"))
 private void aperture$start(CallbackInfo ci) {
  Aperture.instance.initialize();
 }

 @Inject(method="tick()V",at=@At("HEAD"))
 private void aperture$tick(CallbackInfo ci) {
  Aperture.instance.tick();
 }
}
