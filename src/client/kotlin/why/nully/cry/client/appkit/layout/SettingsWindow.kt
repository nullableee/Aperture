package why.nully.cry.client.appkit.layout

internal class SettingsWindow(width:Int,height:Int,visibility:Float,contentHeight:Float,maxHeight:Float) {
 private val margin=if (width<440 || height<270) 6f else 16f
 val w=420f
 val h=contentHeight
 private val fit=minOf(1f,(width-2f*margin)/w,(height-2f*margin)/maxHeight.coerceAtLeast(h)).coerceAtLeast(0.001f)
 private val overshoot=minOf(0.04f,2f*margin/(w*fit),2f*margin/(h*fit))
 val scale=fit*(1f+overshoot*(1f-visibility))
 val ox=(width-w*scale)*0.5f
 private val anchor=(height*0.27f).coerceIn(margin,(height-margin-maxHeight.coerceAtLeast(h)*fit).coerceAtLeast(margin))
 val oy=anchor+(h*fit-h*scale)*0.5f
 val radius=26f
 val shadowSigma=7.5f
 val shadowOffset=4f
 val search=PanelRect(0f,0f,w-4f*(headerHeight+buttonGap),headerHeight)
 val modeButtons=List(4) { PanelRect(search.right+buttonGap+it*(headerHeight+buttonGap),0f,headerHeight,headerHeight) }
 val footer=PanelRect(12f,h-footerHeight,w-24f,footerHeight-2f)
 val body=PanelRect(10f,bodyTop,w-20f,(h-footerHeight-bodyTop-3f).coerceAtLeast(0f))

 companion object {
  const val headerHeight=34f
  const val buttonGap=6f
  const val bodyTop=43f
  const val footerHeight=20f
  const val rowHeight=31.5f
  const val gridHeight=67f
  const val groupHeight=19f
  const val columns=5
  const val maxRows=7
  const val maxPanelHeight=292f
  fun preferredHeight(count:Int)=contentHeight(count.coerceIn(1,maxRows)*rowHeight)
  fun contentHeight(content:Float)=(bodyTop+content.coerceAtLeast(rowHeight)+footerHeight+3f).coerceAtMost(maxPanelHeight)
 }
}
