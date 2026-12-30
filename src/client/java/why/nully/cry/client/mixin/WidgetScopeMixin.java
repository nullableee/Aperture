package why.nully.cry.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.graphics.rendering.widgets.WidgetLabels;

@Mixin(AbstractWidget.class)
abstract class WidgetScopeMixin {
 @Inject(method="extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",at=@At("HEAD"))
 private void aperture$widgetBegin(GuiGraphicsExtractor graphics,CallbackInfo ci) {
  WidgetLabels.begin(graphics,(AbstractWidget)(Object)this);
 }

 @Inject(method="extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",at=@At("RETURN"))
 private void aperture$widgetEnd(GuiGraphicsExtractor graphics,CallbackInfo ci) {
  WidgetLabels.end(graphics,(AbstractWidget)(Object)this);
 }
}
