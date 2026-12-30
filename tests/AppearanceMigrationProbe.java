import why.nully.cry.client.core.config.AppearancePreference;
import why.nully.cry.client.core.config.AppearanceConfig;
import why.nully.cry.client.core.config.GlassPreference;
import why.nully.cry.client.core.config.BlurPreference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

class AppearanceMigrationProbe {
 static int count=0;
 static final String ORIGINAL="{ \"theme\": \"light\", \"future\": { \"enabled\": true } }\n";
 static final String DARK="{\"theme\":\"dark\"}\n";
 static void expect(boolean v) { if(!v) throw new AssertionError("case "+(count+1)); ++count; }
 static Path parent(Path dir,String name) throws Exception {return Files.createDirectories(dir.resolve(name));}
 static boolean absent(Path file) { return Files.notExists(file,LinkOption.NOFOLLOW_LINKS); }
 public static void main(String[] args) throws Exception {
  Path dir=Files.createTempDirectory("appearance-probe-");
  try {
   Path legacy=Files.writeString(dir.resolve("conf.cfg"),ORIGINAL);
   Path target=dir.resolve("config/aperture/conf.cfg");
   AppearanceConfig config=new AppearanceConfig(target,legacy);
   expect(config.read()==AppearancePreference.light);
   expect(Files.readString(target).equals(ORIGINAL));
   expect(config.readPreferences().getGlass()==GlassPreference.liquid && config.readPreferences().getBlur()==1f);
   expect(Files.readString(legacy).equals(ORIGINAL));
   expect(config.write(AppearancePreference.dark) && config.read()==AppearancePreference.dark);
   expect(Files.readString(target).contains("\"future\":{\"enabled\":true}"));
   expect(Files.readString(legacy).equals(ORIGINAL));
   expect(config.read()==AppearancePreference.dark);
   expect(config.write(AppearancePreference.system) && config.read()==AppearancePreference.system);
   expect(config.write(AppearancePreference.light,GlassPreference.frosted,1.65f));
   expect(config.readPreferences().getTheme()==AppearancePreference.light && config.readPreferences().getGlass()==GlassPreference.frosted && config.readPreferences().getBlur()==1.65f);
   expect(Files.readString(target).contains("\"future\":{\"enabled\":true}"));
   expect(config.write(AppearancePreference.dark) && config.readPreferences().getGlass()==GlassPreference.frosted && config.readPreferences().getBlur()==1.65f);
   expect(config.write(AppearancePreference.dark,GlassPreference.liquid) && config.readPreferences().getGlass()==GlassPreference.liquid && config.readPreferences().getBlur()==1.65f);
   var existing=Files.readString(target);
   for(float bad:new float[]{Float.NaN,Float.POSITIVE_INFINITY,-0.01f,2.01f})
    expect(!config.write(AppearancePreference.light,GlassPreference.frosted,bad) && Files.readString(target).equals(existing));
   expect(config.write(AppearancePreference.dark,GlassPreference.liquid,0f) && config.readPreferences().getBlur()==0f);
   expect(config.write(AppearancePreference.dark,GlassPreference.liquid,2f) && config.readPreferences().getBlur()==2f);
   Path fresh=dir.resolve("fresh/conf.cfg");
   AppearanceConfig first=new AppearanceConfig(fresh,null);
   expect(first.readPreferences()==null && absent(fresh));
   expect(first.write(AppearancePreference.system,GlassPreference.frosted,1.35f));
   expect(new AppearanceConfig(fresh,null).readPreferences().getTheme()==AppearancePreference.system
    && new AppearanceConfig(fresh,null).readPreferences().getGlass()==GlassPreference.frosted
    && new AppearanceConfig(fresh,null).readPreferences().getBlur()==1.35f);
   Path otherLegacy=Files.writeString(dir.resolve("other-legacy.cfg"),"{\"theme\":\"light\",\"glass\":\"frosted\"}\n");
   expect(new AppearanceConfig(fresh,otherLegacy).readPreferences().getTheme()==AppearancePreference.system);
   Path migrated=dir.resolve("material-migration/conf.cfg");
   expect(new AppearanceConfig(migrated,otherLegacy).readPreferences().getGlass()==GlassPreference.frosted
    && Files.readString(migrated).equals(Files.readString(otherLegacy)));
   expect(new AppearanceConfig(migrated,null).readPreferences().getBlur()==1f);
   for(String bad:new String[]{"null","true","{}","[]","\"1.5\"","-1","2.01","1e9999","-1e9999","\"NaN\"","\"Infinity\""}) {
    Files.writeString(fresh,"{\"theme\":\"light\",\"glass\":\"frosted\",\"blur\":"+bad+"}");
    var prefs=first.readPreferences();
    expect(prefs.getTheme()==AppearancePreference.light && prefs.getGlass()==GlassPreference.frosted && prefs.getBlur()==1f);
   }
   expect(BlurPreference.INSTANCE.fromFraction(-1f)==0f && BlurPreference.INSTANCE.fromFraction(2f)==2f);
   expect(BlurPreference.INSTANCE.fromFraction(.5f)==1f && BlurPreference.INSTANCE.fromFraction(Float.NaN)==1f);
   Files.writeString(fresh,"{\"theme\":\"light\",\"glass\":\"future\"}");
   expect(first.readPreferences().getTheme()==AppearancePreference.light && first.readPreferences().getGlass()==GlassPreference.liquid);
   Files.writeString(fresh,"{\"theme\":\"dark\",\"glass\":true}");
   expect(first.readPreferences().getTheme()==AppearancePreference.dark && first.readPreferences().getGlass()==GlassPreference.liquid);
   expect(Files.readString(legacy).equals(ORIGINAL));
   Files.writeString(target,"invalid");
   expect(config.read()==null && Files.readString(target).equals("invalid"));
   Files.writeString(target,DARK);
   expect(config.read()==AppearancePreference.dark && Files.readString(target).equals(DARK));
   Path blocked=Files.createDirectory(dir.resolve("blocked"));
   AppearanceConfig directory=new AppearanceConfig(blocked,legacy);
   expect(directory.read()==null && !directory.write(AppearancePreference.dark) && !directory.write(AppearancePreference.dark,GlassPreference.frosted) && Files.isDirectory(blocked));
   Path symlink=Files.createSymbolicLink(dir.resolve("symlink.cfg"),legacy);
   AppearanceConfig linked=new AppearanceConfig(symlink,legacy);
   expect(linked.read()==null && !linked.write(AppearancePreference.dark) && Files.isSymbolicLink(symlink));
   expect(Files.readString(legacy).equals(ORIGINAL));
   Path invalid=Files.writeString(dir.resolve("invalid.cfg"),"{\"theme\":\"unknown\"}");
   Path emptyTarget=dir.resolve("bad/config/conf.cfg");
   expect(new AppearanceConfig(emptyTarget,invalid).read()==null && absent(emptyTarget));
   Files.writeString(invalid," ".repeat(4097));
   expect(new AppearanceConfig(emptyTarget,invalid).read()==null && absent(emptyTarget));
   Files.writeString(invalid,"{\"theme\":\"dark\"}"+" ".repeat(4100));
   expect(new AppearanceConfig(emptyTarget,invalid).read()==null && absent(emptyTarget));
   String big=" ".repeat(4097);
   Files.writeString(target,big);
   expect(config.read()==null && !config.write(AppearancePreference.light) && Files.readString(target).equals(big));
   Path readOnly=parent(dir,"readonly");
   Set<PosixFilePermission> originalMode=Files.getPosixFilePermissions(readOnly);
   try {
    Files.setPosixFilePermissions(readOnly,Set.of(PosixFilePermission.OWNER_READ,PosixFilePermission.OWNER_EXECUTE));
    if(!Files.isWritable(readOnly)) {
     Path cannotCreate=readOnly.resolve("conf.cfg");
     AppearanceConfig failed=new AppearanceConfig(cannotCreate,legacy);
     expect(failed.read()==AppearancePreference.light && absent(cannotCreate) && !failed.write(AppearancePreference.dark));
     expect(Files.readString(legacy).equals(ORIGINAL));
    }
   } finally {Files.setPosixFilePermissions(readOnly,originalMode);}
   Path legacyDark=Files.writeString(dir.resolve("legacy-dark.cfg"),DARK);
   Path race=parent(dir,"race").resolve("conf.cfg");
   CountDownLatch start=new CountDownLatch(1);
   try(var pool=Executors.newFixedThreadPool(2)) {
    var a=pool.submit(()->{start.await();return new AppearanceConfig(race,legacy).read();});
    var b=pool.submit(()->{start.await();return new AppearanceConfig(race,legacyDark).read();});
    start.countDown();
    AppearancePreference left=a.get(),right=b.get();
    String chosen=Files.readString(race);
    expect(left==right && (chosen.equals(ORIGINAL) || chosen.equals(DARK)));
    expect((chosen.equals(ORIGINAL) && left==AppearancePreference.light) || (chosen.equals(DARK) && left==AppearancePreference.dark));
   }
   expect(Files.readString(legacy).equals(ORIGINAL) && Files.readString(legacyDark).equals(DARK));
   try(var paths=Files.walk(dir)) {
    expect(paths.noneMatch(p->p.getFileName().toString().startsWith(".aperture-conf-")));
   }
  } finally {try(var paths=Files.walk(dir)) {
   for(Path p:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
  }}
  System.out.println("PASS: "+count+" appearance migration checks");
 }
}
