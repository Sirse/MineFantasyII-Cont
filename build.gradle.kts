import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import org.jetbrains.gradle.ext.Gradle
import org.jetbrains.gradle.ext.RunConfigurationContainer

plugins {
  id("java-library")
  alias(libs.plugins.ideaExt)
  id("eclipse")
  alias(libs.plugins.rfg)
  alias(libs.plugins.spotless)
}

group = "minefantasy.mf2.minefantasy2"
version = "2.8.15.4"

val mcVersion = "1.7.10"
val climateLibrariesCommit = "f51137614349ec0cfc88a902a7df9e63d568dc58"
// Mixin runtime (UniMixins), a required dependency: one hook on vanilla's block harvesting. Published on JitPack
val mixinProvider = "com.github.LegacyModdingMC.UniMixins:unimixins-all-1.7.10:${libs.versions.unimixins.get()}:dev"
val mixinRefMap = "mixins.minefantasy2.refmap.json"
val coreModClass = "minefantasy.mf2.coremod.MineFantasyCore"
java {
  toolchain {
    languageVersion.set(JavaLanguageVersion.of(8))
  }
  sourceCompatibility = JavaVersion.VERSION_1_8
  targetCompatibility = JavaVersion.VERSION_1_8
  withSourcesJar()
  withJavadocJar()
}

minecraft {
  username.set(System.getProperty("user.name"))
  injectedTags.put("VERSION", project.version)
  extraRunJvmArguments.add("-ea:${project.group}")
  // The coremod that registers the mixins is not in a jar during development
  extraRunJvmArguments.add("-Dfml.coreMods.load=$coreModClass")
}

tasks.jar.configure {
  manifest {
    attributes(
      mapOf(
        "FMLCorePlugin" to coreModClass,
        "FMLCorePluginContainsFMLMod" to "true",
        "ForceLoadAsMod" to "true"
      )
    )
  }
}

tasks.injectTags.configure {
  outputClassName.set("${project.group}.Tags")
}

tasks.named<Jar>("sourcesJar") {
  from(tasks.injectTags) { include("**/Tags.java") }
}

val projVersion = project.version.toString()
tasks.processResources.configure {
  // Share the tested layouts with the book, without shipping test code, inventories or broken fixtures.
  from("src/gameTest/resources/assets/minefantasy2/horizonqastructures") {
    include("blast/furnace.json", "furnace/big.json", "crucible/stone.json", "crucible/coated.json", "cogwork/frame.json")
    into("assets/minefantasy2/book/structures")
  }
  inputs.property("version", projVersion)
  inputs.property("mcversion", mcVersion)
  filesMatching("mcmod.info") {
    expand(
      mapOf(
        "version" to projVersion,
        "mcversion" to mcVersion
      )
    )
  }
}

// One Mixin runtime only: older UniMixins and Mixin jars other dependencies bring (GTNHLib's) give way to ours
configurations.configureEach {
  resolutionStrategy.dependencySubstitution {
    substitute(module("io.github.legacymoddingmc:unimixins"))
      .using(module(mixinProvider.removeSuffix(":dev")))
      .withClassifier("dev")
      .because("a single, current Mixin runtime")
  }
}

val runtimeOnlyNonPublishable: Configuration = configurations.create("runtimeOnlyNonPublishable") {
  description = "Runtime only dependencies that are not published alongside the jar"
  isCanBeConsumed = false
  isCanBeResolved = false
}
listOf(configurations.runtimeClasspath).forEach {
  it.configure {
    extendsFrom(runtimeOnlyNonPublishable)
  }
}

// Game tests (Horizon-QA): their own source set, never in the mod jar, loaded by runServer alongside the mod
val gameTestMods: Configuration = configurations.create("gameTestMods") {
  description = "Mods the game tests need on the development server, never published"
  isCanBeConsumed = false
}
dependencyLocking { lockMode.set(LockMode.STRICT) }

// Only lock classpaths shared by builds on every OS. RFG resolves native tools separately.
listOf("compileClasspath", "runtimeClasspath", "annotationProcessor", gameTestMods.name).forEach { name ->
  configurations.named(name) { resolutionStrategy.activateDependencyLocking() }
}

tasks.withType<AbstractArchiveTask>().configureEach {
  isPreserveFileTimestamps = false
  isReproducibleFileOrder = true
}

val gameTest: SourceSet = sourceSets.create("gameTest") {
  compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath + gameTestMods
  runtimeClasspath += output + compileClasspath
}

