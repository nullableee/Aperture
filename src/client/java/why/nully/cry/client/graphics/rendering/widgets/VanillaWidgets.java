package why.nully.cry.client.graphics.rendering.widgets;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import why.nully.cry.client.core.config.Appearance;
import why.nully.cry.client.core.config.AppearanceStore;

public final class VanillaWidgets {
 private VanillaWidgets() {}

 public enum Kind { button, highlighted, disabled, checkbox, checkboxHighlighted, checked, checkedHighlighted, slider }
 public record Palette(int top,int bottom,int rim) {}
 public record SliderLayout(float start,float end,float thumb,float trackY,float radius,int labelBottom) {}
 private record Point(float x,float y) {}
 private static final Point[] DIRECTIONS=directions();

 public static Kind kind(Identifier sprite) {
  if (!sprite.getNamespace().equals("minecraft")) return null;
  return switch(sprite.getPath()) {
   case "widget/button","widget/realms_button" -> Kind.button;
   case "widget/button_highlighted","widget/realms_button_highlighted" -> Kind.highlighted;
   case "widget/button_disabled","widget/realms_button_disabled" -> Kind.disabled;
   case "widget/checkbox" -> Kind.checkbox;
   case "widget/checkbox_highlighted" -> Kind.checkboxHighlighted;
   case "widget/checkbox_selected" -> Kind.checked;
   case "widget/checkbox_selected_highlighted" -> Kind.checkedHighlighted;
   default -> null;
  };
 }

 public static Palette palette(boolean light,boolean active,boolean highlighted) {
  if (!active) return light ? new Palette(0xff454b55,0xff353b45,0xff686e79) : new Palette(0xff373c45,0xff2b3038,0xff505663);
  if (highlighted) return light ? new Palette(0xff3e70a8,0xff285589,0xffa5d0ff) : new Palette(0xff416598,0xff294873,0xff8ebcff);
  return light ? new Palette(0xff626d7f,0xff49566b,0xff99a8bd) : new Palette(0xff525763,0xff333741,0xff767e8d);
 }

 public static boolean validBox(int x,int y,int width,int height) {
  return width>=4 && height>=4 && (long)x+width<=Integer.MAX_VALUE && (long)y+height<=Integer.MAX_VALUE;
 }

 public static SliderLayout sliderLayout(int x,int y,int width,int height,double value) {
  if (!validBox(x,y,width,height) || width<20 || height<17 || !Double.isFinite(value)) return null;
  float start=x+4f,end=x+width-4f;
  float thumb=start+(int)(Math.clamp(value,0.0,1.0)*(width-8));
  return new SliderLayout(start,end,thumb,y+height-4f,3f,y+height-7);
 }

 public static boolean sprite(GuiGraphicsExtractor graphics,GuiPipeline pipeline,Identifier sprite,int x,int y,int width,int height,int tint) {
  Kind kind=kind(sprite);
  if (kind==null || pipeline!=GuiPipeline.TEXTURED || (tint&0xffffff)!=0xffffff || !validBox(x,y,width,height)) return false;
  boolean checkbox=kind==Kind.checkbox || kind==Kind.checkboxHighlighted || kind==Kind.checked || kind==Kind.checkedHighlighted;
  if (checkbox && (width<9 || height<9)) return false;
  add(graphics,x,y,width,height,kind,kind!=Kind.disabled,kind==Kind.highlighted || kind==Kind.checkboxHighlighted || kind==Kind.checkedHighlighted,tint>>>24,null);
  return true;
 }

 public static boolean slider(GuiGraphicsExtractor graphics,int x,int y,int width,int height,double value,boolean active,boolean highlighted,float alpha) {
  SliderLayout layout=sliderLayout(x,y,width,height,value);
  if (layout==null) return false;
  add(graphics,x,y,width,height,Kind.slider,active,active && highlighted,Math.round(Math.clamp(alpha,0f,1f)*255f),layout);
  return true;
 }

