// Headless lifecycle check using the actual Orbit bus, not a game client.
import meteordevelopment.orbit.EventBus;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.IEventBus;
import why.nully.cry.client.appkit.activity.IslandActivities;
import why.nully.cry.client.appkit.activity.IslandKind;
import why.nully.cry.client.core.events.ModuleToggled;
import why.nully.cry.client.core.functions.Category;
import why.nully.cry.client.core.functions.Function;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;

class ModuleToggleProbe {
 static int count=0;
 static void expect(boolean v) { if (!v) throw new AssertionError("case "+(count+1)); ++count; }
 static final class Bus extends EventBus {
  int installs=0;
  @Override public void subscribe(Object listener) {
   if (listener==IslandActivities.INSTANCE) installs++;
   super.subscribe(listener);
  }
 }
 static final class Events {
  final ArrayList<ModuleToggled> received=new ArrayList<>();
  @EventHandler private void toggled(ModuleToggled event) { received.add(event); }
 }
 static final class ProbeModule extends Function {
  Runnable enabling=()->{},disabling=()->{};
  ProbeModule(String name) { super(name,Category.visual); }
  @Override protected void onEnable() { enabling.run(); }
  @Override protected void onDisable() { disabling.run(); }
 }
 static void callInternal(Object target,Class<?> type,String name,IEventBus bus) throws Exception {
  Method m=Arrays.stream(type.getMethods()).filter(x->x.getName().startsWith(name+"$") &&
   Arrays.equals(x.getParameterTypes(),new Class<?>[]{IEventBus.class})).findFirst().orElseThrow();
  m.invoke(target,bus);
 }
 static void attach(ProbeModule module,IEventBus bus) throws Exception {
  callInternal(module,Function.class,"attach",bus);
 }
 static boolean island(String id,long now) {
  return IslandActivities.INSTANCE.snapshot(false,now).stream().anyMatch(a->a.getKind()==IslandKind.module &&
   a.getId().equals("module:"+id));
 }
 public static void main(String[] args) throws Exception {
  Bus bus=new Bus();
  bus.registerLambdaFactory("",(lookupMethod,type)->MethodHandles.privateLookupIn(type,MethodHandles.lookup()));
  callInternal(IslandActivities.INSTANCE,IslandActivities.class,"install",bus);
  callInternal(IslandActivities.INSTANCE,IslandActivities.class,"install",bus);
  expect(bus.installs==1);
  Events events=new Events();bus.subscribe(events);
  ProbeModule first=new ProbeModule("Visual Probe");attach(first,bus);
  first.disable();expect(events.received.isEmpty());
  first.enabling=()->expect(first.getEnabled() && events.received.isEmpty());
  first.enable();expect(events.received.size()==1);
  ModuleToggled on=events.received.getFirst();
  expect(on.getEnabled() && on.getId().equals("visual_probe") && on.getName().equals("Visual Probe"));
  expect(island(on.getId(),on.getAtNanos()));
  first.enable();expect(events.received.size()==1);
  expect(island(on.getId(),on.getAtNanos()+2_799_999_999L));
  expect(!island(on.getId(),on.getAtNanos()+2_800_000_000L));
  first.disabling=()->expect(!first.getEnabled() && events.received.size()==1);
  first.toggle();expect(events.received.size()==2 && !events.received.getLast().getEnabled());
  expect(island("visual_probe",events.received.getLast().getAtNanos()));
  first.disable();expect(events.received.size()==2);
  ProbeModule fail=new ProbeModule("Fail");attach(fail,bus);
  fail.enabling=()->{throw new IllegalStateException("test failure");};
  try {fail.enable();throw new AssertionError("exception missing");} catch(IllegalStateException expected) {}
  expect(!fail.getEnabled() && events.received.size()==2);
  fail.enabling=()->{};fail.enable();
  expect(fail.getEnabled() && events.received.size()==3);
  fail.disabling=()->{throw new IllegalStateException("test failure");};
  try {fail.disable();throw new AssertionError("exception missing");} catch(IllegalStateException expected) {}
  expect(!fail.getEnabled() && events.received.size()==3);
  ProbeModule excluded=new ProbeModule("ClickGUI");attach(excluded,bus);
  ModuleToggled before=events.received.getLast();excluded.enable();
  expect(events.received.size()==4 && events.received.getLast().getId().equals("clickgui"));
  expect(!island("clickgui",events.received.getLast().getAtNanos()) && island(before.getId(),events.received.getLast().getAtNanos()));
  ProbeModule cancelled=new ProbeModule("Cancelled");attach(cancelled,bus);
  cancelled.enabling=cancelled::disable;cancelled.enable();
  expect(!cancelled.getEnabled() && events.received.size()==5 && !events.received.getLast().getEnabled());
  ProbeModule nested=new ProbeModule("Nested");attach(nested,bus);
  nested.enabling=()->{nested.enabling=()->{};nested.disable();nested.enable();};
  nested.enable();
  expect(nested.getEnabled() && events.received.size()==7);
  expect(!events.received.get(5).getEnabled() && events.received.get(6).getEnabled());
  System.out.println("PASS: "+count+" module event/lifecycle checks");
 }
}
