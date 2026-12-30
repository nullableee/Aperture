import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import why.nully.cry.client.graphics.rendering.text.MsdfFace;
import why.nully.cry.client.graphics.rendering.text.MsdfAtlas;
import why.nully.cry.client.graphics.rendering.widgets.WidgetLabels;

class WidgetLabelProbe {
 static int checks;
 static void expect(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
 static FormattedCharSequence plain(String s){return FormattedCharSequence.forward(s,Style.EMPTY);}
 static WidgetLabels.Styled styled(FormattedCharSequence sequence,float alpha){
  return WidgetLabels.styled(sequence,alpha,MsdfFace.opticalTextRegular);
 }
 static boolean near(float a,float b){return Math.abs(a-b)<.0001f;}
 static MsdfAtlas atlas(String name) throws Exception {
  try (var in=new java.io.InputStreamReader(java.util.Objects.requireNonNull(WidgetLabelProbe.class.getResourceAsStream("/assets/aperture/msdf/"+name+".json"),"Missing packed MSDF atlas: "+name),java.nio.charset.StandardCharsets.UTF_8)) {return MsdfAtlas.Companion.read(in);}
 }
 public static void main(String[] args) throws Exception {
  var label=styled(plain("Одиночная игра"),1);
  expect(label!=null&&label.getText().equals("Одиночная игра"),"real atlas covers Russian title button");
  expect(label.getColors().size()==13&&label.getColors().stream().allMatch(c->c==0xffffffff),"glyph order and white ink");
  var mixed=styled(FormattedCharSequence.composite(FormattedCharSequence.forward("A ",Style.EMPTY.withColor(0x123456)),FormattedCharSequence.forward("Б",Style.EMPTY.withColor(0xaabbcc))),.5f);
  expect(mixed!=null&&mixed.getText().equals("A Б"),"colored translated runs retain sequence");
  expect(mixed.getColors().equals(java.util.List.of(0x80123456,0x80aabbcc)),"per-glyph color and opacity preserved");
  expect(styled(FormattedCharSequence.forward("A",Style.EMPTY.withBold(true)),1)==null,"bold unsupported style falls back");
  expect(styled(FormattedCharSequence.forward("A",Style.EMPTY.withItalic(true)),1)==null,"italic unsupported style falls back");
  expect(styled(FormattedCharSequence.forward("A",Style.EMPTY.withFont(new FontDescription.Resource(Identifier.parse("minecraft:uniform")))),1)==null,"custom font retains native rendering");
  for (String value:java.util.List.of("Выкл (очень быстро)","3×3 (быстро)","5×5 (нормально)","7×7 (хорошо)","9×9 (очень хорошо)","11×11 (отлично)","13×13 (превосходно)","15×15 (максимум)")) {
   String text="Граница биомов: "+value;
   var biome=styled(plain(text),1);
   expect(biome!=null&&biome.getText().equals(text)&&biome.getColors().size()==text.chars().filter(c->c!=' ').count(),"localized biome slider retains true multiplication sign: "+value);
  }
  var symbol=styled(FormattedCharSequence.forward("×",Style.EMPTY.withColor(0x123456)),.5f);
  expect(symbol!=null&&symbol.getText().equals("×")&&symbol.getColors().equals(java.util.List.of(0x80123456)),"supplemental glyph retains codepoint, ink and opacity");
  var primary=atlas("sf-pro-text-regular");var supplement=atlas("widget-symbols");
  expect(WidgetLabelProbe.class.getResource("/assets/aperture/font/widget-symbols.json")==null && WidgetLabelProbe.class.getResource("/assets/aperture/msdf/widget-symbols.LICENSE")!=null,"supplement bypasses vanilla font parser and retains OFL license");
  var codes=new java.util.ArrayList<Integer>();var bases=new java.util.ArrayList<Float>();
  float width=primary.layout("5×5",8.5f,supplement,(glyph,x,baseline)->{codes.add(glyph.getCode());bases.add(baseline);});
  expect(codes.equals(java.util.List.of(53,215,53)),"mixed atlas layout emits the true glyph rather than replacement");
  expect(bases.size()==3&&near(bases.get(0),bases.get(1))&&near(bases.get(1),bases.get(2)),"supplement uses primary baseline");
  expect(near(width,primary.layout("5",8.5f,null)*2+supplement.layout("×",8.5f,null)),"fallback advance participates in centered and scrolling width");
  expect(near(primary.layout("ABC",8.5f,null),primary.layout("ABC",8.5f,supplement,null)),"supported text metrics remain unchanged");
  expect(styled(plain("A\nB"),1)==null,"multiline widgets remain native");
  expect(styled(plain("A\uD83E\uDEE0"),1)==null,"unsupported glyph stays native");
  expect(styled(plain("A".repeat(513)),1)==null,"oversized label remains native");
  expect(styled(plain("A"),Float.NaN)==null,"invalid opacity rejected");
  expect(near(WidgetLabels.labelLeft(40,0,100,50,0),30),"center alignment");
  expect(near(WidgetLabels.labelLeft(40,0,100,0,0),0)&&near(WidgetLabels.labelLeft(40,0,100,100,0),60),"clamped alignment protects label lane");
  expect(near(WidgetLabels.labelLeft(120,0,100,50,0),-20)&&near(WidgetLabels.labelLeft(120,0,100,50,5),0),"native sinusoidal overflow scroll");
  System.out.println("PASS: "+checks+" MSDF widget label checks (atlas, style and scrolling; no GPU assertion)");
 }
}
