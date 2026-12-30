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
 public static void main(String[] args) {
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
