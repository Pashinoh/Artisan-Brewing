import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.4.21"
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

group = "com.server"
version = "0.8.5-beta.1"

base {
    archivesName.set("artisan-brewing")
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        allWarningsAsErrors.set(true)
        jvmTarget.set(JvmTarget.JVM_25)
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.1.+")
    testImplementation("io.papermc.paper:paper-api:26.1.+")
    testImplementation(platform("org.junit:junit-bom:5.14.5"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v26.1.2:4.115.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

val checkUnusedImports = tasks.register("checkUnusedImports") {
    description = "Fails the build when a Kotlin file imports a symbol it never references."
    group = "verification"

    val kotlinFiles = files(
        fileTree("src/main/kotlin") { include("**/*.kt") },
        fileTree("src/test/kotlin") { include("**/*.kt") }
    )
    inputs.files(kotlinFiles)
    outputs.upToDateWhen { false }
    val rootDir = projectDir

    doLast {
        val importPattern = Regex("(?m)^\\s*import\\s+([\\w.]+)(?:\\s+as\\s+(\\w+))?\\s*$")
        val problems = mutableListOf<String>()

        kotlinFiles.forEach { file ->
            val text = file.readText()
            // A symbol can only be referenced by its simple name at the use site, so a
            // missing simple name in the body means the import is dead. The body scan
            // skips import and package lines so they cannot satisfy the match themselves.
            val body = text.lines()
                .filterNot { it.trimStart().startsWith("import ") || it.trimStart().startsWith("package ") }
                .joinToString("\n")

            importPattern.findAll(text)
                .mapNotNull { match ->
                    val fqn = match.groupValues[1]
                    if (fqn.endsWith(".*")) {
                        null
                    } else {
                        // An aliased import is referenced by its alias, not by the original name.
                        val alias = match.groupValues[2]
                        if (alias.isNotEmpty()) alias to fqn else fqn.substringAfterLast('.') to fqn
                    }
                }
                .forEach { (referencedName, fqn) ->
                    if (!Regex("\\b" + Regex.escape(referencedName) + "\\b").containsMatchIn(body)) {
                        problems += "${file.relativeTo(rootDir)}: unused import $fqn"
                    }
                }
        }

        if (problems.isNotEmpty()) {
            throw GradleException("Unused imports:\n" + problems.joinToString("\n"))
        }
    }
}

tasks.check {
    dependsOn(checkUnusedImports)
}

tasks.processResources {
    val token = mapOf("version" to project.version.toString())
    inputs.properties(token)
    filesMatching("plugin.yml") {
        expand(token)
    }
}

tasks.runServer {
    version = "26.1.2"
    // Paper 26.1.2 preloads the crash report synchronously and OSHI's WMI query blocks
    // forever when the host WMI service is unhealthy, which hangs the server before the
    // plugin loads. Cap the query so the local server still starts.
    jvmArgs("-Doshi.util.wmi.timeout=2000")
}