 private static void add(GuiGraphicsExtractor graphics,int x,int y,int width,int height,Kind kind,boolean active,boolean highlighted,int alpha,SliderLayout layout) {
  if (alpha==0) return;
  var element=element(graphics.pose(),graphics.scissorStack.peek(),x,y,width,height,kind,AppearanceStore.INSTANCE.getCurrent()==Appearance.light,active,highlighted,alpha,layout);
  if (element!=null) graphics.guiRenderState.addGuiElement(element);
 }

 static GuiElementRenderState element(Matrix3x2fc original,ScreenRectangle scissor,int x,int y,int width,int height,Kind kind,boolean light,boolean active,boolean highlighted,int alpha,SliderLayout layout) {
  Matrix3x2f pose=new Matrix3x2f(original);
  ScreenRectangle bounds=new ScreenRectangle(x,y,width,height).transformMaxBounds(pose);
  if (scissor!=null) bounds=scissor.intersection(bounds);
  if (bounds==null) return null;
  return new Element(pose,scissor,bounds,x,y,width,height,kind,palette(light,active,highlighted),active,highlighted,alpha,layout);
 }

 private record Element(Matrix3x2fc pose,ScreenRectangle scissorArea,ScreenRectangle bounds,int x,int y,int width,int height,
  Kind kind,Palette palette,boolean active,boolean highlighted,int alpha,SliderLayout layout) implements GuiElementRenderState {
  @Override public GuiPipeline pipeline() { return GuiPipeline.DEFAULT; }
  @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }

