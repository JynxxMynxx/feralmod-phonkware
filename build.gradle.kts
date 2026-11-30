import java.util.zip.ZipFile
plugins { id("fabric-loom"); `maven-publish` }
group = "feralmod"
version = "2.0.0"
base { archivesName.set("feralmod-phonkware") }
repositories {
    maven { url = uri("https://maven.meteordev.org/snapshots") }
    mavenCentral()
}
dependencies {
    minecraft("com.mojang:minecraft:1.21.11")
    mappings("net.fabricmc:yarn:1.21.11+build.3:v2")
    modImplementation("net.fabricmc:fabric-loader:0.18.4")
    modImplementation("net.fabricmc.fabric-api:fabric-api:0.141.1+1.21.11")
    modCompileOnly(files("libs/Phonkware.jar"))
    modLocalRuntime(files("libs/Phonkware.jar"))
    modLocalRuntime("meteordevelopment:baritone:1.21.11-20260103.131549-1")
    modLocalRuntime(files("libs/runtime/catformat-fabric-2.1.0.jar"))
    runtimeOnly(files("libs/runtime/catformat-core-2.1.0.jar", "libs/runtime/jlayer-1.0.1.jar"))
    runtimeOnly(files("libs/runtime/nether-pathfinder-1.4.1.jar"))
    modCompileOnly("meteordevelopment:baritone:1.21.11-20260103.131549-1")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21; withSourcesJar() }
tasks.withType<JavaCompile>().configureEach { options.release.set(21) }
tasks.test { useJUnitPlatform() }
tasks.processResources { inputs.property("version", project.version); filesMatching("fabric.mod.json") { expand("version" to project.version) } }
val verifyReleaseJar by tasks.registering {
    dependsOn("remapJar")
    doLast {
        ZipFile(layout.buildDirectory.file("libs/feralmod-phonkware-${project.version}.jar").get().asFile).use { zip ->
            val metadata = zip.getInputStream(zip.getEntry("fabric.mod.json")).reader().readText()
            val json = groovy.json.JsonSlurper().parseText(metadata) as Map<*, *>
            check(metadata.contains("phonkware:addon") && metadata.contains("2.0.0") && !(json["depends"] as Map<*, *>).containsKey("meteor-client")) { "Invalid addon metadata" }
            listOf("Feralmod", "modules/ShulkerEview", "modules/AdvancedSpawnProofer", "modules/SmartInv", "modules/SmartAutolog", "modules/PacketLogger", "modules/UnfocusedInputGuard").forEach {
                check(zip.getEntry("feralmod/$it.class") != null) { "Missing class: $it" }
            }
            zip.entries().asSequence().forEach { entry ->
                check(!listOf("meteordevelopment/", "baritone/", "dev/phonk/").any { entry.name.startsWith(it) }) { "Bundled client: ${entry.name}" }
                if (entry.name.endsWith(".class")) {
                    val bytes = zip.getInputStream(entry).readBytes().toString(Charsets.ISO_8859_1)
                    check(!bytes.contains("meteordevelopment/meteorclient") && !bytes.contains("meteordevelopment/orbit")) { "Meteor reference: ${entry.name}" }
                }
            }
            check(zip.getEntry("feralmod/modules/Limiter.class") == null)
            check(zip.entries().asSequence().none { it.name.startsWith("feralmod/verification/") }) { "Smoke harness bundled in release" }
        }
    }
}
tasks.check { dependsOn(verifyReleaseJar) }
val release by tasks.registering(Sync::class) {
    dependsOn(verifyReleaseJar)
    from(layout.buildDirectory.file("libs/feralmod-phonkware-${project.version}.jar"))
    into(layout.buildDirectory.dir("release"))
}
tasks.build { dependsOn(release) }
