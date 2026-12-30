import java.util.List;
import kotlin.Unit;
import why.nully.cry.client.graphics.rendering.Render2D;
import why.nully.cry.client.graphics.materials.GlassBlurPlan;
import why.nully.cry.client.graphics.materials.GlassDraw;
import why.nully.cry.client.graphics.materials.GlassMaterial;

class GlassBlurProbe {
 static int checks;
 static void expect(boolean b,String why){if(!b)throw new AssertionError(why);checks++;}
 static GlassBlurPlan plan(float value,int available){return GlassBlurPlan.Companion.of(value,available);}
 static void exact(float value,int levels,float blend,float weight) {
  var p=plan(value,5);
  expect(p.getLevels()==levels && Math.abs(p.getBlend()-blend)<1e-6 && Math.abs(p.getWeight()-weight)<1e-6,"blur plan "+value);
 }
 static double radius(GlassBlurPlan p) {
  if(p.getLevels()==0) return 0;
  if(p.getLevels()==1) return .125*p.getWeight();
  double lower=Math.scalb(.125,p.getLevels()-2);
  return lower*(1+p.getBlend());
 }
 static void backdropSegments() throws Exception {
  var commands=Render2D.class.getDeclaredField("commands");commands.setAccessible(true);
  var reads=Render2D.class.getDeclaredMethod("readsBackdrop",List.class,int.class);reads.setAccessible(true);
  var canvas=new Render2D(100,100,1);
  canvas.rect(1,1,20,20,-1);
  canvas.refreshBackdrop();
  canvas.blur(0,0,20,20,4,2f);
  canvas.refreshBackdrop();
  canvas.presentationBlur(0,0,30,30,1,c->{c.blur(0,0,20,20,4,2f);return Unit.INSTANCE;});
  canvas.rect(4,4,10,10,-1);
  canvas.genie(0,0,30,30,4,50,50,.5f,18,6,4,0,0,0,List.of(),c->{c.blur(0,0,20,20,4,2f);return Unit.INSTANCE;});
  canvas.refreshBackdrop();
  canvas.glass(new GlassDraw(0,0,20,20,4,GlassMaterial.Companion.getRegular(),4,0f));
  var list=(List<?>)commands.get(canvas);
  var names=list.stream().map(it->it.getClass().getSimpleName()).toList();
  expect(names.equals(List.of("Solids","Backdrop","Glass","Backdrop","PresentationBlur","Solids","Genie","Backdrop","Glass")),"actual render entry points in painter order");
  for(int i=0;i<list.size();i++) {
   boolean consumes=(boolean)reads.invoke(canvas,list,i);
   expect(consumes==(i==2 || i==8),"reads snapshot before next boundary at "+i);
   if(names.get(i).equals("Genie") || names.get(i).equals("PresentationBlur")) {
    var contents=list.get(i).getClass().getDeclaredField("contents");contents.setAccessible(true);
    expect((boolean)reads.invoke(canvas,contents.get(list.get(i)),0),"child target keeps its own snapshot");
   }
  }
  canvas=new Render2D(100,100,1);
  canvas.glass(new GlassDraw(0,0,20,20,4,new GlassMaterial(0,1,1,0),4));
  expect(((List<?>)commands.get(canvas)).isEmpty(),"invisible glass does not request a copy");
  canvas.rect(0,0,20,20,-1);canvas.blur(0,0,20,20,4,2f);
  expect((boolean)reads.invoke(canvas,commands.get(canvas),0),"capture before preceding solids, not at first glass");
 }
 public static void main(String[] args) throws Exception {
  backdropSegments();
  expect(plan(.025f,5).sameKernel(plan(.125f,5)),"surface weight is not part of filtered texture");
  expect(!plan(.125f,5).sameKernel(plan(.1875f,5)),"different kernel depth");
  expect(!plan(.15f,5).sameKernel(plan(.20f,5)),"different interpolation at same depth");
  expect(!plan(1f,5).sameKernel(null),"fresh capture has no cached kernel");
  exact(0f,0,1f,0f);
  exact(.0625f,1,1f,.5f);
  exact(.125f,1,1f,1f);
  exact(.1875f,2,.5f,1f);
  exact(.25f,2,1f,1f);
  exact(.375f,3,.5f,1f);
  exact(.5f,3,1f,1f);
  exact(.75f,4,.5f,1f);
  exact(1f,4,1f,1f);
  exact(1.5f,5,.5f,1f);
  exact(2f,5,1f,1f);
  expect(plan(Float.NaN,5).equals(plan(1f,5)),"invalid value recovers default");
  expect(plan(-5f,5).equals(plan(0f,5)) && plan(5f,5).equals(plan(2f,5)),"clamping");
  expect(plan(2f,0).getLevels()==0 && plan(2f,0).getWeight()==0f,"tiny framebuffer uses sharp");
  for(int available=1;available<=5;available++) {
   double last=0;
   double cap=Math.scalb(.125,available-1);
   for(int i=0;i<=200;i++) {
    float value=i*.01f;
    var p=plan(value,available);
    double r=radius(p);
    expect(p.getLevels()<=available && p.getBlend()>=0 && p.getBlend()<=1 && p.getWeight()>=0 && p.getWeight()<=1,"finite bounded plan");
    expect(r>=last-1e-6 && Math.abs(r-Math.min(value,cap))<1e-6,"continuous monotonic radius");
    last=r;
   }
  }
  var material=GlassMaterial.Companion.getRegular();
  var defaultDraw=new GlassDraw(0,0,100,30,10,material,4f);
  var preview=new GlassDraw(0,0,100,30,10,material,4f,0f);
  expect(defaultDraw.getBlurMultiplier()==null && preview.getBlurMultiplier()==0f,"only preview overrides global blur");
  expect(preview.getMaterial()==material && preview.getMaterial().getRefraction()==material.getRefraction(),"blur does not alter refraction");
  System.out.println("PASS: "+checks+" glass blur checks (CPU kernel-plan assertions)");
 }
}
