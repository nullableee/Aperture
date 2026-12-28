package why.nully.cry.client.mixin;

import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.Aperture;

@Mixin(Options.class)
abstract class OptionsMixin {
 @Inject(method="<init>",at=@At(value="INVOKE",target="Lnet/minecraft/client/Options;load()V",unsafe=true))
 private void aperture$bindings(CallbackInfo ci) {
  Aperture.instance.registerBindings();
 }
}
