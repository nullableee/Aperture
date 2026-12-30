// Standalone synthetic probe; no Minecraft process, user screenshots, or network.
import why.nully.cry.client.appkit.activity.ScreenshotThumbnail;
import why.nully.cry.client.appkit.activity.ScreenshotPreviewBuffer;
import why.nully.cry.client.appkit.activity.media.MediaArtwork;
import java.util.concurrent.atomic.AtomicInteger;
class ScreenshotPreviewProbe {
 static int count=0;
 static void expect(boolean v) { if (!v) throw new AssertionError("case "+(count+1)); ++count; }
 public static void main(String[] args) {
  AtomicInteger reads=new AtomicInteger();
  MediaArtwork image=ScreenshotThumbnail.INSTANCE.sample("fixture",1920,1080,(x,y)->{
   if (x<0 || y<0 || x>=1920 || y>=1080) throw new AssertionError("invalid source coordinate");
   reads.incrementAndGet();return 0xFFA61234;
  });
  expect(image.getWidth()==256 && image.getHeight()==144);
  expect(reads.get()==256*144 && image.getRgba().length==256*144*4);
  expect((image.getRgba()[0]&255)==0xA6 && (image.getRgba()[1]&255)==0x12 &&
   (image.getRgba()[2]&255)==0x34 && (image.getRgba()[3]&255)==255);
  expect(ScreenshotThumbnail.INSTANCE.sample("bad",0,10,(x,y)->{throw new AssertionError();})==null);
  MediaArtwork thin=ScreenshotThumbnail.INSTANCE.sample("thin",1,Integer.MAX_VALUE,(x,y)->0xFF223344);
  expect(thin.getWidth()==1 && thin.getHeight()==256);
  MediaArtwork tiny=ScreenshotThumbnail.INSTANCE.sample("tiny",3,2,(x,y)->0xFFAABBCC);
  expect(tiny.getWidth()==3 && tiny.getHeight()==2);
  ScreenshotPreviewBuffer b=new ScreenshotPreviewBuffer();
  var first=b.request(100L);
  var second=b.request(101L);
  b.publish(first,image,102L);
  expect(b.current(102L)==null);
  b.publish(second,tiny,103L);
  expect(b.current(102L)==null && b.current(103L)==tiny);
  expect(b.current(103L)==tiny && b.current(2_500_000_102L)==tiny);
  expect(b.current(2_500_000_103L)==null);
  var third=b.request(200L);b.clear();b.publish(third,image,201L);
  expect(b.current(201L)==null);
  var stale=b.request(0L);b.publish(stale,image,10_000_000_000L);
  expect(b.current(10_000_000_000L)==null);
  System.out.println("PASS: "+count+" synthetic screenshot checks");
 }
}
