// Synthetic path migration; never contacts the current Minecraft configuration.
import why.nully.cry.client.core.config.Appearance;
import why.nully.cry.client.core.config.AppearanceConfig;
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
   // Migrate to a previously absent full directory path.
   Path legacy=Files.writeString(dir.resolve("conf.cfg"),ORIGINAL);
   Path target=dir.resolve("config/aperture/conf.cfg");
   AppearanceConfig config=new AppearanceConfig(target,legacy);
   expect(config.read()==Appearance.light);
   expect(Files.readString(target).equals(ORIGINAL));
   expect(Files.readString(legacy).equals(ORIGINAL));
   expect(config.write(Appearance.dark) && config.read()==Appearance.dark);
   expect(Files.readString(target).contains("\"future\":{\"enabled\":true}"));
   expect(Files.readString(legacy).equals(ORIGINAL));
   expect(config.read()==Appearance.dark);
   // New config wins byte for byte, even when malformed. Migration must not repair or clobber it.
   Files.writeString(target,"invalid");
   expect(config.read()==null && Files.readString(target).equals("invalid"));
   Files.writeString(target,DARK);
   expect(config.read()==Appearance.dark && Files.readString(target).equals(DARK));
   // Existing directory or symbolic link is no valid writable destination.
   Path blocked=Files.createDirectory(dir.resolve("blocked"));
   AppearanceConfig directory=new AppearanceConfig(blocked,legacy);
   expect(directory.read()==null && !directory.write(Appearance.dark) && Files.isDirectory(blocked));
   Path symlink=Files.createSymbolicLink(dir.resolve("symlink.cfg"),legacy);
   AppearanceConfig linked=new AppearanceConfig(symlink,legacy);
   expect(linked.read()==null && !linked.write(Appearance.dark) && Files.isSymbolicLink(symlink));
   expect(Files.readString(legacy).equals(ORIGINAL));
   // A bad or oversize legacy file must not create anything in the new location.
   Path invalid=Files.writeString(dir.resolve("invalid.cfg"),"{\"theme\":\"unknown\"}");
   Path emptyTarget=dir.resolve("bad/config/conf.cfg");
   expect(new AppearanceConfig(emptyTarget,invalid).read()==null && absent(emptyTarget));
   Files.writeString(invalid," ".repeat(4097));
   expect(new AppearanceConfig(emptyTarget,invalid).read()==null && absent(emptyTarget));
   Files.writeString(invalid,"{\"theme\":\"dark\"}"+" ".repeat(4100));
   expect(new AppearanceConfig(emptyTarget,invalid).read()==null && absent(emptyTarget));
   // Never replace an oversized new config.
   String big=" ".repeat(4097);
   Files.writeString(target,big);
   expect(config.read()==null && !config.write(Appearance.light) && Files.readString(target).equals(big));
   // Failure to create the destination leaves usable legacy theme in memory.
   Path readOnly=parent(dir,"readonly");
   Set<PosixFilePermission> originalMode=Files.getPosixFilePermissions(readOnly);
   try {
    Files.setPosixFilePermissions(readOnly,Set.of(PosixFilePermission.OWNER_READ,PosixFilePermission.OWNER_EXECUTE));
    if(!Files.isWritable(readOnly)) {
     Path cannotCreate=readOnly.resolve("conf.cfg");
     AppearanceConfig failed=new AppearanceConfig(cannotCreate,legacy);
     expect(failed.read()==Appearance.light && absent(cannotCreate) && !failed.write(Appearance.dark));
     expect(Files.readString(legacy).equals(ORIGINAL));
    }
   } finally {Files.setPosixFilePermissions(readOnly,originalMode);}
   // Concurrent migration cannot overwrite the winning destination.
   Path legacyDark=Files.writeString(dir.resolve("legacy-dark.cfg"),DARK);
   Path race=parent(dir,"race").resolve("conf.cfg");
   CountDownLatch start=new CountDownLatch(1);
   try(var pool=Executors.newFixedThreadPool(2)) {
    var a=pool.submit(()->{start.await();return new AppearanceConfig(race,legacy).read();});
    var b=pool.submit(()->{start.await();return new AppearanceConfig(race,legacyDark).read();});
    start.countDown();
    Appearance left=a.get(),right=b.get();
    String chosen=Files.readString(race);
    expect(left==right && (chosen.equals(ORIGINAL) || chosen.equals(DARK)));
    expect((chosen.equals(ORIGINAL) && left==Appearance.light) || (chosen.equals(DARK) && left==Appearance.dark));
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
