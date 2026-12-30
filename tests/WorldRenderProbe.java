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
import why.nully.cry.client.graphics.rendering.world.SpatialControlsLayout;
import why.nully.cry.client.graphics.rendering.world.SpatialGlassMesh;
import why.nully.cry.client.graphics.rendering.world.PlanarMesh;
import why.nully.cry.client.graphics.rendering.world.PlanePoint;
import why.nully.cry.client.graphics.rendering.world.PaintRegion;
import why.nully.cry.client.graphics.rendering.world.SpatialControlState;
import why.nully.cry.client.graphics.rendering.world.SpatialTile;
import why.nully.cry.client.graphics.rendering.world.SpatialPressGate;
import why.nully.cry.client.graphics.rendering.world.VisibleSpatialTile;
import why.nully.cry.client.graphics.rendering.world.SpatialControlActions;
import why.nully.cry.client.graphics.rendering.world.SpatialGlassSession;
import why.nully.cry.client.graphics.rendering.world.SpatialGlassAnchor;
import why.nully.cry.client.core.functions.visual.SpatialGlass;
import why.nully.cry.client.core.config.AppearancePreference;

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
 static Vec3 vec(Vertex3D p) { return new Vec3(p.getX(),p.getY(),p.getZ()); }
 static boolean near(double a,double b){return Math.abs(a-b)<.00001;}
 static void spatialGlass() throws Exception {
  var module=SpatialGlass.class.getConstructor().newInstance();
  expect(!module.getEnabled() && module.getDefaultKey()==com.mojang.blaze3d.platform.InputConstants.KEY_F10 && module.getId().equals("spatial_glass"),"discoverable off by default, F10");
  expect(module.getSettings().size()==3 && module.getSettings().stream().anyMatch(x->x.getId().equals("content") && x.getValue().equals("controls")),"size, opacity and default controls mode");
  for(float pitch:new float[]{-90,-45,0,45,90}) {
   for(float yaw:new float[]{0,90,-178}) {
    var a=SpatialGlassAnchor.Companion.inFrontOf(CAMERA,yaw,pitch);
    expect(near(a.getCenter().distanceTo(CAMERA),2.8),"placement distance");
    var right=a.getRight();var up=a.getUp();var n=a.getNormal();
    expect(near(right.length(),1)&&near(up.length(),1)&&near(n.length(),1)
        && near(right.dot(up),0)&&near(right.cross(up).dot(n),1),"orthonormal screen-aligned basis, including vertical pitch");
   }
  }
  var level=new String("test-level");
  var other=new String("test-level");
  var placement=new SpatialGlassSession<>(level);
  var mesh=placement.mesh(level,CAMERA,0,0,1,1);
  expect(mesh!=null && placement.mesh(level,CAMERA.add(1,0,0),90,45,1,1)==mesh,"mesh anchored rather than following camera");
  expect(placement.mesh(other,CAMERA,0,0,1,1)==null && !placement.matches(null),"no stale anchor in different world");
  expect(placement.mesh(level,CAMERA.add(100,0,0),0,0,1,1)==null,"distant panel skipped");
  var changed=placement.mesh(level,CAMERA.add(1,0,0),90,45,1.3f,.6f);
  expect(changed!=mesh && changed.getAnchor().equals(mesh.getAnchor()),"settings rebuild same placement");
  expect(changed==placement.mesh(level,CAMERA,0,0,1.3f,.6f),"reuse unchanged geometry");
  var newSession=new SpatialGlassSession<>(level);
  expect(!newSession.mesh(level,CAMERA.add(1,0,0),90,45,1,1).getAnchor().equals(mesh.getAnchor()),"re-enable resets placement");
  var frame=Render3D.Companion.extract(CAMERA,c->{mesh.draw(c);return Unit.INSTANCE;});
  expect(frame.getLines().isEmpty() && frame.getQuads().size()==220,"one rounded gradient mesh: 4 bands + core");
  var normal=mesh.getAnchor().getNormal();
  double area=0;
  boolean valid=true;int maxAlpha=0,minAlpha=255;
  var uniqueColors=new java.util.HashSet<Integer>();
  var expectedColors=new ArrayList<Integer>();
  for(var q:frame.getQuads()) {
   Vec3 a=vec(q.getA()),b=vec(q.getB()),cc=vec(q.getC()),d=vec(q.getD());
   double s0=b.subtract(a).cross(cc.subtract(a)).dot(normal);
   double s1=cc.subtract(a).cross(d.subtract(a)).dot(normal);
   valid &= Double.isFinite(s0) && Double.isFinite(s1) && s0>0 && s1>=-1e-7;
   area+=(s0+s1)*.5;
   for(int color:new int[]{q.getColorA(),q.getColorB(),q.getColorC(),q.getColorD()}) {
    minAlpha=Math.min(minAlpha,color>>>24);maxAlpha=Math.max(maxAlpha,color>>>24);
    uniqueColors.add(color);expectedColors.add(color);
   }
  }
  expect(valid,"non-inverted and finite faces");
  double roundedRectangle=1.88*1.14-(4-Math.PI)*.205*.205;
  expect(Math.abs(area-roundedRectangle)<.001,"closed rounded silhouette with no overlapping front faces");
  expect(minAlpha==0 && maxAlpha<255 && maxAlpha>150 && uniqueColors.size()>16,"soft transparent perimeter and gradient");
  var translucent=Render3D.Companion.extract(CAMERA,c->{changed.draw(c);return Unit.INSTANCE;});
  expect(translucent.getQuads().stream().allMatch(q->(q.getColorA()>>>24)<=maxGlassAlpha() && (q.getColorB()>>>24)<=maxGlassAlpha()),"opacity setting scaled");
  for(boolean improved:new boolean[]{false,true}){
   var storage=new SubmitNodeStorage();storage.setUseImprovedTransparency(improved);
   WorldRenderer.INSTANCE.submit(frame,new PoseStack(),storage);
   var nodes=new ArrayList<CustomFeatureRenderer.Submit>();
   storage.drainPhases(p->p.sortInto((node,flush)->nodes.add((CustomFeatureRenderer.Submit)node)));
   expect(nodes.size()==1 && nodes.getFirst().renderType()==RenderTypes.debugQuads(),"single native depth-tested gradient batch");
   var node=nodes.getFirst();Sink sink=new Sink();
   node.customGeometryRenderer().render(node.pose(),sink);
   expect(sink.points.size()==880 && sink.colors.equals(expectedColors) && sink.normals.isEmpty(),"all per-corner colors and positions reach consumer");
  }
  var back=Render3D.Companion.extract(CAMERA.add(0,0,6),c->{mesh.draw(c);return Unit.INSTANCE;});
  expect(back.getQuads().size()==220 && back.getQuads().stream().allMatch(q->q.getA().getZ()<0),"unchanged world geometry viewed from back");
 }
 static void spatialControls() throws Exception {
  var layout=SpatialControlsLayout.INSTANCE;
  var anchor=SpatialGlassAnchor.Companion.inFrontOf(CAMERA,0,0);
  for(float pitch:new float[]{-90,-45,0,45,90}) {
   for(float yaw:new float[]{0,90,-178}) {
    var a=SpatialGlassAnchor.Companion.inFrontOf(CAMERA,yaw,pitch);
    for(double size:new double[]{.65,1,1.5}) {
     boolean all=true;
     for(var tile:SpatialTile.values()) {
      var direction=a.transform(tile.getX()*size,0,.024*size).subtract(CAMERA);
      var hit=layout.hit(a,size,CAMERA,direction,4);
      all &= hit!=null && hit.getTile()==tile && hit.getDistance()<=4 && near(hit.getPoint().distanceTo(CAMERA),hit.getDistance());
     }
     expect(all,"all three tiles at extreme orientation and allowed scale");
    }
   }
  }
  var center=anchor.transform(0,0,.024);
  var toward=center.subtract(CAMERA);
  var themeHit=layout.hit(anchor,1,CAMERA,toward,4);
  expect(themeHit!=null && themeHit.getTile()==SpatialTile.appearance,"center is theme tile");
  expect(layout.hit(anchor,1,CAMERA,toward,2)==null,"block reach enforced");
  expect(layout.hit(anchor,1,CAMERA.add(0,0,-8),toward,100)==null,"absolute range cap");
  expect(layout.hit(anchor,1,CAMERA.add(0,0,6),toward.scale(-1),4)==null,"back-face rejected");
  expect(layout.frontFacing(anchor,CAMERA) && !layout.frontFacing(anchor,CAMERA.add(0,0,6)),"tiles not drawn on back face");
  expect(layout.hit(anchor,1,CAMERA,anchor.getRight(),4)==null,"ray parallel");
  expect(layout.hit(anchor,1,CAMERA,Vec3.ZERO,4)==null,"zero direction");
  expect(layout.hit(anchor,1,CAMERA,new Vec3(Double.NaN,0,0),4)==null,"invalid direction");
  expect(layout.hit(anchor,0,CAMERA,toward,4)==null,"invalid scale");
  expect(layout.hit(anchor,1,CAMERA,anchor.transform(.275,0,.024).subtract(CAMERA),4)==null,"gap not clickable");
  expect(layout.hit(anchor,1,CAMERA,anchor.transform(.242,.317,.024).subtract(CAMERA),4)==null,"rounded corner not clickable");
  expect(layout.hit(anchor,1,CAMERA,anchor.transform(.14,.3,.024).subtract(CAMERA),4)!=null,"inside rounded tile");
  var clips=new java.util.concurrent.atomic.AtomicInteger();
  expect(layout.visibleHit(anchor,1,CAMERA,toward,4,(from,to)->{clips.incrementAndGet();return false;})!=null,"clear ray");
  expect(layout.visibleHit(anchor,1,CAMERA,toward,4,(from,to)->{clips.incrementAndGet();return true;})==null,"occlusion rejects click");
  expect(layout.visibleHit(anchor,1,CAMERA,anchor.getRight(),4,(from,to)->{throw new AssertionError("invalid ray cannot query blockers");})==null && clips.get()==2,"blockers checked only valid tile rays");
  var level=new Object();var session=new SpatialGlassSession<>(level);var other=new SpatialGlassSession<>(level);
  var frame=new VisibleSpatialTile(session,anchor,1f,SpatialTile.appearance,true,100);
  expect(frame.fresh(session,1,100) && frame.fresh(session,1,250000100L),"fresh drawn hit");
  expect(!frame.fresh(other,1,100) && !frame.fresh(session,1.2f,100) && !frame.fresh(null,1,100),"session and scale invalidation");
  expect(!frame.fresh(session,1,250000101L) && !frame.fresh(session,1,99),"stale or future hit");
  var gate=new SpatialPressGate();var calls=new java.util.concurrent.atomic.AtomicInteger();
  kotlin.jvm.functions.Function0<Boolean> accepts=()->{calls.incrementAndGet();return true;};
  kotlin.jvm.functions.Function0<Boolean> rejects=()->{calls.incrementAndGet();return false;};
  expect(!gate.handle(0,true,true,accepts) && calls.get()==0,"no stealing an existing hold");
  gate.releaseIfUp(false);
  expect(gate.handle(1,true,true,accepts) && calls.get()==1,"valid mouse press action");
  expect(gate.handle(0,true,true,rejects) && calls.get()==1,"owned hold survives gaze drift or disable");
  expect(!gate.handle(1,true,true,rejects) && calls.get()==2,"new mouse press outside panel passes through");
  expect(!gate.handle(0,true,true,accepts) && calls.get()==2,"outside hold cannot activate on gaze move");
  gate.releaseIfUp(false);
  expect(gate.handle(1,true,false,accepts) && calls.get()==3,"keyboard rebound press");
  expect(gate.handle(1,true,false,accepts) && calls.get()==3,"keyboard repeat cannot toggle again");
  gate.releaseIfUp(false);
  expect(gate.handle(1,false,true,accepts) && calls.get()==4,"quick tap consumed");
  expect(!gate.handle(0,true,true,accepts) && calls.get()==4,"released press not carried to unrelated hold");
  gate.releaseIfUp(false);
  expect(!gate.handle(1,true,false,rejects) && !gate.handle(1,true,false,accepts) && calls.get()==5,"outside keyboard repeat untouched");
  var actions=new int[3];
  var router=new SpatialControlActions(()->{actions[0]++;return Unit.INSTANCE;},()->{actions[1]++;return Unit.INSTANCE;},()->{actions[2]++;return Unit.INSTANCE;});
  router.perform(SpatialTile.island);expect(java.util.Arrays.equals(actions,new int[]{1,0,0}),"island action only");
  router.perform(SpatialTile.appearance);expect(java.util.Arrays.equals(actions,new int[]{1,1,0}),"theme action only");
  router.perform(SpatialTile.screenshot);expect(java.util.Arrays.equals(actions,new int[]{1,1,1}),"screenshot action only");
  var state=new SpatialControlState(true,false,true,true);
  expect(state.active(SpatialTile.island) && !state.active(SpatialTile.appearance) && state.active(SpatialTile.screenshot),"state maps real toggles");
  var automatic=new SpatialControlState(true,false,true,true,AppearancePreference.system);
  var systemFrameTarget=new VisibleSpatialTile(session,anchor,1f,SpatialTile.appearance,false,100,AppearancePreference.system);
  expect(systemFrameTarget.matchesState(automatic) && !systemFrameTarget.matchesState(state),"same effective color cannot activate stale appearance mode");
  var unavailable=new SpatialControlState(false,false,false,false);
  expect(!unavailable.available(SpatialTile.island) && unavailable.available(SpatialTile.appearance) && !unavailable.available(SpatialTile.screenshot),"disabled tile cannot activate");
  var mesh=new SpatialGlassMesh(anchor,1,1);
  var controlFrame=Render3D.Companion.extract(CAMERA,c->{expect(layout.drawPanel(c,mesh,state,SpatialTile.appearance),"all controls admitted");return Unit.INSTANCE;});
  var plainFrame=Render3D.Companion.extract(CAMERA,c->{expect(layout.drawPanel(c,mesh,state,null),"all controls admitted without hover");return Unit.INSTANCE;});
  expect(controlFrame.getLines().isEmpty() && controlFrame.getQuads().size()>150 && controlFrame.getQuads().size()<=1400,"bounded partitioned gradient geometry");
  expect(controlFrame.getQuads().size()==plainFrame.getQuads().size() && !controlFrame.getQuads().equals(plainFrame.getQuads()),"hover changes color not hit geometry");
  expect(plainFrame.getQuads().size()<=1400,"coalesced static geometry budget");
  var repeated=Render3D.Companion.extract(CAMERA,c->{layout.drawPanel(c,mesh,state,null);return Unit.INSTANCE;});
  expect(repeated.getQuads().equals(plainFrame.getQuads()),"stable cached geometry and paint");
  var lightFrame=Render3D.Companion.extract(CAMERA,c->{layout.drawPanel(c,mesh,new SpatialControlState(true,true,true,true),null);return Unit.INSTANCE;});
  var obliqueAnchor=SpatialGlassAnchor.Companion.inFrontOf(CAMERA,143,53);
  var obliqueMesh=new SpatialGlassMesh(obliqueAnchor,1.3,.7);
  var oblique=Render3D.Companion.extract(CAMERA,c->{layout.drawPanel(c,obliqueMesh,state,null);return Unit.INSTANCE;});
  verifyTiling(controlFrame,anchor,1);
  verifyTiling(lightFrame,anchor,1);
  var automaticFrame=Render3D.Companion.extract(CAMERA,c->{layout.drawPanel(c,mesh,automatic,null);return Unit.INSTANCE;});
  expect(automaticFrame.getQuads().size()<=1400 && !automaticFrame.getQuads().equals(plainFrame.getQuads()),"System uses distinct bounded desktop glyph even when OS is dark");
  verifyTiling(automaticFrame,anchor,1);
  expect(lightFrame.getQuads().size()<=1400 && oblique.getQuads().size()<=1400,"bounded light and oblique geometry");
  verifyTiling(oblique,obliqueAnchor,1.3);
  verifyOpaqueTiles(controlFrame,anchor,1);
  verifyOpaqueTiles(lightFrame,anchor,1);
  verifyOpaqueTiles(automaticFrame,anchor,1);
  verifyOpaqueTiles(oblique,obliqueAnchor,1.3);
  var disabledFrame=Render3D.Companion.extract(CAMERA,c->{layout.drawPanel(c,new SpatialGlassMesh(anchor,1,.2),unavailable,null);return Unit.INSTANCE;});
  verifyOpaqueTiles(disabledFrame,anchor,1);
  verifyOpaqueSubmission(controlFrame);
  System.out.println("Spatial composite: "+controlFrame.getQuads().size()+" dark, "+lightFrame.getQuads().size()+" light quads");
  var cap=Render3D.Companion.extract(CAMERA,c->{
   for(int i=0;i<Render3D.MAX_PRIMITIVES;i++) if(!c.line(A,B,C,1)) throw new AssertionError();
   expect(!layout.drawPanel(c,mesh,state,SpatialTile.appearance),"partial frame cannot publish target");return Unit.INSTANCE;
  });
  expect(cap.getQuads().isEmpty(),"cap bounds UI");
 }
 static boolean opaque(Quad3D q) {
  return ((q.getColorA()&q.getColorB()&q.getColorC()&q.getColorD())>>>24)==255;
 }
 static void verifyOpaqueTiles(Frame3D frame,SpatialGlassAnchor anchor,double scale) {
  double area=0;boolean glass=false;
  for(var q:frame.getQuads()) {
   if(!opaque(q)){glass=true;continue;}
   var a=project(q.getA(),anchor);var b=project(q.getB(),anchor);
   var c=project(q.getC(),anchor);var d=project(q.getD(),anchor);
   area+=(cross(a,b,c)+cross(a,c,d))*.5;
  }
  double intended=3*(.49*.64-(4-Math.PI)*.105*.105)*scale*scale;
  expect(glass && Math.abs(area-intended)<.001*scale*scale,"whole button silhouettes opaque, including icons and borders, glass remains transparent");
 }
 static void verifyOpaqueSubmission(Frame3D frame) throws Exception {
  var pipelineField=net.minecraft.client.renderer.rendertype.RenderType.class.getDeclaredField("nonOitPipeline");
  pipelineField.setAccessible(true);
  for(boolean improved:new boolean[]{false,true}) {
   var storage=new SubmitNodeStorage();storage.setUseImprovedTransparency(improved);
   WorldRenderer.INSTANCE.submit(frame,new PoseStack(),storage);
   var nodes=new ArrayList<CustomFeatureRenderer.Submit>();
   storage.drainPhases(p->p.sortInto((node,flush)->nodes.add((CustomFeatureRenderer.Submit)node)));
   expect(nodes.size()==2,"opaque and translucent batches separated");
   int solidCount=0,glassCount=0;
   for(var node:nodes) {
    var type=node.renderType();var sink=new Sink();
    node.customGeometryRenderer().render(node.pose(),sink);
    var pipeline=(com.mojang.blaze3d.pipeline.RenderPipeline)pipelineField.get(type);
    var depth=pipeline.getDepthStencilState();
    expect(depth.depthTest()==com.mojang.renderpearl.api.pipeline.CompareOp.GREATER_THAN_OR_EQUAL,"both materials respect world depth");
    if(type==RenderTypes.debugQuads()){
     expect(type.hasBlending() && !depth.writeDepth(),"glass blends without writing depth");
     glassCount+=sink.colors.size()/4;
    }else{
     expect(!type.hasBlending() && !type.sortOnUpload() && depth.writeDepth(),"opaque controls write depth before translucent entities");
     expect(sink.colors.stream().allMatch(v->(v>>>24)==255),"opaque batch contains no translucent pixels");
     solidCount+=sink.colors.size()/4;
    }
   }
   expect(solidCount==frame.getQuads().stream().filter(WorldRenderProbe::opaque).count() && glassCount+solidCount==frame.getQuads().size(),"every face routed exactly once");
  }
 }
 static double[] project(Vertex3D vertex,SpatialGlassAnchor anchor) {
  Vec3 ct=vec(vertex).subtract(anchor.getCenter().subtract(CAMERA));
  return new double[]{ct.dot(anchor.getRight()),ct.dot(anchor.getUp()),ct.dot(anchor.getNormal())};
 }
 static double cross(double[] a,double[] b,double[] c){return (b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0]);}
 static void verifyTiling(Frame3D frame,SpatialGlassAnchor anchor,double scale) {
  var polygons=new ArrayList<double[][]>();var levels=new ArrayList<Double>();double area=0;boolean valid=true;
  for(var q:frame.getQuads()) {
   var a=project(q.getA(),anchor);var b=project(q.getB(),anchor);
   var c=project(q.getC(),anchor);var d=project(q.getD(),anchor);
   double t0=cross(a,b,c),t1=cross(a,c,d);
   valid &= Double.isFinite(t0) && Double.isFinite(t1) && t0>=-1e-8 && t1>=-1e-8;
   area+=(t0+t1)*.5;
   polygons.add(new double[][]{a,b,c,d});for(var v:new double[][]{a,b,c,d}) levels.add(v[1]);
  }
  expect(valid,"native quad triangulation non-inverted");
  double intended=(1.88*1.14-(4-Math.PI)*.205*.205)*scale*scale;
  expect(Math.abs(area-intended)<.002*scale*scale,"whole silhouette area preserved, no double-covered layers");
  levels.sort(Double::compare);
  var ys=new ArrayList<Double>();
  for(double y:levels) if(ys.isEmpty() || y-ys.getLast()>1e-5) ys.add(y);
  boolean disjoint=true;
  for(int k=0;k+1<ys.size() && disjoint;k++) {
   double y=(ys.get(k)+ys.get(k+1))*.5;
   var spans=new ArrayList<double[]>();
   for(var polygon:polygons) {
    double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
    for(int i=0;i<4;i++){
     double[] a=polygon[i],b=polygon[(i+1)%4];
     if((a[1]<=y && b[1]>y)||(b[1]<=y && a[1]>y)){
      double x=a[0]+(b[0]-a[0])*(y-a[1])/(b[1]-a[1]);min=Math.min(min,x);max=Math.max(max,x);
     }
    }
    if(max-min>1e-7) spans.add(new double[]{min,max});
   }
   spans.sort(java.util.Comparator.comparingDouble(v->v[0]));
   double right=Double.NEGATIVE_INFINITY;
   for(var span:spans){
    if(Double.isFinite(right) && Math.abs(span[0]-right)>2e-5){disjoint=false;break;}
    right=Math.max(right,span[1]);
   }
  }
  expect(disjoint,"all horizontal interiors exactly partition surface");
 }
 static java.util.List<PlanePoint> rectangle(double x,double y,double w,double h) {
  return List.of(new PlanePoint(x,y),new PlanePoint(x+w,y),new PlanePoint(x+w,y+h),new PlanePoint(x,y+h));
 }
 static double polygonArea(why.nully.cry.client.graphics.rendering.world.PlanarQuad<?> q) {
  var p=List.of(q.getA(),q.getB(),q.getC(),q.getD());double a=0;
  for(int i=0;i<4;i++){var from=p.get(i);var to=p.get((i+1)%4);a+=from.getX()*to.getY()-from.getY()*to.getX();}
  return a*.5;
 }
 static void compositor() {
  var compositor=PlanarMesh.INSTANCE;
  expect(compositor.over(0x0000ffff,0x80998877)==0x80998877,"transparent foreground identity");
  expect(compositor.over(0xff123456,0x80665544)==0xff123456,"opaque foreground identity");
  expect(compositor.over(0x80ff0000,0x800000ff)==0xc0aa0055,"straight alpha composition");
  expect(compositor.over(0x0000ff00,0x000000ff)==0,"zero alpha normalized");
  var cells=compositor.compose(List.of(new PaintRegion<>(rectangle(0,0,2,2),"base"),new PaintRegion<>(rectangle(1,1,2,2),"overlay")));
  double base=cells.stream().filter(q->q.getPaint().equals("base")).mapToDouble(WorldRenderProbe::polygonArea).sum();
  double over=cells.stream().filter(q->q.getPaint().equals("overlay")).mapToDouble(WorldRenderProbe::polygonArea).sum();
  expect(near(base,3)&&near(over,4),"overlapping source regions partition with topmost ownership");
  var diamond=List.of(new PlanePoint(1,-.5),new PlanePoint(2.5,1),new PlanePoint(1,2.5),new PlanePoint(-.5,1));
  var crossed=compositor.compose(List.of(new PaintRegion<>(rectangle(0,0,2,2),"base"),new PaintRegion<>(diamond,"overlay")));
  double visibleBase=crossed.stream().filter(q->q.getPaint().equals("base")).mapToDouble(WorldRenderProbe::polygonArea).sum();
  double visibleOverlay=crossed.stream().filter(q->q.getPaint().equals("overlay")).mapToDouble(WorldRenderProbe::polygonArea).sum();
  expect(near(visibleBase,.5)&&near(visibleOverlay,4.5),"crossing edges create correct additional bands");
 }
 static int maxGlassAlpha(){return 153;}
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
  spatialGlass();
  spatialControls();
  compositor();
  System.out.println("PASS: "+checks+" world-render checks (no visual GPU assertion)");
 }
}
