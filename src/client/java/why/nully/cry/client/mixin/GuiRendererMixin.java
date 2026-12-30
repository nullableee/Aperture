package why.nully.cry.client.mixin;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import why.nully.cry.client.graphics.rendering.widgets.NativeGuiBridge;
import why.nully.cry.client.graphics.rendering.widgets.NativeGlassMarker;

@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
 @Shadow @Final private List<?> draws;
 @Shadow private StagedVertexBuffer.Draw previousDraw;
 @Shadow private void executeDrawRange(Supplier<String> label,RenderTarget target,GpuBufferSlice transform,int first,int last) { throw new AssertionError(); }
 @Unique private final NativeGuiBridge aperture$bridge=new NativeGuiBridge();

 @Inject(method="prepare()V",at=@At("HEAD"))
 private void aperture$prepare(CallbackInfo ci) { aperture$bridge.reset(); }

 @Inject(method="render()V",at=@At("RETURN"))
 private void aperture$reset(CallbackInfo ci) { aperture$bridge.reset(); }

 @Redirect(method="addElementsToMeshes(Lnet/minecraft/client/renderer/state/gui/GuiRenderState$TraverseRange;)V",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/state/gui/GuiRenderState;forEachElement(Ljava/util/function/Consumer;Lnet/minecraft/client/renderer/state/gui/GuiRenderState$TraverseRange;)V"))
 private void aperture$collect(GuiRenderState state,Consumer<GuiElementRenderState> consumer,GuiRenderState.TraverseRange range) {
  aperture$bridge.beginCollection();
  try { state.forEachElement(consumer,range); } finally { aperture$bridge.endCollection(); }
 }

 @Inject(method="addElementToMesh(Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;)V",at=@At("HEAD"))
 private void aperture$beforeElement(GuiElementRenderState element,CallbackInfo ci) {
  if (aperture$bridge.accepts(element)) previousDraw=null;
 }

 @Inject(method="addElementToMesh(Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;)V",at=@At("RETURN"))
 private void aperture$afterElement(GuiElementRenderState element,CallbackInfo ci) {
  if (aperture$bridge.accepts(element)) {
   aperture$bridge.record(draws.size()-1,(NativeGlassMarker)element);
   previousDraw=null;
  }
 }

 @Redirect(method="draw()V",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/render/GuiRenderer;executeDrawRange(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;II)V"),require=2)
 private void aperture$drawRange(GuiRenderer renderer,Supplier<String> label,RenderTarget target,GpuBufferSlice transform,int first,int last) {
  aperture$bridge.drawRange(target,first,last,(from,to)->executeDrawRange(label,target,transform,from,to));
 }
}
