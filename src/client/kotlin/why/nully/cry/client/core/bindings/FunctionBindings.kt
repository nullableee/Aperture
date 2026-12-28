package why.nully.cry.client.core.bindings

import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import why.nully.cry.client.core.functions.Function
import java.util.Locale

class FunctionBindings {
 private val entries=LinkedHashMap<Function,Binding>()
 private var registered=false
 private var islandExpansion:KeyMapping?=null

 internal fun register(functions:List<Function>) {
  if (registered) return
  val names=functions.map { "key.aperture."+it.name.trim().lowercase(Locale.ROOT).replace(' ','_') }
  require(names.distinct().size==names.size) { "duplicate binding identifier" }
  val category=KeyMapping.Category.register(Identifier.fromNamespaceAndPath("aperture","functions"))
  for ((index,fn) in functions.withIndex()) {
   val binding=Binding(names[index],fn.defaultKey,category)
   KeyMappingHelper.registerKeyMapping(binding,KeyMappingContext.IN_GAME)
   entries[fn]=binding
  }
  islandExpansion=KeyMappingHelper.registerKeyMapping(KeyMapping("key.aperture.island_expand",InputConstants.KEY_F9,category),KeyMappingContext.IN_GAME)
  registered=true
 }

 fun islandExpanded():Boolean=islandExpansion?.isDown==true

 operator fun get(fn:Function):InputConstants.Key=KeyMappingHelper.getBoundKeyOf(entries.getValue(fn))

 fun bind(fn:Function,key:InputConstants.Key) {
  val client=Minecraft.getInstance()
  check(client.isSameThread) { "binding changes require the client thread" }
  val binding=entries.getValue(fn)
  binding.setKey(key)
  KeyMapping.resetMapping()
  client.options.save()
 }

 fun unbind(fn:Function)=bind(fn,InputConstants.UNKNOWN)

 internal fun tick() {
  val client=Minecraft.getInstance()
  val active=client.isWindowActive && client.level!=null && client.gui.screen()==null && client.gui.overlay()==null
  islandExpansion?.let { while (it.consumeClick()) {} }
  for ((fn,binding) in entries) {
   val count=binding.takePresses()
   if (active && !binding.isUnbound) repeat(count) { fn.toggle() }
  }
 }

 private class Binding(id:String,defaultKey:Int,category:KeyMapping.Category):KeyMapping(id,defaultKey,category) {
  private var pending=0

  override fun shouldSetOnIngameFocus()=false

  override fun setDown(down:Boolean) {
   val edge=down && !isDown && !repeating
   super.setDown(down)
   if (!edge || isUnbound) return
   val client=Minecraft.getInstance()
   if (client.isWindowActive && client.level!=null && client.gui.screen()==null && client.gui.overlay()==null) pending++
  }

  override fun release() {
   super.release()
   pending=0
  }

  override fun setKey(key:InputConstants.Key) {
   release()
   super.setKey(key)
  }

  fun takePresses():Int {
   while (consumeClick()) {}
   val count=pending
   pending=0
   return count
  }
 }

 companion object {
  @JvmStatic var repeating=false
   private set

  @JvmStatic fun setRepeatState(value:Boolean):Boolean {
   val previous=repeating
   repeating=value
   return previous
  }
 }
}
