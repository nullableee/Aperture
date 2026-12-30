package why.nully.cry.client.graphics.rendering.widgets;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import why.nully.cry.client.core.config.GlassPreference;
import why.nully.cry.client.graphics.rendering.widgets.VanillaWidgets.Kind;

class VanillaWidgetsProbe {
 static int checks;
 static void expect(boolean b,String why) { if (!b) throw new AssertionError(why);checks++; }
 static final class Sink implements VertexConsumer {
  final List<float[]> points=new ArrayList<>();
  final List<Integer> colors=new ArrayList<>();
  public VertexConsumer addVertex(float x,float y,float z){points.add(new float[]{x,y,z});return this;}
  public VertexConsumer setColor(int c){colors.add(c);return this;}
  public VertexConsumer setNormal(float x,float y,float z){throw new AssertionError();}
  public VertexConsumer setLineWidth(float width){throw new AssertionError();}
  public VertexConsumer setColor(int r,int g,int b,int a){throw new AssertionError();}
  public VertexConsumer setUv(float u,float v){throw new AssertionError();}
  public VertexConsumer setUv1(int u,int v){throw new AssertionError();}
  public VertexConsumer setUv2(int u,int v){throw new AssertionError();}
  public VertexConsumer setUv3(float u,float v){throw new AssertionError();}
 }
 static Kind kind(String s){return VanillaWidgets.kind(Identifier.parse(s));}
 static boolean near(float a,float b){return Math.abs(a-b)<.0001f;}
 static double luminance(int color){
  double[] s=new double[3];
  for(int i=0;i<3;i++){double v=(color>>>(16-8*i)&255)/255.0;s[i]=v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}
  return .2126*s[0]+.7152*s[1]+.0722*s[2];
 }
 static Sink mesh(Matrix3x2f pose,ScreenRectangle clip,int x,int y,int width,int height,Kind kind,boolean light,boolean active,boolean hot,int alpha,double value){
  var e=VanillaWidgets.element(pose,clip,x,y,width,height,kind,light,active,hot,alpha,
   kind==Kind.slider?VanillaWidgets.sliderLayout(x,y,width,height,value):null);
  expect(e!=null && e.pipeline()==GuiPipeline.DEFAULT && e.textureSetup()==TextureSetup.noTexture(),"uses vanilla colored pipeline and no texture");
  expect(e.scissorArea()==clip,"preserves active scissor");
  Sink out=new Sink();e.buildVertices(out);
  expect(!out.points.isEmpty() && out.points.size()%4==0 && out.colors.size()==out.points.size() && out.points.size()<=1152,"bounded quad mesh");
  expect(out.colors.stream().allMatch(c->(c>>>24)<=alpha),"respects widget opacity");
  if(alpha>0) expect(out.colors.stream().anyMatch(c->(c>>>24)==0) && out.colors.stream().anyMatch(c->(c>>>24)==alpha),"antialiased boundary and matching core opacity");
  expect(out.points.stream().allMatch(p->Float.isFinite(p[0])&&Float.isFinite(p[1])&&Float.isFinite(p[2])),"all coordinates finite");
  return out;
 }
 public static void main(String[] args) {
  expect(kind("minecraft:widget/button")==Kind.button,"standard button");
  expect(kind("minecraft:widget/button_highlighted")==Kind.highlighted && kind("minecraft:widget/button_disabled")==Kind.disabled,"native button states");
  expect(kind("minecraft:widget/realms_button")==Kind.button && kind("minecraft:widget/realms_button_highlighted")==Kind.highlighted && kind("minecraft:widget/realms_button_disabled")==Kind.disabled,"realms standard backgrounds");
  expect(kind("minecraft:widget/checkbox")==Kind.checkbox && kind("minecraft:widget/checkbox_highlighted")==Kind.checkboxHighlighted && kind("minecraft:widget/checkbox_selected")==Kind.checked && kind("minecraft:widget/checkbox_selected_highlighted")==Kind.checkedHighlighted,"all checkbox states");
  for(String id:List.of("mod:widget/button","minecraft:widget/button_custom","minecraft:widget/lock_button","minecraft:widget/loading","minecraft:widget/slider","minecraft:widget/slider_handle","minecraft:icon/language","minecraft:widget/checkbox_custom"))
   expect(kind(id)==null,"no replacement of semantic or unrelated sprite "+id);
  expect(!VanillaWidgets.sprite(null,GuiPipeline.TEXTURED,Identifier.parse("mod:widget/button"),0,0,20,20,-1),"foreign sprite falls back");
  expect(!VanillaWidgets.sprite(null,GuiPipeline.TEXTURED,Identifier.parse("minecraft:widget/button"),0,0,20,20,0xff123456),"tinted vanilla sprite falls back");
  expect(!VanillaWidgets.sprite(null,GuiPipeline.DEFAULT,Identifier.parse("minecraft:widget/button"),0,0,20,20,-1),"nonstandard pipeline falls back");
  expect(!VanillaWidgets.validBox(0,0,0,20) && !VanillaWidgets.validBox(0,0,2,20) && !VanillaWidgets.validBox(0,0,20,-1),"invalid sprite dimensions fall back");
  expect(!VanillaWidgets.validBox(Integer.MAX_VALUE-4,0,20,20),"bounds cannot overflow");
  expect(VanillaWidgets.sliderLayout(0,0,19,20,.5)==null && VanillaWidgets.sliderLayout(0,0,80,16,.5)==null && VanillaWidgets.sliderLayout(0,0,80,20,Double.NaN)==null,"unusual slider falls back as a whole");
  expect(VanillaWidgets.sliderLayout(0,0,80,20,Double.POSITIVE_INFINITY)==null,"nonfinite slider falls back");
  for(boolean light:List.of(false,true)){
   var normal=VanillaWidgets.palette(light,true,false);
   var hover=VanillaWidgets.palette(light,true,true);
   var disabled=VanillaWidgets.palette(light,false,false);
   expect(!normal.equals(hover)&&!normal.equals(disabled)&&!disabled.equals(hover),"distinct native states");
   expect(disabled.equals(VanillaWidgets.palette(light,false,true)),"disabled does not highlight");
   for(var palette:List.of(normal,hover)){
    expect(1.05/(luminance(palette.getTop())+.05)>=4.5 && 1.05/(luminance(palette.getBottom())+.05)>=4.5,"preserves white text contrast");
   }
  }
  expect(!VanillaWidgets.palette(false,true,false).equals(VanillaWidgets.palette(true,true,false)),"appearance changes material");
  int x=13,y=27,w=200,h=20;
  for(double value:List.of(-.5,0.0,.13,.5,.75,1.0,1.5)){
   var s=VanillaWidgets.sliderLayout(x,y,w,h,value);
   expect(near(s.getStart(),x+4)&&near(s.getEnd(),x+w-4),"track maps vanilla input range");
   expect(near(s.getThumb(),s.getStart()+(int)(Math.clamp(value,0.0,1.0)*(w-8))),"matches native handle center");
   expect(s.getThumb()>=x+4&&s.getThumb()<=x+w-4&&s.getTrackY()+s.getRadius()<=y+h,"native mapping and substantial pill stay in hitbox");
   expect(s.getLabelBottom()==y+10 && s.getTrackY()-s.getRadius()>=s.getLabelBottom(),"label gets separate upper lane");
   expect(near(s.getRadius(),3.75f),"7.5px substantial pill rail");
  }
  var original=new Matrix3x2f().translate(10,20);
  var clip=new ScreenRectangle(16,26,25,15);
  GuiElementRenderState extracted=VanillaWidgets.element(original,clip,0,0,40,20,Kind.button,true,true,false,255,null);
  expect(extracted.bounds().equals(new ScreenRectangle(16,26,25,14))&&extracted.scissorArea().equals(clip),"transformed bounds intersect clip");
  original.translate(700,800);
  Sink snapshot=new Sink();extracted.buildVertices(snapshot);
  expect(snapshot.points.stream().allMatch(p->p[0]>=10&&p[0]<=50&&p[1]>=20&&p[1]<=40),"pose snapshot survives mutation");
  expect(VanillaWidgets.element(new Matrix3x2f(),new ScreenRectangle(200,200,30,30),0,0,40,20,Kind.button,true,true,false,255,null)==null,"fully clipped control is not submitted");
  for(var kind:Kind.values()){
   boolean checkbox=kind==Kind.checkbox || kind==Kind.checkboxHighlighted || kind==Kind.checked || kind==Kind.checkedHighlighted;
   int size=checkbox?17:200;
   for(boolean light:List.of(false,true)) for(int alpha:List.of(0,127,255)){
    Sink out=mesh(new Matrix3x2f(),null,10,20,size,20,kind,light,kind!=Kind.disabled,kind==Kind.highlighted,alpha,.6);
    expect(out.points.stream().allMatch(p->p[0]>=10-.001f&&p[0]<=10+size+.001f&&p[1]>=20-.001f&&p[1]<=40+.001f),"geometry within original widget");
   }
  }
  var sliderLayout=VanillaWidgets.sliderLayout(0,0,80,20,.5);
  var slider=VanillaWidgets.element(new Matrix3x2f(),null,0,0,80,20,Kind.slider,true,true,false,255,sliderLayout);
  expect(slider.bounds().height()==20 && slider.bounds().top()==0,"slider has a substantial pill track");
  var on=mesh(new Matrix3x2f(),null,0,0,80,20,Kind.slider,true,true,false,255,.5);
  expect(on.points.stream().anyMatch(p->p[1]<1) && on.points.stream().anyMatch(p->p[1]>19),"rounded fallback spans label and track");
  expect(on.colors.contains(0xff176bd1) && java.util.stream.IntStream.range(0,on.colors.size()).allMatch(i->on.colors.get(i)!=0xff176bd1 || on.points.get(i)[1]>=10),"blue progress remains below label");
  var off=mesh(new Matrix3x2f(),null,0,0,80,20,Kind.slider,true,false,true,255,.5);
  expect(on.points.size()==off.points.size()&&!on.colors.equals(off.colors),"disabled slider keeps geometry and changes palette");
  var motion=new VanillaWidgets.SliderMotion();
  var initial=motion.sample(VanillaWidgets.sliderLayout(0,0,80,20,0),false,1_000_000_000L);
  var moving=motion.sample(VanillaWidgets.sliderLayout(0,0,80,20,1),true,1_032_000_000L);
  expect(initial.getPressure()==0 && moving.getPressure()>0 && moving.getPressure()<1 && moving.getDeformation()>0,"press and drag morph evolve continuously");
  var drop=VanillaWidgets.droplet(new Matrix3x2f().translate(4,5).scale(2),new ScreenRectangle(4,5,160,40),0,0,80,20,
   VanillaWidgets.sliderLayout(0,0,80,20,1),moving,255);
  expect(drop!=null && drop.getFirst().getAmount()>0 && drop.getFirst().getWidth()>12 && drop.getFirst().getOpacity()==1f,"active droplet uses exact liquid lens geometry and transformed opacity");
  expect(drop.getSecond().getLeft()==4 && drop.getSecond().getBottom()==45,"liquid lens clip follows native widget");
  expect(drop.getFirst().getY()+drop.getFirst().getHeight()*.5f-drop.getFirst().getExtentY()>=25f && drop.getFirst().getY()+drop.getFirst().getHeight()*.5f+drop.getFirst().getExtentY()<=45f,"pressed lens stays below label and inside the row");
  expect(VanillaWidgets.droplet(new Matrix3x2f().rotate(.5f),new ScreenRectangle(0,0,80,20),0,0,80,20,sliderLayout,moving,255)==null,"rotated lens uses native fallback");
  var released=motion.sample(VanillaWidgets.sliderLayout(0,0,80,20,1),false,1_064_000_000L);
  expect(released.getPressure()>0 && released.getPressure()<1,"release remains animated");
  var settled=motion.sample(VanillaWidgets.sliderLayout(0,0,80,20,1),false,2_000_000_000L);
  expect(settled.getPressure()==0 && near(settled.getCenter(),76),"hidden or stalled widget settles safely");
  var check=mesh(new Matrix3x2f(),null,0,0,17,17,Kind.checked,false,true,false,255,0);
  var box=mesh(new Matrix3x2f(),null,0,0,17,17,Kind.checkbox,false,true,false,255,0);
  expect(check.points.size()==box.points.size()+8,"checked adds a two-stroke glyph instead of changing layout");
  var glass=VanillaWidgets.glassPanel(new Matrix3x2f().translate(10,20).scale(2),new ScreenRectangle(16,26,25,14),0,0,40,20,Kind.button,true,true,false,127,GlassPreference.liquid);
  expect(glass!=null && near(glass.getDraw().getX(),10.6f) && near(glass.getDraw().getY(),20.6f) && near(glass.getDraw().getWidth(),78.8f),"refraction panel follows native widget transform");
  expect(glass.getClip().getLeft()==16 && glass.getClip().getBottom()==40,"glass bounds preserve native clipping");
  expect(near(glass.getDraw().getMaterial().getRefraction(),18)&&glass.getDraw().getMaterial().getFresnel()>=.8f&&glass.getDraw().getMaterial().getThickness()>=.9f&&near(glass.getDraw().getMaterial().getOpacity(),127f/255),"liquid uses stronger optics and widget alpha");
  expect(glass.getDraw().getMaterial().getClarity()>=.8f && (glass.getDraw().getMaterial().getTint()>>>24)<=0x84,"liquid buttons reveal the sharp backdrop with lighter tint");
  var frosted=VanillaWidgets.glassPanel(new Matrix3x2f(),new ScreenRectangle(0,0,40,20),0,0,40,20,Kind.button,false,true,true,255,GlassPreference.frosted);
  expect(frosted!=null && frosted.getDraw().getMaterial().getRefraction()==0 && frosted.getDraw().getMaterial().getFresnel()==0 && frosted.getDraw().getMaterial().getThickness()==0f && frosted.getDraw().getMaterial().getClarity()<=.2f,"frosted buttons remain matte without optical shifts");
  var sliderClip=new ScreenRectangle(2,0,76,20);
  for(var material:GlassPreference.values()) for(boolean held:List.of(false,true)) {
   var layers=new ArrayList<GuiElementRenderState>();
   VanillaWidgets.sliderLayers(new Matrix3x2f(),sliderClip,0,0,80,20,sliderLayout,held?moving:initial,false,true,true,127,material,layers::add);
   expect(layers.size()==3 && layers.getFirst() instanceof NativeGlassMarker && !(layers.get(1) instanceof NativeGlassMarker),"extracts a dedicated card behind the rail");
   var back=((NativeGlassMarker)layers.getFirst()).getPanel();
   expect(near(back.getDraw().getWidth(),79.4f) && near(back.getDraw().getHeight(),19.4f) && near(back.getDraw().getMaterial().getOpacity(),127f/255),"both lanes on the same translucent card");
   expect(back.getClip().getLeft()==2 && back.getClip().getRight()==78 && layers.stream().allMatch(it->sliderClip.equals(it.bounds())),"glass, track and thumb preserve scissor");
   expect((back.getDraw().getMaterial().getRefraction()>0)==(material==GlassPreference.liquid),"selected glass material affects the card itself");
   expect((layers.getLast() instanceof NativeLiquidMarker)==held,"only the active thumb captures its own lens, above the track");
   var backMesh=new Sink();layers.getFirst().buildVertices(backMesh);
   expect(!backMesh.points.isEmpty() && backMesh.points.stream().anyMatch(p->p[1]<2),"uncaptured marker retains full-height background");
  }
  var rotated=new ArrayList<GuiElementRenderState>();
  VanillaWidgets.sliderLayers(new Matrix3x2f().rotate(.5f),null,0,0,80,20,sliderLayout,moving,true,true,true,255,GlassPreference.liquid,rotated::add);
  expect(rotated.size()==3 && rotated.stream().noneMatch(it->it instanceof NativeGlassMarker || it instanceof NativeLiquidMarker),"rotated slider retains all three fallback layers without capturing");
  var invisible=new ArrayList<GuiElementRenderState>();
  VanillaWidgets.sliderLayers(new Matrix3x2f(),sliderClip,0,0,80,20,sliderLayout,moving,true,true,true,0,GlassPreference.liquid,invisible::add);
  VanillaWidgets.sliderLayers(new Matrix3x2f(),new ScreenRectangle(500,500,40,20),0,0,80,20,sliderLayout,moving,true,true,true,255,GlassPreference.liquid,invisible::add);
  expect(invisible.isEmpty(),"invisible or fully clipped sliders produce no draw calls");
  expect(VanillaWidgets.glassPanel(new Matrix3x2f().rotate(.5f),new ScreenRectangle(0,0,40,20),0,0,40,20,Kind.button,true,true,false,255,GlassPreference.liquid)==null,"rotated control keeps native fallback");
  expect(VanillaWidgets.glassPanel(new Matrix3x2f().scale(2,1),new ScreenRectangle(0,0,40,20),0,0,40,20,Kind.button,true,true,false,255,GlassPreference.liquid)==null,"nonuniform transform keeps native fallback");
  expect(VanillaWidgets.glassPanel(new Matrix3x2f(),ScreenRectangle.empty(),0,0,40,20,Kind.button,true,true,false,255,GlassPreference.liquid)==null,"empty clipping keeps native fallback");
  var a=new ScreenRectangle(0,0,40,20);var b=new ScreenRectangle(45,0,40,20);
  var markers=List.of(new NativeGuiBridge.Marker(1,1,a),new NativeGuiBridge.Marker(3,1,b),
   new NativeGuiBridge.Marker(5,2,a),new NativeGuiBridge.Marker(7,2,a),new NativeGuiBridge.Marker(9,3,b),new NativeGuiBridge.Marker(12,4,a));
  var plan=NativeGuiBridge.plan(markers,2);
  expect(plan.size()==4 && plan.get(0).getCaptured() && !plan.get(1).getCaptured() && plan.get(2).getCaptured() && !plan.get(3).getCaptured(),"capture once per disjoint layer, overlapping and capped fallback");
  var order=new ArrayList<String>();
  NativeGuiBridge.execute(0,14,plan,(f,l)->order.add(f+":"+l),layer->{order.add("glass"+layer.getMarkers().getFirst().getIndex());return true;});
  expect(order.equals(List.of("0:1","glass1","2:3","4:9","glass9","10:14")),"native draw order and marker suppression only for captured layers");
  order.clear();
  NativeGuiBridge.execute(0,14,plan,(f,l)->order.add(f+":"+l),layer->{order.add("failed");return false;});
  expect(order.equals(List.of("0:1","failed","1:14")),"failed capture keeps all subsequent native fallback draws");
  expect(NativeGuiBridge.plan(List.of(new NativeGuiBridge.Marker(0,2,a),new NativeGuiBridge.Marker(1,1,b)),4).stream().noneMatch(NativeGuiBridge.Layer::getCaptured),"nonmonotonic layer marker ordering fails closed");
  expect(NativeGuiBridge.plan(markers,0).stream().noneMatch(NativeGuiBridge.Layer::getCaptured),"zero capture budget uses native fallback");
  var surfaces=NativeGuiBridge.planSurfaces(List.of(new NativeGuiBridge.Marker(1,1,a),new NativeGuiBridge.Marker(2,1,b),
   new NativeGuiBridge.Marker(3,2,b),new NativeGuiBridge.Marker(4,3,a)),java.util.Set.of(2,3),1,1);
  expect(surfaces.size()==4 && surfaces.get(0).getCaptured() && surfaces.get(1).getCaptured() && !surfaces.get(2).getCaptured() && !surfaces.get(3).getCaptured(),"glass and one active lens have independent bounded captures in native order");
  System.out.println("PASS: "+checks+" vanilla widget checks (mesh, palette, clipping and layout; no GPU assertion)");
 }
}
