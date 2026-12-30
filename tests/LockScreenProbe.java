import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import why.nully.cry.client.appkit.views.LockAction;
import why.nully.cry.client.appkit.views.LockScreenLayout;
import why.nully.cry.client.appkit.views.LockScreenView;
import why.nully.cry.client.core.config.Appearance;
import why.nully.cry.client.core.config.GlassPreference;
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
 static String label(LockAction a) {
  return switch(a) {
   case singleplayer -> "Singleplayer";
   case multiplayer -> "Multiplayer";
   case realms -> "Realms";
   case options -> "Settings";
   case vanilla -> "Esc: Minecraft menu";
   case quit -> "Quit Game";
  };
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
   for(int mr=0;mr<=5;mr++) for(int rr=0;rr<=5;rr++) {
    var l=LockScreenLayout.Companion.fit(w,h,mr,rr,96,44);
    var single=l.target(LockAction.singleplayer);var multi=l.target(LockAction.multiplayer);
    var realms=l.target(LockAction.realms);var options=l.target(LockAction.options);
    expect(l.getTitleY()>0 && l.getTitleY()<single.getY(),"brand remains above game actions");
    expect(single.getY()<multi.getY() && multi.getBottom()<realms.getY() && realms.getY()==options.getY(),"primary actions, then secondary row");
    expect(single.getW()>realms.getW() && single.getH()>realms.getH(),"gameplay has priority");
    var uv=l.crop(2048,1280);
    expect(uv.getX()>=0 && uv.getY()>=0 && uv.getRight()<=1.00001f && uv.getBottom()<=1.00001f,"cover crop inside photo");
    expect(Math.abs((uv.getW()*2048/(uv.getH()*1280))/(w/(float)h)-1)<.00001f,"photo never stretched");
    for(var action:LockAction.values()) {
     var r=l.target(action);
     expect(r.getX()>=0 && r.getY()>=0 && r.getRight()<=w+.001f && r.getBottom()<=h+.001f,"visible action on screen");
     expect(l.hit(r.getX()+r.getW()/2,r.getY()+r.getH()/2)==action,"direct navigation at first layout");
     for(var other:LockAction.values()) if(other!=action) expect(!r.intersects(l.target(other)),"hit areas never overlap");
     if(mr>0) expect(!r.intersects(l.reason(LockAction.multiplayer)),"allow space for multiplayer restriction");
     if(rr>0) expect(!r.intersects(l.reason(LockAction.realms)),"allow space for Realms restriction");
    }
    expect(l.hit(w*.5f,h-6*l.getScale())==null,"no action in empty footer space");
   }
  var normal=LockScreenLayout.Companion.fit(640,400,0,0,96,44);
  var title=normal.getTitleY();var single=normal.target(LockAction.singleplayer);
  expect(title>400*.32f && title<400*.46f && single.getW()<=640*.35f,"compact central brand and action column");
  for(var appearance:Appearance.values()) for(var glass:GlassPreference.values()) {
   var view=new LockScreenView();
   var l=view.frame(640,400,0,0,null,null,null,label(LockAction.vanilla),label(LockAction.quit),0);
   var tile=l.target(LockAction.quit);
   expect(tile.getW()<80*l.getScale(),"quit hit area follows actual short label");
   expect(view.hit(tile.getX()-5,tile.getY()+5)==null,"click beside quit does not quit");
   var first=new Render2D(640,400,1);
   view.paint(first,LockScreenProbe::label,null,appearance,glass);
   var queue=(List<?>)field(first,"commands");
   var names=queue.stream().map(it->it.getClass().getSimpleName()).toList();
   expect(Collections.frequency(names,"Backdrop")==1 && Collections.frequency(names,"Glass")==2 && names.indexOf("Backdrop")<names.indexOf("Glass"),"one shared backdrop for the two primary glasses");
   var draws=new ArrayList<GlassDraw>();
   for(var item:queue) if(item.getClass().getSimpleName().equals("Glass")) draws.add((GlassDraw)field(item,"item"));
   expect(draws.get(0).getMaterial().getTint()!=draws.get(1).getMaterial().getTint(),"singleplayer uses distinct accent, multiplayer neutral");
   for(var draw:draws) expect((draw.getMaterial().getRefraction()>0)==(glass==GlassPreference.liquid) && draw.getBlurMultiplier()==null,"selected real material and global blur");
   var labels=text(queue);
   expect(labels.contains("Aperture") && labels.size()==7,"brand and all six labels visible immediately");
   for(var a:LockAction.values()) expect(labels.contains(label(a)),"permanent label "+a);
   String denied="Multiplayer is disabled. Please check your Microsoft account settings.";
   var blocked=view.frame(640,400,0,0,LockAction.multiplayer,denied,denied,label(LockAction.vanilla),label(LockAction.quit),100_000_000);
   var message=blocked.reason(LockAction.multiplayer);
   expect(message.getH()>10*blocked.getScale(),"multi-line restriction gets room");
   expect(blocked.reason(LockAction.realms).getH()==0,"same restrictions are explained once");
   var restricted=new Render2D(640,400,1);
   view.paint(restricted,LockScreenProbe::label,LockAction.multiplayer,appearance,glass);
   var reason=text((List<?>)field(restricted,"commands"));
   expect(reason.contains("Multiplayer") && reason.contains("Realms") && String.join(" ",reason).contains(denied),"full denial text visible without hover");
   var separate=view.frame(640,400,0,0,null,null,"Realms is not available for your account.",label(LockAction.vanilla),label(LockAction.quit),200_000_000);
   expect(separate.reason(LockAction.realms).getH()>0 && separate.reason(LockAction.multiplayer).getH()==0,"Realms-only restriction shown independently");
  }
  System.out.println("PASS: "+checks+" launcher checks");
 }
}
