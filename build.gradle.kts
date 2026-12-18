plugins {
    id("java-library")
    id("maven-publish")
    id("com.gtnewhorizons.retrofuturagradle") version "1.4.9"
}

group = "com.fushu.mmce"
version = "0.1.0"

java {
    withSourcesJar()
}

minecraft {
    mcVersion.set("1.12.2")
    username.set("Developer")
    injectedTags.put("VERSION", project.version.toString())
}

// Dev-only smoke/validation harnesses. Compiled and placed on the runClient/runServer
// classpath, but deliberately kept out of the published jar.
val devtools: SourceSet by sourceSets.creating
val devtoolsTest: SourceSet by sourceSets.creating

repositories {
    mavenCentral()
    maven("https://repo.spongepowered.org/maven")
    maven("https://maven.cleanroommc.com")
    maven("https://maven.blamejared.com/")
    maven("https://nexus.gtnewhorizons.com/repository/public/")
    maven("https://cfa2.cursemaven.com")
    maven("https://cursemaven.com")
    maven("https://dl.cloudsmith.io/public/geckolib3/geckolib/maven/")
    mavenLocal()
}

dependencies {
    patchedMinecraft("me.eigenraven.java8unsupported:java-8-unsupported-shim:1.0.0")

    val modularMachineryCurse = (project.findProperty("modularMachineryCurse") as String?)
        ?: "curse.maven:modular-machinery-community-edition-817377:7372953"
    val mmceGuiExtMaven = (project.findProperty("mmceGuiExtMaven") as String?)
        ?: "com.fushu.mmce:MMCEGE:1.3.0"
    val mmcegeLocalJarPath = (project.findProperty("mmcegeLocalJar") as String?)?.trim()
    val mmcegeLocalJar = if (mmcegeLocalJarPath.isNullOrEmpty()) null else file(mmcegeLocalJarPath)

    implementation(rfg.deobf(modularMachineryCurse))

    // The same artifact has to be visible to compilation, runtime and the test source
    // set; declare it once instead of repeating four configuration names per library.
    fun softDependency(notation: Any) {
        compileOnly(notation)
        runtimeOnly(notation)
        testCompileOnly(notation)
        testRuntimeOnly(notation)
    }

    if (mmcegeLocalJar != null && mmcegeLocalJar.exists()) {
        softDependency(files(mmcegeLocalJar))
    } else {
        softDependency(mmceGuiExtMaven)
    }

    softDependency(rfg.deobf("curse.maven:Mekanism-268560:2835175"))

    compileOnly("software.bernie.geckolib:geckolib-forge-1.12.2:3.0.31")
    testCompileOnly("software.bernie.geckolib:geckolib-forge-1.12.2:3.0.31")
    testRuntimeOnly("software.bernie.geckolib:geckolib-forge-1.12.2:3.0.31")
    runtimeOnly("CraftTweaker2:CraftTweaker2-MC1120-Main:1.12-4.1.20.715")
    testRuntimeOnly("CraftTweaker2:CraftTweaker2-MC1120-Main:1.12-4.1.20.715")
    testImplementation("junit:junit:4.13.2")
}

// RFG injects the patched Minecraft jar straight into the main/test source sets rather
// than through a configuration we can extend, so the dev source sets borrow main's already
// resolved classpath instead of trying to re-declare those dependencies.
val mainSources = sourceSets.main.get()
val testSources = sourceSets.test.get()

devtools.compileClasspath += mainSources.compileClasspath + mainSources.output
devtools.runtimeClasspath += mainSources.runtimeClasspath + mainSources.output

devtoolsTest.compileClasspath += testSources.compileClasspath + mainSources.output + devtools.output
devtoolsTest.runtimeClasspath += testSources.runtimeClasspath + mainSources.output + devtools.output

tasks.processResources.configure {
    inputs.property("version", project.version)
    inputs.property("mcversion", minecraft.mcVersion.get())
    filesMatching("mcmod.info") {
        expand(
            mapOf(
                "version" to project.version,
                "mcversion" to minecraft.mcVersion.get()
            )
        )
    }
}

tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "1.8"
    targetCompatibility = "1.8"
    options.encoding = "UTF-8"
}

// Unit tests for the dev harnesses run as part of `check`, not as part of `test`.
val devtoolsTestTask = tasks.register<Test>("devtoolsTest") {
    description = "Runs unit tests for the dev-only validation harnesses."
    group = "verification"
    testClassesDirs = devtoolsTest.output.classesDirs
    classpath = devtoolsTest.runtimeClasspath
}

tasks.check.configure {
    dependsOn(devtoolsTestTask)
}

tasks.withType<JavaExec>().configureEach {
    if (name == "runClient" || name == "runServer") {
        maxHeapSize = "1536m"
        jvmArgs("-XX:TieredStopAtLevel=1", "-XX:CICompilerCount=2")
        // Dev harnesses are only ever loaded in dev runs, never from the published jar.
        classpath(devtools.output)
        if ((project.findProperty("mmceOneBlockDevValidation") as String?)?.toBoolean() == true) {
            systemProperty("mmceoneblock.devValidation", "true")
        }
        if ((project.findProperty("mmceOneBlockClientGuiValidation") as String?)?.toBoolean() == true) {
            systemProperty("mmceoneblock.clientGuiValidation", "true")
        }
    }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
}
