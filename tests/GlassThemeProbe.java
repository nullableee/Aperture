import java.util.List;
import java.util.ArrayList;
import why.nully.cry.client.appkit.views.SetupAssistantView;
import why.nully.cry.client.appkit.views.SetupLabels;
import why.nully.cry.client.appkit.views.SetupStage;
import why.nully.cry.client.core.config.AppearancePreference;
import why.nully.cry.client.graphics.materials.GlassDraw;
import why.nully.cry.client.graphics.rendering.Render2D;
import why.nully.cry.client.appkit.views.GuiPalette;
import why.nully.cry.client.core.config.Appearance;
import why.nully.cry.client.core.config.GlassPreference;
import why.nully.cry.client.graphics.materials.GlassMaterial;
import why.nully.cry.client.graphics.materials.GlassMode;
import why.nully.cry.client.graphics.materials.GlassSettings;

class GlassThemeProbe {
 static int checks;
 static void expect(boolean condition,String name) {
  if(!condition) throw new AssertionError(name);
  checks++;
 }
 static List<GlassMaterial> materials(GuiPalette palette) {
  return List.of(palette.getPaletteGlass(),palette.getPillGlass(),palette.getModalGlass(),palette.getChoiceGlass());
 }
 static void preview(Appearance appearance,GlassPreference chosen) throws Exception {
  var theme=appearance==Appearance.dark?AppearancePreference.dark:AppearancePreference.light;
  var setup=new SetupAssistantView(theme,chosen,appearance);
  var labels=new SetupLabels("Appearance","Choose","System","Light","Dark","Continue","Error","Preview","Material","Choose","Frosted","Liquid","Back","Done","Step 2","Blur","Choose");
  setup.switchStage(SetupStage.material);
  setup.frame(640,360,-1,-1,theme,chosen,.75f,false,appearance);
  var canvas=new Render2D(640,360,1);
  setup.paint(canvas,labels,null,false);
  var commands=Render2D.class.getDeclaredField("commands");commands.setAccessible(true);
  int captures=0;
  var lenses=new ArrayList<GlassDraw>();
  for(var cmd:(List<?>)commands.get(canvas)) switch(cmd.getClass().getSimpleName()) {
   case "Backdrop" -> captures++;
   case "Glass" -> {
    expect(captures==1,"setup choices share one prepared scene");
    var item=cmd.getClass().getDeclaredField("item");item.setAccessible(true);
    lenses.add((GlassDraw)item.get(cmd));
   }
  }
  expect(captures==1 && lenses.size()==2,"one capture for two preview materials");
  var modes=List.of(GlassPreference.frosted,GlassPreference.liquid);
  for(int n=0;n<modes.size();n++) {
   var draw=lenses.get(n);
   var panel=GuiPalette.Companion.of(appearance,modes.get(n)).getPaletteGlass();
   var m=draw.getMaterial();
   expect(m.getTint()==panel.getTint() && m.getRefraction()==panel.getRefraction() && m.getFresnel()==panel.getFresnel(),"preview follows actual Spotlight material");
   expect(draw.getBlurMultiplier()!=null && draw.getBlurMultiplier()==.75f,"preview respects draft blur");
  }
 }
 public static void main(String[] args) throws Exception {
  for(var appearance:Appearance.values()) {
   for(var chosen:GlassPreference.values()) preview(appearance,chosen);
   var frosted=GuiPalette.Companion.of(appearance,GlassPreference.frosted);
   var liquid=GuiPalette.Companion.of(appearance,GlassPreference.liquid);
   expect(frosted!=liquid && frosted.getInk()==liquid.getInk(),"appearance colors independent of glass");
   expect(frosted==GuiPalette.Companion.of(appearance,GlassPreference.frosted),"cached frosted palette");
   expect(liquid==GuiPalette.Companion.of(appearance,GlassPreference.liquid),"cached liquid palette");
   for(var material:materials(frosted)) {
    expect(material.getMode()==GlassMode.regular && material.getClarity()==0 && material.getRefraction()==0 && material.getDispersion()==0,"tinted blur without refraction");
    expect(material.getFresnel()==0 && material.getEdge()==0 && material.getBevel()==0 && material.getAmbientMix()==0 && material.getGloss()==0 && material.getGyro()==0,"no optical highlights or bevel distortion");
    expect((material.getTint()>>>24)>=0xa0 && material.getOpacity()==1f,"readable tinted surface");
    expect(material.getThickness()==0f,"frosted has zero optical thickness");
   }
   for(var material:materials(liquid)){
    expect(material.getRefraction()>0 && material.getFresnel()>0 && material.getClarity()>0,"all themed surfaces retain liquid optics");
    expect(material.getThickness()>=.75f && material.getThickness()<=1f,"themed liquid surfaces have normalized optical thickness");
   }
   expect(liquid.getPaletteGlass().getRefraction()==13 && liquid.getPaletteGlass().getFresnel()>=.7f,"stronger Spotlight panel optics");
   expect(liquid.getPillGlass().getRefraction()==9 && liquid.getPillGlass().getFresnel()>=.6f,"stronger compact Spotlight optics");
   expect((liquid.getPaletteGlass().getTint()>>>24)<(frosted.getPaletteGlass().getTint()>>>24),"liquid panel reveals more backdrop");
   expect((liquid.getPillGlass().getTint()>>>24)<(frosted.getPillGlass().getTint()>>>24),"liquid pills reveal more backdrop");
   expect(liquid.getModalGlass().getTint()==frosted.getModalGlass().getTint() && liquid.getChoiceGlass().getTint()==frosted.getChoiceGlass().getTint(),"dialog readability kept");
   expect(liquid.getModalGlass().getRefraction()>=7f && liquid.getModalGlass().getFresnel()>=.5f && liquid.getChoiceGlass().getRefraction()>=8f && liquid.getChoiceGlass().getFresnel()>=.5f,"dialogs and menus use deeper liquid optical surfaces");
  }
  var original=GlassMaterial.Companion.getClear();
  var matte=original.frosted();
  expect(matte.getTint()==original.getTint() && matte.getSaturation()==original.getSaturation() && matte.getLuminance()==original.getLuminance() && matte.getAdaptiveContrast()==original.getAdaptiveContrast(),"matte transform keeps tonal treatment");
  expect(matte.getOpacity()==original.getOpacity() && matte.getMode()==GlassMode.regular,"matte transform keeps opacity and tint-capable mode");
  expect(original.getRefraction()==8 && original.getFresnel()==.65f && original.getMode()==GlassMode.clear && original.getThickness()>.9f,"explicit clear controls retained with thicker optics");
  expect(GlassMaterial.Companion.getBlur().getMode()==GlassMode.blur && GlassMaterial.Companion.getBlur().getTint()==0 && GlassMaterial.Companion.getBlur().getThickness()==0f,"explicit utility blur unchanged");
  var legacy=new GlassMaterial(0,1f,1f,1f,.2f,.3f,6f,.2f,13f,.55f,.4f,.7f,.66f,.21f,GlassMode.regular,1f);
  expect(legacy.getThickness()==.78f && new GlassMaterial().getThickness()==legacy.getThickness(),"legacy Java constructors keep default depth");
  expect(original.forSize(40f,20f,64f).getThickness()==original.getThickness(),"normalized depth independent of panel dimensions");
  var builder=new GlassSettings(matte);
  var build=java.util.Arrays.stream(GlassSettings.class.getDeclaredMethods()).filter(m->m.getName().startsWith("build") && m.getParameterCount()==0).findFirst().orElseThrow();
  expect(builder.getThickness()==0f && ((GlassMaterial)build.invoke(builder)).getThickness()==0f,"DSL retains matte depth");
  builder.setThickness(.5f);
  expect(((GlassMaterial)build.invoke(builder)).getThickness()==.5f,"DSL forwards explicit normalized depth");
  for(float invalid:new float[]{-1f,1.01f,Float.NaN,Float.POSITIVE_INFINITY}) {
   try {
    builder.setThickness(invalid);build.invoke(builder);throw new AssertionError("invalid optical depth accepted");
   } catch(java.lang.reflect.InvocationTargetException expected) {
    expect(expected.getCause() instanceof IllegalArgumentException,"invalid thickness rejected");
   }
  }
  System.out.println("PASS: "+checks+" glass theme checks (CPU material configuration)");
 }
}