repositories {
  // These legacy mods publish jars rather than Maven metadata. Pin both artifact versions and the library commit.
  ivy {
    name = "EnviroMine Continuation Releases"
    url = uri("https://github.com/kotmatross28729/EnviroMine-continuation/releases/download/")
    patternLayout { artifact("[revision]/[artifact]-[revision](-[classifier]).[ext]") }
    metadataSources { artifact() }
    content { includeModule("enviromine", "enviromine") }
  }
  ivy {
    name = "Serene Seasons 1.7.10 Libraries"
    url = uri("https://raw.githubusercontent.com/kotmatross28729/EnviroMine-continuation/$climateLibrariesCommit/libs/")
    patternLayout { artifact("[artifact]-1.7.10-[revision].[ext]") }
    metadataSources { artifact() }
    content { includeModule("sereneseasons", "SereneSeasons") }
  }
  ivy {
    name = "Et Futurum Requiem Releases"
    url = uri("https://github.com/GTNewHorizons/Et-Futurum-Requiem/releases/download/")
    patternLayout { artifact("[revision]/[artifact]-[revision](-[classifier]).[ext]") }
    metadataSources { artifact() }
    content { includeModule("etfuturum", "etfuturum") }
  }
  ivy {
    name = "Thaumcraft 4 (CurseForge file 2227552)"
    url = uri("https://mediafilez.forgecdn.net/files/2227/552/")
    patternLayout { artifact("[artifact]-[revision].[ext]") }
    metadataSources { artifact() }
    content { includeModule("thaumcraft", "Thaumcraft") }
  }
  mavenCentral()
  maven {
    name = "GTNH Maven"
    url = uri("https://nexus.gtnewhorizons.com/repository/public/")
  }
  // Forge publishes these legacy Scala modules as JARs without POMs.
  exclusiveContent {
    forRepository {
      maven {
        name = "Forge Scala libraries"
        url = uri("https://maven.minecraftforge.net/")
        metadataSources { artifact() }
      }
    }
    filter {
      includeModule("org.scala-lang", "scala-parser-combinators_2.11")
      includeModule("org.scala-lang", "scala-swing_2.11")
      includeModule("org.scala-lang", "scala-xml_2.11")
    }
  }
  maven {
    name = "JitPack"
    url = uri("https://jitpack.io")
    mavenContent {
      includeGroup("com.github.LegacyModdingMC.UniMixins")
      includeGroupByRegex("com\\.github\\..+")
    }
  }
}

