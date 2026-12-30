import java.util.List;
import java.util.HashSet;
import why.nully.cry.client.appkit.controls.ModuleIcons;
import why.nully.cry.client.appkit.layout.PanelRect;
import why.nully.cry.client.appkit.views.ClickGuiFrame;
import why.nully.cry.client.appkit.views.GuiPalette;
import why.nully.cry.client.core.config.Appearance;
import why.nully.cry.client.core.config.GlassPreference;
import why.nully.cry.client.graphics.materials.GlassDraw;
import why.nully.cry.client.graphics.rendering.Render2D;
import why.nully.cry.client.graphics.rendering.text.MsdfFace;

class ModuleIconsProbe {
 static int checks;
 static void expect(boolean v,String why) {if(!v) throw new AssertionError(why);checks++;}
 public static void main(String[] args) throws Exception {
  var commands=Render2D.class.getDeclaredField("commands");commands.setAccessible(true);
  for(var appearance:Appearance.values()) for(var mode:GlassPreference.values()) for(float size:new float[]{16,20,23,40}) {
   var colors=new HashSet<Integer>();
   for(String id:List.of("clickgui","dynamic_island","glasspreview","spatial_glass")) {
    var frame=new ClickGuiFrame(0,0,1,.8f,MsdfFace.regular,false,GuiPalette.Companion.of(appearance,mode));
    var r=new PanelRect(10,12,size,size);
    expect(ModuleIcons.draw(frame,r,id,size*.25f,.5f),"known module icon");
    var canvas=new Render2D(100,100,1);frame.paint(canvas);
    var list=(List<?>)commands.get(canvas);
    var glass=list.stream().filter(it->it.getClass().getSimpleName().equals("Glass")).toList();
    expect(glass.size()==1,"only one optical detail per icon");
    var field=glass.getFirst().getClass().getDeclaredField("item");field.setAccessible(true);
    var item=(GlassDraw)field.get(glass.getFirst());
    expect(item.getX()>=10 && item.getY()>=12 && item.getX()+item.getWidth()<=10+size && item.getY()+item.getHeight()<=12+size,"glass stays inside tile");
    expect((item.getMaterial().getRefraction()>0)==(mode==GlassPreference.liquid) && item.getBlurMultiplier()==null,"selected material and global blur");
    expect(Math.abs(item.getMaterial().getOpacity()-.68f)<.0001f,"uniform animated opacity");
    expect(colors.add(item.getMaterial().getTint()),"distinct palette");
   }
   expect(colors.size()==4,"all four module icons are unique");
  }
  var frame=new ClickGuiFrame(0,0,1,1,MsdfFace.regular,false,GuiPalette.Companion.of(Appearance.dark,GlassPreference.liquid));
  expect(!ModuleIcons.draw(frame,new PanelRect(0,0,20,20),"future_module",5,.5f),"unknown modules retain existing category icon");
  expect(!ModuleIcons.draw(frame,new PanelRect(0,0,0,0),"clickgui",5,.5f),"empty icon rejected");
  System.out.println("PASS: "+checks+" module icon checks (material, geometry and palette; no GPU assertion)");
 }
}
