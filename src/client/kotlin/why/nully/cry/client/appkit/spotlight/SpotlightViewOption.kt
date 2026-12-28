package why.nully.cry.client.appkit.spotlight

enum class SpotlightViewOption(val title:String) {
 grid("Grid"),
 list("List"),
 all("All modules"),
 enabled("Enabled only"),
 detailed("Detailed"),
 compact("Compact"),
 newest("Newest first"),
 oldest("Oldest first");

 companion object {
  fun choices(mode:SpotlightMode)=when (mode) {
   SpotlightMode.modules -> listOf(grid,list)
   SpotlightMode.settings -> listOf(all,enabled)
   SpotlightMode.history -> listOf(newest,oldest)
   SpotlightMode.search,SpotlightMode.actions -> listOf(detailed,compact)
  }
  fun default(mode:SpotlightMode)=choices(mode).first()
 }
}
