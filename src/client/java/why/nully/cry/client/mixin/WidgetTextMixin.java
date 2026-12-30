package why.nully.cry.client.mixin;

import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import why.nully.cry.client.graphics.rendering.widgets.WidgetLabels;

@Mixin(GuiGraphicsExtractor.class)
abstract class WidgetTextMixin {
 @Inject(method="textRendererForWidget(Lnet/minecraft/client/gui/components/AbstractWidget;Lnet/minecraft/client/gui/GuiGraphicsExtractor$HoveredTextEffects;)Lnet/minecraft/client/gui/ActiveTextCollector;",at=@At("RETURN"),cancellable=true)
 private void aperture$widgetText(AbstractWidget widget,GuiGraphicsExtractor.HoveredTextEffects effects,CallbackInfoReturnable<ActiveTextCollector> cir) {
  cir.setReturnValue(WidgetLabels.wrap((GuiGraphicsExtractor)(Object)this,widget,effects,cir.getReturnValue()));
 }
}
