package why.nully.cry.client.appkit.layout

internal class SettingsWindow(width:Int,height:Int,visibility:Float,contentHeight:Float,maxHeight:Float,val w:Float=baseWidth,grid:Boolean=false) {
 private val margin=if (width<440 || height<270) 6f else 16f
 val h=contentHeight
 private val proportional=(width*0.4444f/baseWidth).coerceIn(0.30f,320f/baseWidth)
 private val fit=minOf(proportional,(width-2f*margin)/w,(height-2f*margin)/maxHeight.coerceAtLeast(h)).coerceAtLeast(0.001f)
 private val overshoot=minOf(0.04f,2f*margin/(w*fit),2f*margin/(h*fit))
 val scale=fit*(1f+overshoot*(1f-visibility))
 val ox=(width-w*scale)*0.5f
 private val anchor=(height*0.27f).coerceIn(margin,(height-margin-maxHeight.coerceAtLeast(h)*fit).coerceAtLeast(margin))
 val oy=anchor+(h*fit-h*scale)*0.5f
 val radius=21.5f
 val shadowSigma=4.5f
 val shadowOffset=2.5f
 val search=PanelRect(0f,0f,w-4f*(headerHeight+buttonGap),headerHeight)
 val header=PanelRect(0f,0f,w,headerHeight)
 val modeButtons=List(4) { PanelRect(search.right+buttonGap+it*(headerHeight+buttonGap),0f,headerHeight,headerHeight) }
 val footer=PanelRect(13f,h-footerHeight,w-26f,footerHeight-2f)
 private val top=if (grid) gridBodyTop else bodyTop
 val body=PanelRect(13f,top,w-26f,(h-footerHeight-top-3f).coerceAtLeast(0f))

 companion object {
  const val baseWidth=420f
  const val gridWidth=554f
  const val headerHeight=36.5f
  const val buttonGap=5.5f
  const val bodyTop=40f
  const val gridBodyTop=67f
  const val footerHeight=17f
  const val rowHeight=34f
  const val gridHeight=67f
  const val groupHeight=18f
  const val columns=7
  const val maxRows=9
  const val maxPanelHeight=360f
  const val maxGridHeight=378f
  fun preferredHeight(count:Int)=contentHeight(count.coerceIn(1,maxRows)*rowHeight)
  fun contentHeight(content:Float,grid:Boolean=false)=((if (grid) gridBodyTop else bodyTop)+content.coerceAtLeast(rowHeight)+footerHeight+3f).coerceAtMost(if (grid) maxGridHeight else maxPanelHeight)
 }
}
