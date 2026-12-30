import why.nully.cry.client.core.config.*;
import why.nully.cry.client.core.functions.Category;
import why.nully.cry.client.core.functions.Function;
import why.nully.cry.client.core.settings.*;
import why.nully.cry.client.appkit.windows.SetupSelection;
import why.nully.cry.client.appkit.views.SetupTarget;
import why.nully.cry.client.appkit.views.SetupStage;
import why.nully.cry.client.appkit.views.SetupLayout;
import why.nully.cry.client.appkit.windows.ChoiceMenuSelection;
import kotlin.Unit;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

class SystemAppearanceProbe {
 static int count=0;
 static void expect(boolean v) { if(!v) throw new AssertionError("case "+(count+1)); ++count; }
 static AppearanceCommandResult ok(String text) {return new AppearanceCommandResult(0,text);}
 static Appearance detect(String os,String desktop,Map<String,AppearanceCommandResult> fixtures) {
  return new SystemAppearanceDetector(os,desktop,args->fixtures.get(args.getFirst()),()->Unit.INSTANCE).detect();
 }
 static final class Fixture extends Function {
  final ExternalChoiceSetting appearance,glass;
  final BooleanSetting regular;
  Fixture(AtomicReference<String> preference,AtomicReference<String> material,AtomicInteger writes) {
   super("Fixture",Category.visual);
   appearance=setting(new ExternalChoiceSetting("appearance","Appearance","system",
    List.of(new ChoiceOption("system","System"),new ChoiceOption("dark","Dark"),new ChoiceOption("light","Light")),
    "Global",preference::get,id->{writes.incrementAndGet();if(id.equals("dark"))return false;preference.set(id);return true;}),()->true);
   glass=setting(new ExternalChoiceSetting("glass","Glass material","liquid",
    List.of(new ChoiceOption("frosted","Frosted Glass"),new ChoiceOption("liquid","Liquid Glass")),
    "Global",material::get,id->{writes.incrementAndGet();material.set(id);return true;}),()->true);
   regular=setting(new BooleanSetting("ordinary","Ordinary",false,""),()->true);
  }
 }
 public static void main(String[] args) throws Exception {
  expect(detect("Linux","GNOME",Map.of("gdbus",ok("(<<uint32 1>>,)")))==Appearance.dark);
  expect(detect("Linux","KDE",Map.of("gdbus",ok("(<uint32 2>,)")))==Appearance.light);
  expect(detect("Linux","GNOME",Map.of("gdbus",ok("(<<uint32 0>>,)"),"gsettings",ok("'prefer-light'")))==Appearance.light);
  expect(detect("Linux","GNOME",Map.of("gsettings",ok("'prefer-dark'")))==Appearance.dark);
  expect(detect("Linux","GNOME",Map.of("gsettings",ok("'default'")))==Appearance.light);
  expect(detect("Linux","KDE",Map.of("kreadconfig6",ok("32,34,41")))==Appearance.dark);
  expect(detect("Linux","Plasma",Map.of("kreadconfig5",ok("244,245,242")))==Appearance.light);
  expect(detect("Linux","KDE",Map.of("kreadconfig6",ok("400,3,7")))==null);
  expect(detect("Linux","sway",Map.of("gdbus",ok("(<<uint32 7>>,)")))==null);
  expect(detect("Linux","GNOME",Map.of("kreadconfig6",ok("32,34,41")))==null);
  expect(detect("Mac OS X","",Map.of("/usr/bin/defaults",ok("Dark\n")))==Appearance.dark);
  expect(detect("Mac OS X","",Map.of("/usr/bin/defaults",new AppearanceCommandResult(1,"The domain/default pair of (kCFPreferencesAnyApplication, AppleInterfaceStyle) does not exist")))==Appearance.light);
  expect(detect("Mac OS X","",Map.of("/usr/bin/defaults",new AppearanceCommandResult(1,"Permission denied")))==null);
  expect(detect("Windows 11","",Map.of("reg.exe",ok("    AppsUseLightTheme    REG_DWORD    0x0\r\n")))==Appearance.dark);
  expect(detect("Windows 11","",Map.of("reg.exe",ok("    AppsUseLightTheme    REG_DWORD    0x00000001\r\n")))==Appearance.light);
  expect(detect("Windows 11","",Map.of("reg.exe",ok("    AppsUseLightTheme    REG_DWORD    0x2\r\n")))==null);
  expect(detect("Other","",Map.of())==null);

  ArrayDeque<Runnable> tasks=new ArrayDeque<>();
  AtomicReference<Appearance> detected=new AtomicReference<>(Appearance.light);
  AtomicInteger reads=new AtomicInteger();
  SystemAppearanceMonitor monitor=new SystemAppearanceMonitor(()->{reads.incrementAndGet();return detected.get();},100L,job->{tasks.add(job);return Unit.INSTANCE;});
  expect(monitor.getLast()==Appearance.dark);
  monitor.tick(false,0);expect(tasks.isEmpty() && reads.get()==0);
  monitor.tick(true,0);monitor.tick(true,100);expect(tasks.size()==1 && reads.get()==0);
  tasks.remove().run();expect(monitor.getLast()==Appearance.light);
  monitor.tick(true,99);expect(tasks.isEmpty());
  monitor.tick(true,100);detected.set(null);tasks.remove().run();
  expect(monitor.getLast()==Appearance.light);
  monitor.tick(true,200);detected.set(Appearance.dark);tasks.remove().run();
  expect(monitor.getLast()==Appearance.dark);
  expect(AppearancePreference.light.resolve(monitor.getLast())==Appearance.light);
  expect(AppearancePreference.system.resolve(monitor.getLast())==Appearance.dark);
  monitor.tick(false,201);monitor.tick(true,201);expect(tasks.size()==1);
  monitor.close();detected.set(Appearance.light);tasks.remove().run();
  monitor.tick(true,400);expect(tasks.isEmpty() && monitor.getLast()==Appearance.dark);
  expect(AppearancePreference.system.next()==AppearancePreference.dark && AppearancePreference.dark.next()==AppearancePreference.light && AppearancePreference.light.next()==AppearancePreference.system);

  AtomicReference<AppearancePreference> saved=new AtomicReference<>();
  AtomicReference<GlassPreference> savedGlass=new AtomicReference<>();
  AtomicInteger attempts=new AtomicInteger();
  SetupSelection selection=new SetupSelection(AppearancePreference.system,GlassPreference.liquid,(p,g)->{attempts.incrementAndGet();saved.set(p);savedGlass.set(g);return true;});
  expect(selection.getStage()==SetupStage.appearance && selection.getSelected()==AppearancePreference.system && selection.getSelectedGlass()==GlassPreference.liquid && selection.getFocus()==SetupTarget.system);
  expect(!selection.activate(SetupTarget.frosted) && !selection.activate(SetupTarget.backButton) && selection.getFocus()==SetupTarget.system && selection.getSelectedGlass()==GlassPreference.liquid);
  selection.horizontal(1);expect(selection.getSelected()==AppearancePreference.dark);
  selection.horizontal(1);expect(selection.getSelected()==AppearancePreference.light);
  selection.horizontal(1);expect(selection.getSelected()==AppearancePreference.system);
  selection.down();expect(selection.getFocus()==SetupTarget.continueButton);
  selection.horizontal(1);expect(selection.getFocus()==SetupTarget.continueButton && attempts.get()==0);
  selection.cycle(1);expect(selection.getFocus()==SetupTarget.system);
  selection.cycle(-1);expect(selection.getFocus()==SetupTarget.continueButton);
  expect(!selection.activate(selection.getFocus()) && selection.getStage()==SetupStage.material && selection.getFocus()==SetupTarget.liquid && attempts.get()==0);
  expect(!selection.activate(SetupTarget.dark) && selection.getSelected()==AppearancePreference.system);
  selection.horizontal(-1);expect(selection.getSelectedGlass()==GlassPreference.frosted);
  selection.down();expect(selection.getFocus()==SetupTarget.continueButton);
  selection.horizontal(-1);expect(selection.getFocus()==SetupTarget.backButton && attempts.get()==0);
  expect(!selection.activate(selection.getFocus()) && selection.getStage()==SetupStage.appearance && attempts.get()==0 && selection.getSelectedGlass()==GlassPreference.frosted);
  selection.horizontal(1);expect(selection.getSelected()==AppearancePreference.dark);
  selection.down();expect(!selection.activate(selection.getFocus()) && selection.getFocus()==SetupTarget.frosted && selection.getStage()==SetupStage.material);
  selection.cycle(-1);expect(selection.getFocus()==SetupTarget.continueButton);
  selection.up();expect(selection.getFocus()==SetupTarget.frosted);
  selection.down();expect(selection.activate(selection.getFocus()) && saved.get()==AppearancePreference.dark && savedGlass.get()==GlassPreference.frosted && attempts.get()==1);
  SetupSelection failed=new SetupSelection(AppearancePreference.dark,GlassPreference.liquid,(p,g)->false);
  failed.activate(SetupTarget.light);
  expect(!failed.activate(SetupTarget.continueButton) && !failed.getError() && failed.getStage()==SetupStage.material);
  failed.activate(SetupTarget.frosted);
  expect(!failed.activate(SetupTarget.continueButton) && failed.getError() && failed.getStage()==SetupStage.material);
  expect(failed.getSelected()==AppearancePreference.light && failed.getSelectedGlass()==GlassPreference.frosted);
  failed.activate(SetupTarget.backButton);expect(!failed.getError() && failed.getFocus()==SetupTarget.light && failed.getSelectedGlass()==GlassPreference.frosted);
  failed.activate(SetupTarget.continueButton);
  failed.activate(SetupTarget.liquid);expect(!failed.getError() && failed.getSelectedGlass()==GlassPreference.liquid);
  for(float[] dimensions:new float[][]{{800f,600f},{320f,180f},{853f,420f}}){
   for(var stage:SetupStage.values()){
    SetupLayout layout=SetupLayout.Companion.fit(dimensions[0],dimensions[1],stage,7f);
    expect(stage.getTargets().size()==4 && layout.getStage()==stage);
    for(var target:stage.getTargets()){
     var r=layout.target(target);
     expect(layout.hit(r.getX()+r.getW()/2,r.getY()+r.getH()/2)==target);
     expect(r.getX()>=0 && r.getY()>=0 && r.getX()+r.getW()<=dimensions[0] && r.getY()+r.getH()<=dimensions[1]);
    }
    for(var target:SetupTarget.values()){
     if(stage.getTargets().contains(target))continue;
     var r=layout.target(target);
     expect(layout.hit(r.getX()+r.getW()/2,r.getY()+r.getH()/2)!=target);
    }
   }
  }

  Path dir=Files.createTempDirectory("system-appearance-fixture-");
  try {
   Files.writeString(dir.resolve("settings.json"),"{\"version\":1,\"functions\":{\"fixture\":{\"appearance\":\"dark\",\"glass\":\"frosted\",\"ordinary\":true}}}");
   AtomicReference<String> preference=new AtomicReference<>("light"),material=new AtomicReference<>("liquid");AtomicInteger writes=new AtomicInteger();
   Fixture fn=new Fixture(preference,material,writes);
   SettingsConfig settings=new SettingsConfig(dir);
   settings.load(List.of(fn));
   expect(writes.get()==0 && fn.appearance.getValue().equals("light") && fn.glass.getValue().equals("liquid") && fn.regular.getValue());
   expect(settings.save(List.of(fn)) && !Files.readString(dir.resolve("settings.json")).contains("\"appearance\"") && !Files.readString(dir.resolve("settings.json")).contains("\"glass\""));
   ChoiceMenuSelection choice=new ChoiceMenuSelection();choice.open(fn.appearance);
   expect(!choice.confirm(fn.appearance,"dark") && fn.appearance.getValue().equals("light"));
   expect(choice.confirm(fn.appearance,"system") && fn.appearance.getValue().equals("system"));
   choice.open(fn.glass);expect(choice.confirm(fn.glass,"frosted") && fn.glass.getValue().equals("frosted"));
  } finally {try(var paths=Files.walk(dir)){
   for(Path p:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
  }}

  if(Files.isExecutable(Path.of("/usr/bin/printf")) && Files.isExecutable(Path.of("/usr/bin/sleep"))){
   AppearanceCommand command=new AppearanceCommand(200L);
   expect(command.run(List.of("/usr/bin/printf","dark")).getOutput().equals("dark"));
   long t=System.nanoTime();expect(command.run(List.of("/usr/bin/sleep","2"))==null && System.nanoTime()-t<1_500_000_000L);
   command.close();expect(command.run(List.of("/usr/bin/printf","dark"))==null);
   AppearanceCommand shutdown=new AppearanceCommand(5000L);
   Thread worker=Thread.startVirtualThread(()->shutdown.run(List.of("/usr/bin/sleep","5")));
   Thread.sleep(150);expect(worker.isAlive());
   shutdown.close();worker.join(1500);
   expect(!worker.isAlive() && shutdown.run(List.of("/usr/bin/printf","dark"))==null);
  }
  System.out.println("PASS: "+count+" system appearance checks");
 }
}
