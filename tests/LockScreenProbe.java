import java.util.Arrays;
import java.util.EnumMap;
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
 public static void main(String[] args) throws Exception {
  for(int w:new int[]{48,100,160,320,480,640,854,1920,3840}) for(int h:new int[]{48,100,180,240,320,400,720,1080,2160})
   for(float p:new float[]{0,.001f,.1f,.6999f,.7f,.9999f,1}) {
    var l=LockScreenLayout.Companion.fit(w,h,p);
    var dock=l.getDock();
    expect(dock.getX()>=0 && dock.getY()>=0 && dock.getRight()<=w+.001f && dock.getBottom()<=h+.001f,"dock stays on screen");
    float last=dock.getX();
    for(var action:LockAction.values()) {
     var tile=l.tile(action);
     expect(tile.getX()>last && tile.getRight()<dock.getRight(),"tiles have disjoint horizontal hit bounds");
     expect(tile.getY()>dock.getY() && tile.getBottom()<dock.getBottom(),"tile stays inside dock");
     expect(l.hit(tile.getX()+tile.getW()/2,tile.getY()+tile.getH()/2)==(p<.7f?null:action),"hidden tiles cannot receive mouse actions");
     last=tile.getRight();
    }
   }
  var labels=new EnumMap<LockAction,String>(LockAction.class);
  Arrays.stream(LockAction.values()).forEach(a->labels.put(a,a.name()));
  var commands=Render2D.class.getDeclaredField("commands");
  commands.setAccessible(true);
  for(var appearance:Appearance.values()) for(var glass:GlassPreference.values()) {
   var view=new LockScreenView();
   view.frame(640,400,0,0,false,0);
   expect(!view.getReady(),"locked screen rejects navigation");
   var locked=new Render2D(640,400,1);
   view.paint(locked,"13:45","Tuesday","Continue","Esc",labels,null,appearance,glass,null,a->true);
   expect(((List<?>)commands.get(locked)).stream().noneMatch(it->it.getClass().getSimpleName().equals("Glass")),"no glass capture while locked");
   view.frame(640,400,0,0,true,50_000_000L);
   expect(!view.getReady(),"early reveal cannot activate a tile");
   for(int i=1;i<=12;i++) view.frame(640,400,0,0,true,i*100_000_000L);
   expect(view.getReady(),"completed reveal permits navigation");
   var reveal=new Render2D(640,400,1);
   view.paint(reveal,"13:45","Tuesday","Continue","Esc",labels,LockAction.options,appearance,glass,null,a->true);
   var queue=(List<?>)commands.get(reveal);
   var names=queue.stream().map(it->it.getClass().getSimpleName()).toList();
   expect(names.contains("Backdrop") && names.contains("Glass") && names.indexOf("Backdrop")<names.indexOf("Glass"),"wallpaper captured before glass");
   var command=queue.get(names.indexOf("Glass"));
   var field=command.getClass().getDeclaredField("item");field.setAccessible(true);
   var draw=(GlassDraw)field.get(command);
   expect((draw.getMaterial().getRefraction()>0)==(glass==GlassPreference.liquid) && draw.getBlurMultiplier()==null,"selected real material and global blur");
  }
  System.out.println("PASS: "+checks+" Lock Screen checks");
 }
}
