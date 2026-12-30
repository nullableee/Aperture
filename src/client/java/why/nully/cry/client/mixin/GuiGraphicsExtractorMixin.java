package why.nully.cry.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.graphics.rendering.widgets.VanillaWidgets;

@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsExtractorMixin {
 @Inject(method="blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V",at=@At("HEAD"),cancellable=true)
 private void aperture$widgetSprite(GuiPipeline pipeline,Identifier sprite,int x,int y,int width,int height,int color,CallbackInfo ci) {
  if (VanillaWidgets.sprite((GuiGraphicsExtractor)(Object)this,pipeline,sprite,x,y,width,height,color)) ci.cancel();
 }
}
