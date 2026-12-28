plugins {
// Uncomment if you are using IntelliJ.
//  idea
    java
    id("com.azuredoom.hytale-tools") version "1.+"
}


tasks.withType<Javadoc>().configureEach {
    (options as org.gradle.external.javadoc.StandardJavadocDocletOptions).addStringOption("Xdoclint:-missing", "-quiet")
}

group = project.property("group").toString()

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(property("java_version").toString().toInt()))
}

hytaleTools {
    javaVersion = property("java_version").toString().toInt()
    hytaleVersion = property("hytale_version").toString()
    manifestServerVersion = property("manifestServerVersion").toString()
    manifestGroup = property("manifest_group").toString()
    modId = property("mod_id").toString()
    modDescription = property("mod_description").toString()
    modUrl = property("mod_url").toString()
    mainClass = property("main_class").toString()
    modCredits = property("mod_author").toString()
    manifestDependencies = property("manifest_dependencies").toString()
    manifestOptionalDependencies = property("manifest_opt_dependencies").toString()
    curseforgeId = property("curseforgeID").toString()
    disabledByDefault = property("disabled_by_default").toString().toBoolean()
    includesPack = property("includes_pack").toString().toBoolean()
    patchline = property("patchline").toString()
    injectServerJavadocsIntoSources = property("injectServerJavadocsIntoSources").toString().toBoolean()
    generateAssetsBinary = property("generateAssetsBinary").toString().toBoolean()
    // hytaleHomeOverride = property("hytaleHomeOverride").toString()
}

repositories {
    mavenCentral()
}

dependencies {
    // Ymmersive Melodies: compileOnly lets our code see its classes without packing them into our jar.
    // The server provides the real classes at runtime because the mod is installed alongside ours.
    compileOnly(files("libs/ymmersive-melodies.jar"))
}

tasks.named<ProcessResources>("processResources") {
    // The local dev server writes its live config here; servers should generate their own.
    exclude("COOP-Support-Melodies.json*")
}

tasks.named<Jar>("jar") {
    archiveBaseName.set(project.property("mod_name").toString())
    archiveVersion.set(project.property("version").toString())
}

// ---- Test server that installs our real .jar, the way other people will ----
// Usage: gradlew runJarServer --console=plain
// We don't use the plugin's runServer because it loads our code from project folders instead of a .jar,
// and Hytale then can't connect our code to Ymmersive Melodies.
val jarServerDir = layout.projectDirectory.dir("run-jar")

val installJarServerMods = tasks.register<Copy>("installJarServerMods") {
    description = "Copies our built .jar and Ymmersive Melodies into the jar test server"
    val modName = project.property("mod_name").toString()
    val modsDir = jarServerDir.dir("mods").asFile
    from(tasks.named<Jar>("jar"))
    from("libs/ymmersive-melodies.jar")
    into(modsDir)
    // Always copy, and first remove our older builds so two versions never load together.
    outputs.upToDateWhen { false }
    doFirst {
        modsDir.listFiles { file -> file.name.startsWith("$modName-") && file.extension == "jar" }
            ?.forEach { it.delete() }
    }
}

tasks.register<JavaExec>("runJarServer") {
    group = "hytale"
    description = "Builds our .jar, installs it on a separate test server and starts that server"
    dependsOn(installJarServerMods, "downloadAssetsZip")

    // Only the Hytale server goes here. Our mod is loaded from the mods folder, like any other mod.
    classpath = configurations.compileClasspath.get().incoming.artifactView {
        componentFilter { it is ModuleComponentIdentifier && it.group == "com.hypixel.hytale" }
    }.files
    mainClass.set("com.hypixel.hytale.Main")
    javaLauncher.set(javaToolchains.launcherFor(java.toolchain))
    workingDir = jarServerDir.asFile
    jvmArgs("-Xms4G", "-Xmx4G")

    // Passes on what you type, so server commands such as "stop" work.
    standardInput = System.`in`

    // Use the same game assets file as runServer.
    val assetsZip = tasks.named<com.azuredoom.gradle.hytale.RunServerTask>("runServer").flatMap { it.assetsZip }
    argumentProviders.add(CommandLineArgumentProvider {
        listOf("--assets", assetsZip.get().asFile.absolutePath, "--allow-op", "--disable-sentry")
    })
}

// Uncomment if you are using IntelliJ.
// idea {
//     module {
//         isDownloadSources = true
//         isDownloadJavadoc = true
//     }
// }
