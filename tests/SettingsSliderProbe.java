import java.util.ArrayList;
import java.util.List;
import why.nully.cry.client.appkit.controls.SettingsControls;
import why.nully.cry.client.appkit.controls.SliderThumbMotion;
import why.nully.cry.client.appkit.controls.SliderThumbPose;
import why.nully.cry.client.appkit.layout.PanelRect;
import why.nully.cry.client.appkit.views.ClickGuiFrame;
import why.nully.cry.client.appkit.views.GuiPalette;
import why.nully.cry.client.core.config.Appearance;
import why.nully.cry.client.core.config.GlassPreference;
import why.nully.cry.client.graphics.materials.GlassDraw;
import why.nully.cry.client.graphics.rendering.Render2D;
import why.nully.cry.client.graphics.rendering.shapes.LiquidDraw;
import why.nully.cry.client.graphics.rendering.text.MsdfFace;

class SettingsSliderProbe {
 static int checks;
 static void expect(boolean v,String why) {if(!v) throw new AssertionError(why);checks++;}
 static boolean near(float a,float b) {return Math.abs(a-b)<.0001f;}
 static List<?> draws(SliderThumbPose pose,float fraction,float alpha,int ink,GlassPreference glass) throws Exception {
  var palette=GuiPalette.Companion.of(Appearance.dark,glass);
  var frame=new ClickGuiFrame(0,0,1,alpha,MsdfFace.regular,false,palette);
  frame.setClip(new PanelRect(10,30,100,35));
  SettingsControls.INSTANCE.slider(frame,new PanelRect(20,40,80,14),fraction,0,ink,pose);
  var canvas=new Render2D(150,100,1);
  frame.paint(canvas);
  var commands=Render2D.class.getDeclaredField("commands");
  commands.setAccessible(true);
  return (List<?>)commands.get(canvas);
 }
 static void compact(GlassPreference mode,Appearance appearance) throws Exception {
  var palette=GuiPalette.Companion.of(appearance,mode);
  var frame=new ClickGuiFrame(0,0,1,.5f,MsdfFace.regular,false,palette);
  var first=new PanelRect(10,12,80,16);
  var second=new PanelRect(10,32,80,16);
  SettingsControls.INSTANCE.shortcut(frame,first,"F1",0,0x80abcdef);
  SettingsControls.INSTANCE.choice(frame,second,"Default",1,0x80abcdef);
  var canvas=new Render2D(150,100,1);
  frame.paint(canvas);
  var field=Render2D.class.getDeclaredField("commands");field.setAccessible(true);
  int wells=0;
  for(var cmd:(List<?>)field.get(canvas)) switch(cmd.getClass().getSimpleName()) {
   case "Backdrop" -> throw new AssertionError("a compact control requested its own backdrop");
   case "Glass" -> {
    var item=cmd.getClass().getDeclaredField("item");item.setAccessible(true);
    var draw=(GlassDraw)item.get(cmd);
    expect(near(draw.getWidth(),80) && near(draw.getHeight(),16) && near(draw.getY(),wells==0?12:32),"compact surface follows original control");
    var m=draw.getMaterial();
    expect(m.getTint()==palette.getChoiceGlass().getTint() && near(m.getOpacity(),.5f*128/255),"compact surface keeps themed tint and fade");
    expect((m.getRefraction()>0)==(mode==GlassPreference.liquid) && m.getRefraction()<=4 && m.getBevel()<=16*.32f && draw.getBlurMultiplier()==null,"compact optics stay in bounds and follow global blur");
    wells++;
   }
  }
  expect(wells==2,"choice and shortcut both have a surface");
 }
 static List<LiquidDraw> lenses(SliderThumbPose pose,float fraction,float alpha,int ink) throws Exception {
  var items=new ArrayList<LiquidDraw>();
  for(Object command:draws(pose,fraction,alpha,ink,GlassPreference.liquid)) if(command.getClass().getSimpleName().equals("Liquids")) {
   var field=command.getClass().getDeclaredField("items");field.setAccessible(true);
   for(Object item:(List<?>)field.get(command)) items.add((LiquidDraw)item);
  }
  return items;
 }
 public static void main(String[] args) throws Exception {
  var r=new PanelRect(20,40,80,14);
  for(float[] pair:new float[][]{{0,0},{27,0},{43.5f,.25f},{60,.5f},{76.5f,.75f},{93,1},{120,1}}) {
   expect(near(SettingsControls.INSTANCE.fraction(r,pair[0]),pair[1]),"original padded mouse mapping preserved");
  }
  expect(SettingsControls.INSTANCE.fraction(r,Float.NaN)==0,"invalid pointer rejected");
  for(var mode:GlassPreference.values()) {
   for(var appearance:Appearance.values()) compact(mode,appearance);
   var layers=draws(new SliderThumbPose(1,.7f),.5f,.5f,0x803279bd,mode);
   var types=layers.stream().map(it->it.getClass().getSimpleName()).toList();
   expect(types.indexOf("Glass")>=0 && types.indexOf("Glass")<types.lastIndexOf("Solids") && types.lastIndexOf("Solids")<types.indexOf("Liquids"),"settings glass well is below track and active thumb");
   var glass=layers.get(types.indexOf("Glass"));
   var item=glass.getClass().getDeclaredField("item");item.setAccessible(true);
   var draw=(GlassDraw)item.get(glass);
   expect(near(draw.getWidth(),80) && near(draw.getHeight(),14) && near(draw.getRadius(),7) && near(draw.getMaterial().getOpacity(),.5f*128f/255),"glass well follows hit rectangle and fading");
   expect((draw.getMaterial().getRefraction()>0)==(mode==GlassPreference.liquid) && draw.getBlurMultiplier()==null,"settings well uses selected material and global blur");
  }
  var motion=new SliderThumbMotion();
  expect(motion.step(.1f,false,.03f,false).getPress()==0,"no resting lens");
  expect(motion.step(.5f,false,.03f,false).getDeformation()==0,"wheel and keyboard do not stretch thumb");
  var pressed=motion.step(.2f,true,.03f,false);
  expect(pressed.getPress()>0 && pressed.getPress()<1 && pressed.getDeformation()==0,"press grows lens without treating track click as drag");
  var right=motion.step(.6f,true,.03f,false);
  expect(right.getPress()>pressed.getPress() && right.getDeformation()>0,"right drag grows directional lens");
  var left=right;
  for(int i=1;i<=5;i++) left=motion.step(.6f-.08f*i,true,.03f,false);
  expect(left.getPress()==1 && left.getDeformation()<0,"left drag reverses deformation after spring response");
  var released=motion.step(.2f,false,.03f,false);
  expect(released.getPress()>0 && released.getPress()<1,"release remains visible while shrinking");
  for(int i=0;i<4;i++) released=motion.step(.2f,false,.06f,false);
  expect(released.getPress()==0 && released.getDeformation()==0,"release settles to idle");
  motion.reset();
  expect(motion.step(1,true,.03f,false).getDeformation()==0,"capture switch resets previous movement");
  motion.reset();
  expect(motion.step(.2f,true,.03f,true).getPress()==1 && motion.step(.9f,true,.03f,true).getDeformation()==0,"reduced motion presents lens without moving deformation");
  expect(motion.step(.9f,false,.03f,true).getPress()==0,"reduced motion restores ordinary thumb immediately");
  expect(lenses(new SliderThumbPose(0,0),.5f,1,0xff3279bd).isEmpty(),"idle draw enqueues no refractive lens");
  var active=lenses(new SliderThumbPose(1,.7f),.5f,1,0xff3279bd);
  expect(active.size()==1,"held draw enqueues exactly one real LiquidDraw");
  var lens=active.getFirst();
  expect(near(lens.getCenterX(),60) && near(lens.getY()+lens.getHeight()*.5f,47),"lens follows exact mapped thumb center");
  expect(lens.getWidth()>8 && lens.getHeight()>10 && lens.getAmount()>.6f && lens.getSkew()>.6f,"active lens is expanded and flowing");
  var fading=lenses(new SliderThumbPose(.5f,-.3f),1,.8f,0x803279bd).getFirst();
  expect(near(fading.getCenterX(),93) && fading.getWidth()<lens.getWidth() && fading.getAmount()>0 && fading.getSkew()<0,"release stays on endpoint and contracts");
  expect(near(fading.getOpacity(),.8f*.5f*128f/255f),"release and frame opacity multiply once");
  System.out.println("PASS: "+checks+" settings slider checks (layout, motion and queued real lens; no GPU assertion)");
 }
}
