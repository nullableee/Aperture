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
 filesMatching(listOf("assets/aperture/font/sf-pro*.json","assets/aperture/font/sf-pro*.png","assets/aperture/font/widget-symbols.*")) {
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

val checkWorldRender=tasks.register<JavaExec>("checkWorldRender") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/WorldRenderProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
val compileModuleToggleProbe=tasks.register<JavaCompile>("compileModuleToggleProbe") {
 dependsOn("clientClasses")
 source(files("tests/ModuleToggleProbe.java"))
 classpath=sourceSets["client"].runtimeClasspath
 destinationDirectory.set(layout.buildDirectory.dir("probes/module-toggle"))
}
val checkModuleToggle=tasks.register<JavaExec>("checkModuleToggle") {
 group="verification"
 dependsOn(compileModuleToggleProbe)
 classpath=sourceSets["client"].runtimeClasspath+files(compileModuleToggleProbe.flatMap { it.destinationDirectory })
 mainClass.set("ModuleToggleProbe")
 workingDir=layout.buildDirectory.get().asFile
}
val checkAppearanceMigration=tasks.register<JavaExec>("checkAppearanceMigration") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/AppearanceMigrationProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
val checkSystemAppearance=tasks.register<JavaExec>("checkSystemAppearance") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/SystemAppearanceProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
val checkGlassTheme=tasks.register<JavaExec>("checkGlassTheme") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/GlassThemeProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
val checkSettingsSlider=tasks.register<JavaExec>("checkSettingsSlider") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/SettingsSliderProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
val checkGlassBlur=tasks.register<JavaExec>("checkGlassBlur") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/GlassBlurProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
val compileVanillaWidgetsProbe=tasks.register<JavaCompile>("compileVanillaWidgetsProbe") {
 dependsOn("clientClasses")
 source(files("tests/VanillaWidgetsProbe.java"))
 classpath=sourceSets["client"].runtimeClasspath
 destinationDirectory.set(layout.buildDirectory.dir("probes/vanilla-widgets"))
}
val checkVanillaWidgets=tasks.register<JavaExec>("checkVanillaWidgets") {
 group="verification"
 dependsOn(compileVanillaWidgetsProbe)
 classpath=sourceSets["client"].runtimeClasspath+files(compileVanillaWidgetsProbe.flatMap { it.destinationDirectory })
 mainClass.set("why.nully.cry.client.graphics.rendering.widgets.VanillaWidgetsProbe")
 workingDir=layout.buildDirectory.get().asFile
}
val checkWidgetLabels=tasks.register<JavaExec>("checkWidgetLabels") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/WidgetLabelProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
val checkModuleIcons=tasks.register<JavaExec>("checkModuleIcons") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/ModuleIconsProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
val checkLockScreen=tasks.register<JavaExec>("checkLockScreen") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/LockScreenProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
val checkNumericTransition=tasks.register<JavaExec>("checkNumericTransition") {
 group="verification"
 dependsOn("clientClasses")
 classpath=sourceSets["client"].runtimeClasspath
 mainClass.set(layout.projectDirectory.file("tests/NumericTransitionProbe.java").asFile.absolutePath)
 workingDir=layout.buildDirectory.get().asFile
}
tasks.named("check") { dependsOn(checkNumericTransition,checkLockScreen,checkWorldRender,checkModuleToggle,checkAppearanceMigration,checkSystemAppearance,checkGlassTheme,checkGlassBlur,checkSettingsSlider,checkVanillaWidgets,checkWidgetLabels,checkModuleIcons) }
