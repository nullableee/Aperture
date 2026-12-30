// Runs via ./gradlew checkWorldRender. No GPU, display, network or saved world.
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import kotlin.Unit;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import why.nully.cry.client.graphics.rendering.*;
import why.nully.cry.client.graphics.rendering.world.WorldRenderer;

class WorldRenderProbe {
 static int checks;
 static void expect(boolean b,String why) { if (!b) throw new AssertionError(why);checks++; }
 static final int C=0xa0123456;
 static final Vec3 CAMERA=new Vec3(29999999,64,-29999999);
 static final Vec3 A=CAMERA.add(.125,1,-.375), B=A.add(0,0,1), D=A.add(1,0,0), E=B.add(1,0,0);
 static final class Sink implements VertexConsumer {
  final List<float[]> points=new ArrayList<>(),normals=new ArrayList<>();
  final List<Float> widths=new ArrayList<>();
  final List<Integer> colors=new ArrayList<>();
  public VertexConsumer addVertex(float x,float y,float z){points.add(new float[]{x,y,z});return this;}
  public VertexConsumer setColor(int c){colors.add(c);return this;}
  public VertexConsumer setNormal(float x,float y,float z){normals.add(new float[]{x,y,z});return this;}
  public VertexConsumer setLineWidth(float width){widths.add(width);return this;}
  public VertexConsumer setColor(int r,int g,int b,int a){throw new AssertionError();}
  public VertexConsumer setUv(float u,float v){throw new AssertionError();}
  public VertexConsumer setUv1(int u,int v){throw new AssertionError();}
  public VertexConsumer setUv2(int u,int v){throw new AssertionError();}
  public VertexConsumer setUv3(float u,float v){throw new AssertionError();}
 }
 static boolean xyz(float[] v,float x,float y,float z) {
  return Math.abs(v[0]-x)<.00001f && Math.abs(v[1]-y)<.00001f && Math.abs(v[2]-z)<.00001f;
 }
 static void closed(Render3D c){
  try { c.line(A,B,C,1);throw new AssertionError("canvas accepted after close"); }
  catch(IllegalStateException expected){ checks++; }
 }
 public static void main(String[] args) throws Exception {
  Render3D[] retained={null};
  expect(Render3D.Companion.extract(CAMERA,c->{
   expect(!c.line(A,A,C,1),"degenerate");expect(!c.line(A,B,0,1),"alpha zero");
   expect(!c.line(A,B,C,Float.NaN),"NaN width");
   expect(!c.quad(A,B,D,new Vec3(Double.MAX_VALUE,0,0),C),"infinite float");
   return Unit.INSTANCE;})==null,"empty frame");
  var frame=Render3D.Companion.extract(CAMERA,c->{
   retained[0]=c;
   expect(c.line(A,B,C,2),"line");expect(c.line(B,A,C,4),"reverse line");
   expect(c.quad(A,B,E,D,C),"quad");
   AtomicBoolean rejected=new AtomicBoolean();
   Thread t=Thread.ofPlatform().start(()->{try { c.line(A,B,C,1); } catch(IllegalStateException e){rejected.set(true);} });
   try { t.join(); } catch(InterruptedException e){throw new AssertionError(e);}
   expect(rejected.get(),"wrong thread rejected");
   return Unit.INSTANCE;
  });
  closed(retained[0]);
  try { Render3D.Companion.extract(CAMERA,c->{retained[0]=c;throw new IllegalArgumentException("probe");}); }
  catch(IllegalArgumentException expected){ closed(retained[0]); }
  try { frame.getLines().clear();throw new AssertionError("mutable snapshot"); }
  catch(UnsupportedOperationException expected){ checks++; }
  var next=Render3D.Companion.extract(Vec3.ZERO,c->{
   for(int i=0;i<Render3D.MAX_PRIMITIVES;i++) if (!c.line(A,B,C,1)) throw new AssertionError("cap too early");
   expect(!c.quad(A,B,E,D,C),"cap includes all materials");return Unit.INSTANCE;
  });
  expect(next.getLines().size()==Render3D.MAX_PRIMITIVES && frame.getLines().size()==2,"independent frames");
  // Exercise vanilla submit storage, deferred transforms, both classic and improved transparency sorting paths.
  for(boolean improved:new boolean[]{false,true}){
   var storage=new SubmitNodeStorage();storage.setUseImprovedTransparency(improved);
   var pose=new PoseStack();pose.translate(2f,-1f,4f);
   WorldRenderer.INSTANCE.submit(frame,pose,storage);
   pose.translate(100f,0f,0f);
   var nodes=new ArrayList<CustomFeatureRenderer.Submit>();
   storage.drainPhases(p->p.sortInto((node,flush)->nodes.add((CustomFeatureRenderer.Submit)node)));
   expect(nodes.size()==2,"exactly two batches across three primitives");
   for(var node:nodes){
    Sink s=new Sink();node.customGeometryRenderer().render(node.pose(),s);
    expect(xyz(s.points.getFirst(),2.125f,0f,3.625f),"double subtraction and captured pose");
    expect(s.colors.size()==4 && s.colors.stream().allMatch(v->v==C),"per-vertex ARGB");
    if(node.renderType()==RenderTypes.debugQuads()){
     expect(s.points.size()==4 && s.widths.isEmpty() && s.normals.isEmpty(),"position-color format");
     expect(xyz(s.points.get(2),3.125f,0f,4.625f),"quad winding");
    }else{
     expect(node.renderType()==RenderTypes.linesTranslucentNoDepthWrite(),"tested line material");
     expect(s.widths.equals(List.of(2f,2f,4f,4f)),"line width for both endpoints");
     expect(xyz(s.normals.get(0),0,0,1) && xyz(s.normals.get(3),0,0,-1),"line directions");
    }
   }
  }
  System.out.println("PASS: "+checks+" world-render checks (no visual GPU assertion)");
 }
}
