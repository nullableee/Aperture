package why.nully.cry.client.graphics.rendering.shaders

import com.mojang.blaze3d.pipeline.PipelineCache
import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.pipeline.ShaderSource
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline
import com.mojang.renderpearl.api.pipeline.RenderPassLayout
import com.mojang.renderpearl.api.pipeline.ShaderType
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.resources.ResourceManager
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

object ShaderHotReload {
 private val logger=LoggerFactory.getLogger("Aperture/ShaderHotReload")
 private val directory:Path? by lazy {
  val explicit=System.getProperty("aperture.shaderDir")
  if (explicit!=null) Path.of(explicit).toAbsolutePath().normalize().takeIf(Files::isDirectory)
  else if (!FabricLoader.getInstance().isDevelopmentEnvironment || System.getProperty("aperture.shaderHotReload")=="false") null
  else sequenceOf(Path.of("src/client/resources/assets/aperture/shaders"),Path.of("../src/client/resources/assets/aperture/shaders"))
   .map { it.toAbsolutePath().normalize() }.firstOrNull(Files::isDirectory)
 }
 private var active:PipelineCache?=null
 private var pending:Map<String,String>?=null
 private var observed:Map<String,String>?=null
 private var nextScan=0L
 private var generation=0L
 private val keys=LinkedHashSet<PipelineCache.Key>()
 private val fallback=HashSet<PipelineCache.Key>()
 private val retired=LinkedHashSet<PipelineCache>()

 fun poll() {
  val root=directory ?: return
  RenderSystem.assertOnRenderThread()
  val now=System.nanoTime()
  if (now<nextScan) return
  nextScan=now+350_000_000L
  val snapshot=try { read(root) } catch (error:Exception) {
   logger.warn("Cannot scan shader sources: {}",error.message)
   nextScan=now+2_000_000_000L
   return
  }
  if (snapshot==observed) { pending=null;return }
  if (active!=null && snapshot!=pending) { pending=snapshot;return }
  pending=null;observed=snapshot
  val source=Source(snapshot,Minecraft.getInstance().resourceManager)
  val candidate=PipelineCache(RenderSystem.getPipelineBuilder(),source)
  try {
   for (key in keys) checkNotNull(candidate.get(key)) { "Invalid pipeline ${key.pipeline().location}" }
  } catch (error:Exception) {
   candidate.close()
   logger.warn("Shader reload rejected; keeping the last working pipelines: {}",error.message)
   return
  }
  val previous=active
  active=candidate
  fallback.clear()
  if (previous!=null) {
   retired.add(previous)
   RenderSystem.queueFencedTask { if (retired.remove(previous)) previous.close() }
  }
  generation++
  logger.info("Shader hot reload generation {} ({} pipelines)",generation,keys.size)
 }

 fun pipeline(pipeline:RenderPipeline,subpass:RenderPassLayout.Subpass):CompiledRenderPipeline {
  if (directory==null || pipeline.location.namespace!="aperture") return RenderSystem.getCompiledPipeline(pipeline,subpass)
  val key=PipelineCache.Key(pipeline,subpass)
  keys.add(key)
  val cache=active
  if (cache!=null && key !in fallback) {
   try { cache.get(key)?.let { return it } } catch (error:Exception) {
    logger.warn("Shader pipeline {} failed: {}",pipeline.location,error.message)
   }
   fallback.add(key)
   logger.warn("Using resource-pack pipeline {} until shader sources are corrected",pipeline.location)
  }
  return RenderSystem.getCompiledPipeline(pipeline,subpass)
 }

 fun invalidate() { observed=null;pending=null;nextScan=0L }

 fun close() {
  active?.close();active=null
  for (cache in retired) cache.close()
  retired.clear();keys.clear();fallback.clear();invalidate()
 }

 private fun read(root:Path):Map<String,String> {
  val result=LinkedHashMap<String,String>()
  Files.walk(root).use { paths ->
   paths.filter { Files.isRegularFile(it) }.sorted().forEach { path ->
    val key=root.relativize(path).toString().replace('\\','/')
    if (key.endsWith(".vsh") || key.endsWith(".fsh") || key.endsWith(".glsl")) result[key]=Files.readString(path)
   }
  }
  return result
 }

 private class Source(private val files:Map<String,String>,private val resources:ResourceManager):ShaderSource {
  private val includes=HashMap<Identifier,ShaderSource.CachedIncludeSource>()
  private fun text(id:Identifier,path:String):String? {
   if (id.namespace=="aperture") return files[path]
   return resources.getResource(id.withPath("shaders/$path")).orElse(null)?.readAllAsString()
  }
  override fun getShader(id:Identifier,type:ShaderType):String?=text(id,id.path+type.extension)
  override fun getInclude(id:Identifier):ShaderSource.CachedIncludeSource? {
   includes[id]?.let { return it }
   val data=text(id,"include/${id.path}") ?: return null
   return ShaderSource.CachedIncludeSource.create(id,data).also { includes[id]=it }
  }
  override fun close() { includes.values.forEach { it.close() };includes.clear() }
 }
}