dependencies {
  // Optional climate integrations: compile against their real APIs, never ship or load the mods automatically.
  compileOnly("enviromine:enviromine:${libs.versions.enviromine.get()}:dev") { isTransitive = false }
  compileOnly(modUtils.deobfuscate("sereneseasons:SereneSeasons:${libs.versions.sereneSeasons.get()}"))
  // Same for Et Futurum Requiem: its registries are filled one way at load completion, never queried back.
  compileOnly("etfuturum:etfuturum:${libs.versions.etFuturum.get()}:dev") { isTransitive = false }

  annotationProcessor(libs.asm)
  annotationProcessor(libs.guava)
  annotationProcessor(libs.gson)
  annotationProcessor(mixinProvider)
  implementation(modUtils.enableMixins(mixinProvider, mixinRefMap))

  // NEI requires GTNHLib 0.12.12 or newer at launch. Backhand brings an older version.
  runtimeOnlyNonPublishable("com.github.GTNewHorizons:GTNHLib:${libs.versions.gtnhlib.get()}:dev")
  api("com.github.GTNewHorizons:NotEnoughItems:${libs.versions.nei.get()}:dev") {
    // NEI ships generated parsers. Forge 1.7.10 cannot scan the Java 11 ANTLR generator.
    exclude(group = "org.antlr", module = "antlr4")
  }
  api(libs.antlr)
  // Waila is optional: its provider is loaded only by Waila's IMC callback. Not transitive: it drags in
  // cofh-core from the CurseForge repository, which this build does not declare, and its own older NEI.
  api("com.github.GTNewHorizons:waila:${libs.versions.waila.get()}:dev") {
    isTransitive = false
  }

  compileOnly("com.github.GTNewHorizons:CraftTweaker:${libs.versions.craftTweaker.get()}:dev") {
    isTransitive = false
  }
  // Game tests run on the development server only: Horizon-QA, and CraftTweaker for the script adapters
  gameTestMods("com.github.GTNewHorizons:Horizon-QA:${libs.versions.horizonqa.get()}:dev") {
    isTransitive = false
  }
  gameTestMods("com.github.GTNewHorizons:CraftTweaker:${libs.versions.craftTweaker.get()}:dev") {
    isTransitive = false
  }

  // Soft dependency: every call into Battlegear is guarded by Loader.isModLoaded("battlegear2"), and the
  // interfaces the items expose to it are stripped by @Optional.Interface when the mod is absent.
  compileOnly("com.github.GTNewHorizons:Battlegear2-for-Backhand:${libs.versions.battlegear.get()}:dev") {
    isTransitive = false
  }
  // Present in runClient and runServer so the integration can actually be exercised, but kept off the published
  // metadata because the mod stays optional. Transitive here: it needs Backhand to load at all, which is pinned to a current release.
  runtimeOnlyNonPublishable("com.github.GTNewHorizons:Battlegear2-for-Backhand:${libs.versions.battlegear.get()}:dev")
  runtimeOnlyNonPublishable("com.github.GTNewHorizons:Backhand:${libs.versions.backhand.get()}:dev")
  // Soft dependency for the offhand item: every call is guarded by Loader.isModLoaded("backhand")
  compileOnly("com.github.GTNewHorizons:Backhand:${libs.versions.backhand.get()}:dev") {
    isTransitive = false
  }

  // Remap the original release for compilation and development runs. Keep both mods out of published metadata.
  val thaumcraft = "thaumcraft:Thaumcraft:${libs.versions.thaumcraft.get()}"
  compileOnly(modUtils.deobfuscate(thaumcraft))
  runtimeOnlyNonPublishable(modUtils.deobfuscate(thaumcraft))
  runtimeOnlyNonPublishable("com.azanor.baubles:Baubles:${libs.versions.baubles.get()}:deobf") {
    isTransitive = false
  }

  constraints {
    implementation("org.apache.logging.log4j:log4j-api") {
      version {
        strictly(libs.versions.log4j.get())
      }
      because("Forge 1.7.10/FML cannot scan modern multi-release Log4j jars during mod discovery")
    }
    implementation("org.apache.logging.log4j:log4j-core") {
      version {
        strictly(libs.versions.log4j.get())
      }
      because("Forge 1.7.10/FML cannot scan modern multi-release Log4j jars during mod discovery")
    }
  }
}

eclipse {
  classpath {
    isDownloadSources = true
    isDownloadJavadoc = true
  }
}

idea {
  module {
    isDownloadJavadoc = true
    isDownloadSources = true
    inheritOutputDirs = true
  }
  project {
    this.withGroovyBuilder {
      "settings" {
        "runConfigurations" {
          val self = this.delegate as RunConfigurationContainer
          self.add(Gradle("1. Run Client").apply {
            setProperty("taskNames", listOf("runClient"))
          })
          self.add(Gradle("2. Run Server").apply {
            setProperty("taskNames", listOf("runServer"))
          })
          self.add(Gradle("3. Run Obfuscated Client").apply {
            setProperty("taskNames", listOf("runObfClient"))
          })
          self.add(Gradle("4. Run Obfuscated Server").apply {
            setProperty("taskNames", listOf("runObfServer"))
          })
        }
        "compiler" {
          val self = this.delegate as org.jetbrains.gradle.ext.IdeaCompilerConfiguration
          afterEvaluate {
            self.javac.moduleJavacAdditionalOptions = mapOf(
              (project.name + ".main") to
                tasks.compileJava.get().options.compilerArgs.joinToString(" ") { '"' + it + '"' }
            )
          }
        }
      }
    }
  }
}

tasks.processIdeaSettings.configure {
  dependsOn(tasks.injectTags)
}

tasks.withType<Javadoc>().configureEach {
  isFailOnError = false
  val opts = options as StandardJavadocDocletOptions
  opts.addStringOption("Xdoclint:none", "-quiet")
  opts.encoding = "UTF-8"
  opts.charSet = "UTF-8"
}

tasks.withType<JavaCompile>().configureEach {
  options.encoding = "UTF-8"
}

