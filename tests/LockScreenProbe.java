import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.List;
import why.nully.cry.client.appkit.views.LockAction;
import why.nully.cry.client.appkit.views.LockScreenLayout;
import why.nully.cry.client.appkit.views.LockScreenView;
import why.nully.cry.client.core.config.Appearance;
import why.nully.cry.client.core.config.GlassPreference;
import why.nully.cry.client.graphics.animation.UiMotion;
import why.nully.cry.client.graphics.materials.GlassDraw;
import why.nully.cry.client.graphics.rendering.Render2D;

class LockScreenProbe {
 static int checks;
 static void expect(boolean v,String why) {if(!v) throw new AssertionError(why);checks++;}
 static Object field(Object o,String name) throws Exception {
  var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
 }
 static List<String> text(List<?> queue) throws Exception {
  var result=new ArrayList<String>();
  for(var q:queue) if(q.getClass().getSimpleName().equals("Text"))
   for(var run:(List<?>)field(q,"runs")) result.add((String)field(run,"text"));
  return result.stream().distinct().toList();
 }
 public static void main(String[] args) throws Exception {
  var asset="/assets/aperture/textures/gui/lock_wallpaper.png";
  try(var stream=new DataInputStream(LockScreenProbe.class.getResourceAsStream(asset))) {
   expect(stream.readLong()==0x89504e470d0a1a0aL,"packaged PNG");
   expect(stream.readInt()==13 && stream.readInt()==0x49484452,"IHDR first");
   int iw=stream.readInt(),ih=stream.readInt();
   expect(iw>1000 && ih>700 && iw<=2048 && ih<=1280,"wallpaper has a bounded photographic resolution");
  }
  expect(LockScreenProbe.class.getResource(asset+".mcmeta")!=null,"linear filtered wallpaper");
  for(int w:new int[]{48,100,160,320,480,640,854,1920,3840}) for(int h:new int[]{48,100,180,240,320,400,720,1080,2160})
   for(float p:new float[]{0,.001f,.1f,.6999f,.7f,.9999f,1}) {
    var l=LockScreenLayout.Companion.fit(w,h,p);var dock=l.getDock();
    expect(dock.getX()>=0 && dock.getY()>=h*.8f && dock.getRight()<=w+.001f && dock.getBottom()<=h+.001f,"dock anchored at bottom with no clipping");
    expect(l.getDateY()<l.getClockY() && l.getClockY()<h*.32f && l.getIdentityY()>h*.7f,"clock and mark frame the scene");
    var uv=l.crop(2048,1280);
    expect(uv.getX()>=0 && uv.getY()>=0 && uv.getRight()<=1.00001f && uv.getBottom()<=1.00001f,"cover crop inside photo");
    expect(Math.abs(uv.getX()+uv.getW()/2-.5f)<.00001f && Math.abs(uv.getY()+uv.getH()/2-.5f)<.00001f,"centered photo");
    expect(Math.abs((uv.getW()*2048/(uv.getH()*1280))/(w/(float)h)-1)<.00001f,"photo never stretched");
    float last=dock.getX();
    for(var action:LockAction.values()) {
     var tile=l.tile(action);
     expect(tile.getX()>last && tile.getRight()<dock.getRight(),"tiles have disjoint horizontal hit bounds");
     expect(tile.getY()>dock.getY() && tile.getBottom()<dock.getBottom(),"tile stays inside dock");
     expect(l.hit(tile.getX()+tile.getW()/2,tile.getY()+tile.getH()/2)==(p<.7f?null:action),"hidden tiles cannot receive mouse actions");
     last=tile.getRight();
    }
   }
  var before=LockScreenLayout.Companion.fit(640,400,0).crop(2048,1280);
  var after=LockScreenLayout.Companion.fit(640,400,1).crop(2048,1280);
  expect(after.getW()<before.getW() && after.getW()>before.getW()*.94f,"gentle wallpaper zoom");
  UiMotion.INSTANCE.setReduced(true);
  try {expect(before.equals(LockScreenLayout.Companion.fit(640,400,1).crop(2048,1280)),"stationary wallpaper with reduced motion");}
  finally {UiMotion.INSTANCE.setReduced(false);}
  for(var appearance:Appearance.values()) for(var glass:GlassPreference.values()) {
   var view=new LockScreenView();
   view.frame(640,400,0,0,false,0,null);
   expect(!view.getReady(),"locked screen rejects navigation");
   var locked=new Render2D(640,400,1);
   view.paint(locked,"13:45","Wed, Dec 30","Continue",LockAction::name,null,appearance,glass,null,a->true);
   var closed=(List<?>)field(locked,"commands");
   expect(closed.stream().noneMatch(it->it.getClass().getSimpleName().equals("Glass")),"no glass capture while locked");
   expect(text(closed).equals(List.of("Wed, Dec 30","13:45","Aperture","Continue")),"only lock identity, clock and continue before reveal");
   view.frame(640,400,0,0,true,50_000_000L,null);
   expect(!view.getReady(),"early reveal cannot activate a tile");
   for(int i=1;i<=24;i++) view.frame(640,400,0,0,true,i*100_000_000L,null);
   expect(view.getReady(),"completed reveal permits navigation");
   var reveal=new Render2D(640,400,1);
   view.paint(reveal,"13:45","Wed, Dec 30","Continue",LockAction::name,LockAction.options,appearance,glass,null,a->true);
   var queue=(List<?>)field(reveal,"commands");
   var names=queue.stream().map(it->it.getClass().getSimpleName()).toList();
   expect(java.util.Collections.frequency(names,"Backdrop")==1 && java.util.Collections.frequency(names,"Glass")==1 && names.indexOf("Backdrop")<names.indexOf("Glass"),"one desktop backdrop capture before dock glass");
   var draw=(GlassDraw)field(queue.get(names.indexOf("Glass")),"item");
   expect((draw.getMaterial().getRefraction()>0)==(glass==GlassPreference.liquid) && draw.getBlurMultiplier()==null,"selected real material and global blur");
   expect(text(queue).equals(List.of("options")),"only keyboard-focused tile gets label; clock and identity fully gone");
   var tile=LockScreenLayout.Companion.fit(640,400,1).tile(LockAction.realms);
   view.frame(640,400,tile.getX()+3,tile.getY()+3,true,3_000_000_000L,null);
   var disabled=new Render2D(640,400,1);
   view.paint(disabled,"13:45","Wed, Dec 30","Continue",LockAction::name,null,appearance,glass,"Not available",a->a!=LockAction.realms);
   expect(text((List<?>)field(disabled,"commands")).equals(List.of("Not available")),"hovered restricted tile reports restriction, without duplicating stale focused label");
   view.frame(640,400,0,0,true,3_100_000_000L,null);
   var idle=new Render2D(640,400,1);
   view.paint(idle,"13:45","Wed, Dec 30","Continue",LockAction::name,null,appearance,glass,null,a->true);
   expect(text((List<?>)field(idle,"commands")).isEmpty(),"idle desktop does not show distracting app labels");
  }
  System.out.println("PASS: "+checks+" Lock Screen checks");
 }
}
