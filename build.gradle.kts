import org.gradle.language.jvm.tasks.ProcessResources
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
 id("net.fabricmc.fabric-loom")
 `maven-publish`
 id("org.jetbrains.kotlin.jvm") version "2.5.0"
}

repositories {
 mavenCentral()
 exclusiveContent {
  forRepository {
   maven {
    name="meteor"
    url=uri("https://maven.meteordev.org/releases")
   }
  }
  filter { includeGroup("meteordevelopment") }
 }
}

loom {
 splitEnvironmentSourceSets()
 mods {
  register("aperture") {
   sourceSet(sourceSets.main.get())
   sourceSet(sourceSets.getByName("client"))
  }
 }
}

dependencies {
 minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")
 implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
 implementation("net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}")
 implementation("net.fabricmc:fabric-language-kotlin:${providers.gradleProperty("fabric_kotlin_version").get()}")

 for (library in listOf(
  "org.reflections:reflections:0.10.2",
  "org.javassist:javassist:3.31.0-GA",
  "meteordevelopment:orbit:0.2.3",
  "com.github.hypfvieh:dbus-java-core:5.1.1",
  "com.github.hypfvieh:dbus-java-transport-native-unixsocket:5.1.1"
 )) {
  "clientImplementation"(library)
  include(library)
 }
}

tasks.named<ProcessResources>("processClientResources") {
 val modVersion=project.version.toString()
 inputs.property("version",modVersion)
 filesMatching("fabric.mod.json") { expand("version" to modVersion) }
 exclude("assets/aperture/font/source/**")
 filesMatching(listOf("assets/aperture/font/sf-pro*.json","assets/aperture/font/sf-pro*.png")) {
  path="assets/aperture/msdf/$name"
 }
}

tasks.withType<JavaCompile>().configureEach { options.release=25 }

kotlin {
 compilerOptions { jvmTarget=JvmTarget.JVM_25 }
}

java {
 withSourcesJar()
 sourceCompatibility=JavaVersion.VERSION_25
 targetCompatibility=JavaVersion.VERSION_25
}

tasks.withType<Jar>().configureEach { exclude("assets/aperture/font/source/**") }

tasks.jar {
 val projectName=project.name
 inputs.property("projectName",projectName)
 from("LICENSE") { rename { "${it}_$projectName" } }
}

publishing {
 publications {
  register<MavenPublication>("mavenJava") { from(components["java"]) }
 }
}
