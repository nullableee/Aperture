package why.nully.cry.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.graphics.rendering.widgets.VanillaWidgets;

@Mixin(AbstractSliderButton.class)
abstract class AbstractSliderButtonMixin {
 @Shadow protected double value;
 @Shadow private boolean dragging;
 @Unique private final VanillaWidgets.SliderMotion aperture$motion=new VanillaWidgets.SliderMotion();
 @Shadow protected abstract void handleCursor(GuiGraphicsExtractor graphics);

 @Inject(method="extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",at=@At("HEAD"),cancellable=true)
 private void aperture$slider(GuiGraphicsExtractor graphics,CallbackInfo ci) {
  var widget=(AbstractSliderButton)(Object)this;
  var layout=VanillaWidgets.sliderLayout(widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight(),value);
  if (layout==null || !VanillaWidgets.slider(graphics,widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight(),value,widget.isActive(),widget.isHighlighted(),widget.getAlpha(),aperture$motion,dragging)) return;
  graphics.textRendererForWidget(widget,GuiGraphicsExtractor.HoveredTextEffects.NONE).acceptScrollingWithDefaultCenter(widget.getMessage(),widget.getX()+2,widget.getRight()-2,widget.getY(),layout.getLabelBottom());
  handleCursor(graphics);
  ci.cancel();
 }
}