spotless {
  encoding("UTF-8")
  // Enforce LF line endings across all Spotless formats to avoid CRLF noise and hook shebang issues
  lineEndings = com.diffplug.spotless.LineEnding.UNIX

  java {
    target("src/**/*.java")
    targetExclude("build/**", "run/**", "**/generated/**")
    eclipse().configFile(rootProject.file("spotless.eclipseformat.xml"))
    importOrderFile(rootProject.file("spotless.importorder"))
    removeUnusedImports()
    trimTrailingWhitespace()
    endWithNewline()
  }
  format("misc") {
    target("*.md", ".gitattributes", ".gitignore", ".github/**/*.yml", "gradle/libs.versions.toml")
    trimTrailingWhitespace()
    endWithNewline()
  }
  format("gradle") {
    target("*.gradle", "*.gradle.kts", "gradle/**/*.gradle", "gradle/**/*.gradle.kts")

    targetExclude("build/**", "run/**", ".gradle/**")
    trimTrailingWhitespace()
    endWithNewline()
  }
}

tasks.named("check").configure {
  dependsOn("spotlessCheck")
}

tasks.findByName("extractNatives2")?.let { extractTask ->
  tasks.named("spotlessGradle").configure { mustRunAfter(extractTask) }
  tasks.named("spotlessGradleCheck").configure { mustRunAfter(extractTask) }
}

// runClient loads the game tests and Horizon-QA interactively: the wand, its editor and /qa load and export work on the
// integrated server, for building and revising structure templates
tasks.named<JavaExec>("runClient").configure {
  dependsOn(tasks.named("gameTestClasses"))
  classpath(gameTest.output, gameTestMods)
}

// runServer loads the game tests; with -PgameTests it runs them all in CI mode, reports to build/horizonqa and
// exits with their status
tasks.named<JavaExec>("runServer").configure {
  dependsOn(tasks.named("gameTestClasses"))
  classpath(gameTest.output, gameTestMods)
  // Opt in for the installed-mod test without adding Et Futurum to the usual runtime or published metadata.
  if (project.hasProperty("testEtFuturum")) {
    classpath(configurations.compileClasspath.get().filter { it.name.startsWith("etfuturum-") })
  }
  // -PupdateRecipeIds: the native recipe id snapshot is rewritten from what the mod registers, instead of checked
  if (project.hasProperty("updateRecipeIds")) {
    jvmArgs(
      "-Dminefantasy2tests.updateRecipeIds=" +
        file("src/gameTest/resources/minefantasy2tests/native_recipe_ids.txt").absolutePath,
    )
  }
  val exportBalance = project.hasProperty("exportBalance")
  if (project.hasProperty("gameTests") || exportBalance) {
    val suite =
      if (exportBalance) "minefantasy2:BalanceTest" else project.findProperty("gameTestSelection") ?: "minefantasy2"
    // A world of their own, new for every run: Horizon-QA's void world only applies to a new save, the cells must
    // not dig into the development world, and nothing a previous run left behind may carry over
    val world = layout.projectDirectory.dir("run/horizonqa").asFile
    doFirst { world.deleteRecursively() }
    args("--world", "horizonqa")
    jvmArgs(
      "-Dhorizonqa.mode=ci",
      // -PgameTestSelection narrows the run to some tests, for example one class: minefantasy2:PerSourceTest
      "-Dhorizonqa.tests=$suite",
      "-Dhorizonqa.reportDir=" + layout.buildDirectory.dir("horizonqa").get().asFile.absolutePath,
    )
    // A mod that fails to load stops the server before any test runs, and the run would still exit cleanly: only a
    // fresh report proves the tests ran
    val result = layout.buildDirectory.file("horizonqa/horizonqa-result.json").get().asFile
    doFirst { result.delete() }
    doLast {
      if (!result.isFile) {
        throw GradleException("The game tests did not run: no Horizon-QA report. Check the server log for a load error.")
      }
    }
    if (exportBalance) {
      val root = layout.buildDirectory.dir("balance").get().asFile
      val exports = listOf("standard.csv", "stamina.csv", "modes.csv", "difficulty.csv", "materials.csv", "density.csv")
      lateinit var staging: File
      doFirst {
        staging = Files.createTempDirectory(Files.createDirectories(root.toPath()), ".pending-").toFile()
        systemProperty("minefantasy2tests.exportBalance", staging.absolutePath)
      }
      doLast {
        for (name in exports) {
          val pending = staging.resolve("$name.tmp")
          check(pending.length() > 0) { "Missing balance export: $name" }
          Files.move(pending.toPath(), staging.resolve(name).toPath())
        }
        val published = root.resolve("run-${UUID.randomUUID()}")
        Files.move(staging.toPath(), published.toPath(), StandardCopyOption.ATOMIC_MOVE)
        logger.lifecycle("Balance CSV directory: $published")
      }
    }
  }
}
