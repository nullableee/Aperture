import java.util.List;
import why.nully.cry.client.appkit.views.GuiPalette;
import why.nully.cry.client.core.config.Appearance;
import why.nully.cry.client.core.config.GlassPreference;
import why.nully.cry.client.graphics.materials.GlassMaterial;
import why.nully.cry.client.graphics.materials.GlassMode;

class GlassThemeProbe {
 static int checks;
 static void expect(boolean condition,String name) {
  if(!condition) throw new AssertionError(name);
  checks++;
 }
 static List<GlassMaterial> materials(GuiPalette palette) {
  return List.of(palette.getPaletteGlass(),palette.getPillGlass(),palette.getModalGlass(),palette.getChoiceGlass());
 }
 public static void main(String[] args) {
  for(var appearance:Appearance.values()) {
   var frosted=GuiPalette.Companion.of(appearance,GlassPreference.frosted);
   var liquid=GuiPalette.Companion.of(appearance,GlassPreference.liquid);
   expect(frosted!=liquid && frosted.getInk()==liquid.getInk(),"appearance colors independent of glass");
   expect(frosted==GuiPalette.Companion.of(appearance,GlassPreference.frosted),"cached frosted palette");
   expect(liquid==GuiPalette.Companion.of(appearance,GlassPreference.liquid),"cached liquid palette");
   for(var material:materials(frosted)) {
    expect(material.getMode()==GlassMode.regular && material.getClarity()==0 && material.getRefraction()==0 && material.getDispersion()==0,"tinted blur without refraction");
    expect(material.getFresnel()==0 && material.getEdge()==0 && material.getBevel()==0 && material.getAmbientMix()==0 && material.getGloss()==0 && material.getGyro()==0,"no optical highlights or bevel distortion");
    expect((material.getTint()>>>24)>=0xa0 && material.getOpacity()==1f,"readable tinted surface");
   }
   for(var material:materials(liquid)){
    expect(material.getRefraction()>0 && material.getFresnel()>0 && material.getClarity()>0,"all themed surfaces retain liquid optics");
   }
   expect(liquid.getPaletteGlass().getRefraction()==13 && liquid.getPaletteGlass().getFresnel()>=.7f,"stronger Spotlight panel optics");
   expect(liquid.getPillGlass().getRefraction()==9 && liquid.getPillGlass().getFresnel()>=.6f,"stronger compact Spotlight optics");
   expect((liquid.getPaletteGlass().getTint()>>>24)<(frosted.getPaletteGlass().getTint()>>>24),"liquid panel reveals more backdrop");
   expect((liquid.getPillGlass().getTint()>>>24)<(frosted.getPillGlass().getTint()>>>24),"liquid pills reveal more backdrop");
   expect(liquid.getModalGlass().getTint()==frosted.getModalGlass().getTint() && liquid.getChoiceGlass().getTint()==frosted.getChoiceGlass().getTint(),"dialog readability kept");
  }
  var original=GlassMaterial.Companion.getClear();
  var matte=original.frosted();
  expect(matte.getTint()==original.getTint() && matte.getSaturation()==original.getSaturation() && matte.getLuminance()==original.getLuminance() && matte.getAdaptiveContrast()==original.getAdaptiveContrast(),"matte transform keeps tonal treatment");
  expect(matte.getOpacity()==original.getOpacity() && matte.getMode()==GlassMode.regular,"matte transform keeps opacity and tint-capable mode");
  expect(original.getRefraction()==8 && original.getFresnel()==.65f && original.getMode()==GlassMode.clear,"explicit clear preset unchanged");
  expect(GlassMaterial.Companion.getBlur().getMode()==GlassMode.blur && GlassMaterial.Companion.getBlur().getTint()==0,"explicit utility blur unchanged");
  System.out.println("PASS: "+checks+" glass theme checks (CPU material configuration)");
 }
}
