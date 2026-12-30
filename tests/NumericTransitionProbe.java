import java.util.ArrayList;
import java.util.List;
import java.lang.reflect.Field;
import why.nully.cry.client.appkit.activity.IslandActivity;
import why.nully.cry.client.appkit.activity.IslandKind;
import why.nully.cry.client.appkit.views.DynamicIslandView;
import why.nully.cry.client.graphics.animation.NumericTransition;
import why.nully.cry.client.graphics.animation.UiMotion;
import why.nully.cry.client.graphics.rendering.Render2D;
import why.nully.cry.client.graphics.rendering.text.TextRun;

class NumericTransitionProbe {
 static int checks;
 static void expect(boolean v,String why) { if (!v) throw new AssertionError(why);checks++; }
 static boolean near(float a,float b) { return Math.abs(a-b)<.0002f; }
 static void settled(NumericTransition t,String value,String why) {
  var f=t.frame(value);
  expect(f.getPrevious()==null && f.getProgress()==1f,why);
 }
 static IslandActivity activity(String value,IslandKind kind) {
  return new IslandActivity(kind.name(),kind,"Time","",value,null,true,null,null);
 }
 static List<TextRun> digits(DynamicIslandView view,String value,long now,boolean expanded,IslandKind kind) throws Exception {
  var canvas=new Render2D(640,320,1);
  view.paint(canvas,List.of(activity(value,kind)),expanded,true,now);
  Field commands=Render2D.class.getDeclaredField("commands");commands.setAccessible(true);
  var result=new ArrayList<TextRun>();
  for (Object command:(List<?>)commands.get(canvas)) if (command.getClass().getSimpleName().equals("Text")) {
   Field runs=command.getClass().getDeclaredField("runs");runs.setAccessible(true);
   for (Object item:(List<?>)runs.get(command)) {
    TextRun run=(TextRun)item;
    if (run.getText().length()==1 && "0123456789:".contains(run.getText())) result.add(run);
   }
  }
  return result;
 }
 static void render(boolean expanded,IslandKind kind) throws Exception {
  var view=new DynamicIslandView((id,action,position)->kotlin.Unit.INSTANCE);
  boolean down=kind==IslandKind.timer;
  String old=down?"00:11":"00:10",next=down?"00:10":"00:11";
  var first=digits(view,old,0,expanded,kind);
  expect(first.size()==5,"initial timestamp uses fixed slots");
  digits(view,next,1_000_000_000L,expanded,kind);
  var middle=digits(view,next,1_095_000_000L,expanded,kind);
  expect(middle.size()==6,"only changed digit receives outgoing and incoming runs");
  for(int i=0;i<4;i++) {
   var a=first.get(i);var b=middle.get(i);
   expect(a.getText().equals(b.getText()) && near(a.getX(),b.getX()) && near(a.getY(),b.getY()) && a.getColor()==b.getColor(),"unchanged digit/colon remains stationary");
  }
  var a=middle.get(4);var b=middle.get(5);float base=first.get(4).getY();
  expect(down?(a.getY()>base && b.getY()<base):(a.getY()<base && b.getY()>base),"counting direction controls vertical transition");
  expect(a.getColor()>>>24==128 && b.getColor()>>>24==128,"equal crossfade at midpoint");
  var last=digits(view,next,1_200_000_000L,expanded,kind);
  expect(last.size()==5 && near(last.get(4).getY(),base),"animation settles without drift");
  for(int i=0;i<4;i++) expect(near(first.get(i).getX(),last.get(i).getX()),"proportional digits do not change positions of unchanged slots");
  UiMotion.INSTANCE.setReduced(true);
  var reduced=digits(view,old,2_000_000_000L,expanded,kind);
  expect(reduced.size()==5,"reduced motion never produces extra layers");
  UiMotion.INSTANCE.setReduced(false);
 }
 public static void main(String[] args) throws Exception {
  expect(NumericTransition.seconds("00:00")==0L,"zero");
  expect(NumericTransition.seconds("59:59")==3599L,"maximum minute form");
  expect(NumericTransition.seconds("1:00:00")==3600L,"hour form");
  expect(NumericTransition.seconds("9999999999:59:59")==36_000_000_000_000L-1,"bounded hour form");
  for(String bad:List.of("","1:00","00:60","60:00","1:60:00","-1:00:00","00-00","0::00","x0:00","99999999999:59:59")) expect(NumericTransition.seconds(bad)==null,"reject malformed "+bad);
  var t=new NumericTransition();
  t.update("00:59",true,0L,false);settled(t,"00:59","first observation snaps");
  t.update("00:58",true,1_000_000_000L,false);
  expect(t.frame("00:58").getPrevious().equals("00:59") && t.frame("00:58").getProgress()==0f && t.frame("00:58").getDirection()==-1f,"adjacent timer decrements");
  t.update("00:58",true,1_095_000_000L,false);
  expect(near(t.frame("00:58").getProgress(),.5f),"time-based easing midpoint");
  settled(t,"00:57","stale crossfade layer never inherits another timestamp's animation");
  t.update("00:58",true,1_190_000_000L,false);settled(t,"00:58","duration bounded");
  t.update("00:50",true,2_000_000_000L,false);settled(t,"00:50","skipping multiple seconds snaps");
  t.update("00:49",true,2_100_000_000L,false);
  t.update("00:48",true,2_200_000_000L,false);settled(t,"00:48","overlapping transition snaps");
  t.update("00:47",true,2_300_000_000L,false);
  t.update("00:47",true,2_350_000_000L,true);settled(t,"00:47","reduced motion midflight snaps");
  t.update("00:46",true,1_000L,false);settled(t,"00:46","rewound clock snaps");
  t.update("00:45",true,2_000_000_000L,false);settled(t,"00:45","long frame gap snaps");
  t.update(null,true,2_100_000_000L,false);
  t.update("00:44",true,2_200_000_000L,false);settled(t,"00:44","hidden activity clears previous digits");
  t.reset();
  t.update("59:59",false,0L,false);
  t.update("1:00:00",false,1_000_000_000L,false);settled(t,"1:00:00","hour-width rollover snaps");
  t.update("1:00:01",false,2_000_000_000L,false);
  expect(t.frame("1:00:01").getPrevious().equals("1:00:00") && t.frame("1:00:01").getDirection()==1f,"stopwatch increments");
  t.update("1:00:00",false,2_200_000_000L,false);settled(t,"1:00:00","stopwatch backward restart snaps");
  boolean old=UiMotion.INSTANCE.getReduced();
  try {
   UiMotion.INSTANCE.setReduced(false);
   for(boolean expanded:new boolean[]{false,true}) for(var kind:new IslandKind[]{IslandKind.timer,IslandKind.stopwatch}) render(expanded,kind);
  } finally { UiMotion.INSTANCE.setReduced(old); }
  System.out.println("PASS: "+checks+" numeric content transition checks (timing, layout and queued text; no GPU assertion)");
 }
}