  @Override public void buildVertices(VertexConsumer out) {
   boolean checked=kind==Kind.checked || kind==Kind.checkedHighlighted;
   boolean checkbox=checked || kind==Kind.checkbox || kind==Kind.checkboxHighlighted;
   Palette paint=checked ? new Palette(0xff3687df,0xff1465bb,highlighted ? 0xffc7e4ff : 0xff75b6f6) : palette;
   float radius=checkbox ? Math.min(width,height)*.28f : Math.min(width,height)*(width<=height*1.25f ? .34f : .45f);
   rounded(out,x+.3f,y+.3f,x+width-.3f,y+height-.3f,radius,paint,.7f,alpha,pose);
   if (checked) {
    float size=Math.min(width,height);
    float cx=x+width*.5f,cy=y+height*.5f;
    line(out,cx-size*.22f,cy,cx-size*.05f,cy+size*.16f,size*.105f,opacity(0xffffffff,alpha),pose);
    line(out,cx-size*.05f,cy+size*.16f,cx+size*.25f,cy-size*.18f,size*.105f,opacity(0xffffffff,alpha),pose);
   }
   if (layout!=null) {
    float start=layout.start,end=layout.end,thumb=layout.thumb,cy=layout.trackY,r=layout.radius;
    rounded(out,start-1.25f,cy-1.25f,end+1.25f,cy+1.25f,1.25f,new Palette(0xff252d3b,0xff252d3b,0xff8490a2),.35f,alpha,pose);
    if (thumb>start) {
     int blue=active ? 0xff4b9dff : 0xff78889b;
     rounded(out,start-1.25f,cy-1.25f,thumb+1.25f,cy+1.25f,1.25f,new Palette(blue,blue,blue),0f,alpha,pose);
    }
    Palette knob=active ? new Palette(0xfff8fbff,0xffc9d6e8,highlighted ? 0xff93ccff : 0xff8c9cb3) : new Palette(0xffa8b0bf,0xff8893a4,0xff707b8c);
    rounded(out,thumb-r,cy-r,thumb+r,cy+r,r,knob,.55f,alpha,pose);
   }
  }
 }

 private static Point[] directions() {
  Point[] result=new Point[24];
  for (int corner=0;corner<4;corner++) for (int i=0;i<6;i++) {
   double angle=-(1+corner+i/5.0)*Math.PI*.5;
   result[corner*6+i]=new Point((float)Math.cos(angle),(float)Math.sin(angle));
  }
  return result;
 }

 private static Point[] contour(float x0,float y0,float x1,float y1,float radius) {
  float r=Math.clamp(radius,0f,Math.min(x1-x0,y1-y0)*.5f);
  Point[] result=new Point[24];
  for (int corner=0;corner<4;corner++) {
   float cx=corner<2 ? x0+r : x1-r;
   float cy=corner==0 || corner==3 ? y0+r : y1-r;
   for (int i=0;i<6;i++) {
    Point n=DIRECTIONS[corner*6+i];
    result[corner*6+i]=new Point(cx+n.x*r,cy+n.y*r);
   }
  }
  return result;
 }

 private static void rounded(VertexConsumer out,float x0,float y0,float x1,float y1,float radius,Palette paint,float stroke,int alpha,Matrix3x2fc pose) {
  float extent=Math.min(x1-x0,y1-y0)*.5f;
  radius=Math.clamp(radius,0f,extent);
  float aa=Math.min(.65f,extent*.22f);
  float border=Math.min(stroke,extent*.22f);
  float inset=aa+border;
  Point[] outer=contour(x0,y0,x1,y1,radius),middle=contour(x0+aa,y0+aa,x1-aa,y1-aa,radius-aa);
  Point[] inner=border>0f ? contour(x0+inset,y0+inset,x1-inset,y1-inset,radius-inset) : middle;
  Point center=new Point((x0+x1)*.5f,(y0+y1)*.5f);
  int rim=opacity(paint.rim,alpha),transparent=paint.rim&0xffffff,c=gradient(paint,center.y,y0,y1,alpha);
  for (int i=0;i<outer.length;i++) {
   int j=(i+1)%outer.length;
   int edgeI=border>0f ? rim : gradient(paint,middle[i].y,y0,y1,alpha);
   int edgeJ=border>0f ? rim : gradient(paint,middle[j].y,y0,y1,alpha);
   quad(out,outer[i],outer[j],middle[j],middle[i],transparent,transparent,edgeJ,edgeI,pose);
   if (border>0f) quad(out,middle[i],middle[j],inner[j],inner[i],rim,rim,rim,rim,pose);
   int a=gradient(paint,inner[i].y,y0,y1,alpha),b=gradient(paint,inner[j].y,y0,y1,alpha);
   quad(out,inner[i],inner[j],center,center,a,b,c,c,pose);
  }
 }

 private static int gradient(Palette p,float y,float top,float bottom,int alpha) {
  float f=Math.clamp((y-top)/(bottom-top),0f,1f);
  int result=0xff000000;
  for (int shift=0;shift<24;shift+=8) {
   int a=p.top>>>shift&255,b=p.bottom>>>shift&255;
   result|=Math.round(a+(b-a)*f)<<shift;
  }
  return opacity(result,alpha);
 }

 private static int opacity(int color,int alpha) {
  return (color&0xffffff)|(((color>>>24)*alpha+127)/255<<24);
 }

 private static void line(VertexConsumer out,float ax,float ay,float bx,float by,float width,int color,Matrix3x2fc pose) {
  float dx=bx-ax,dy=by-ay,d=(float)Math.hypot(dx,dy),nx=-dy/d*width*.5f,ny=dx/d*width*.5f;
  quad(out,new Point(ax-nx,ay-ny),new Point(ax+nx,ay+ny),new Point(bx+nx,by+ny),new Point(bx-nx,by-ny),color,color,color,color,pose);
 }

 private static void quad(VertexConsumer out,Point a,Point b,Point c,Point d,int ca,int cb,int cc,int cd,Matrix3x2fc pose) {
  out.addVertexWith2DPose(pose,a.x,a.y).setColor(ca);
  out.addVertexWith2DPose(pose,b.x,b.y).setColor(cb);
  out.addVertexWith2DPose(pose,c.x,c.y).setColor(cc);
  out.addVertexWith2DPose(pose,d.x,d.y).setColor(cd);
 }
}
