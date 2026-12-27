import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.2.21"
    application
}

dependencies {
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("org.json:json:20250517")
    testImplementation("junit:junit:4.13.2")
}

// The alert rules are the app's own files, not a copy: whole files, or the blocks marked in them.
val app = file("../app/src/main/java/com/ege/newswidget")
val shared = layout.buildDirectory.dir("shared/com/ege/newswidget")
val syncRules by tasks.registering {
    val whole = listOf("AlertPriority.kt", "Gundem.kt", "Classify.kt", "Publishers.kt", "PublisherSelection.kt", "PushStory.kt", "TurkishCase.kt", "TopicFilter.kt", "TopicAlerts.kt")
    // Whole files without their phone-only blocks and Android imports.
    val trimmed = listOf("Breaking.kt", "Digest.kt", "Highlights.kt")
    val blocks = listOf("Model.kt", "AppPrefs.kt", "Outlet.kt")
    inputs.files((whole + blocks + trimmed + "AiSummary.kt" + "Feeds.kt").map { File(app, it) })
    outputs.dir(shared)
    val from = app
    val to = shared.get().asFile
    doLast {
        to.deleteRecursively(); to.mkdirs()
        fun marked(name: String): String {
            val out = StringBuilder()
            var on = false
            for (line in File(from, name).readLines()) when {
                line.trim() == "// shared with the server build (server/)" -> { check(!on) { "$name: nested block" }; on = true }
                line.trim() == "// end shared" -> { check(on) { "$name: stray end" }; on = false }
                on -> out.appendLine(line)
            }
            check(!on && out.isNotBlank()) { "$name: no complete shared block" }
            return out.toString()
        }
        for (name in whole) File(to, name).writeText(File(from, name).readText())
        for (name in blocks) File(to, name).writeText("package com.ege.newswidget\n\nimport java.net.URI\n\n" + marked(name))
        File(to, "AiSummary.kt").writeText("package com.ege.newswidget\n\nimport java.security.MessageDigest\n\nobject AiSummary {\n" + marked("AiSummary.kt") + "}\n")
        File(to, "Feeds.kt").writeText("package com.ege.newswidget\n\nimport java.net.URLEncoder\n\nobject Feeds {\n" +
            marked("Feeds.kt").replace("private fun googleUrl", "internal fun googleUrl") + "}\n")
        for (name in trimmed) {
            val out = StringBuilder()
            var skip = false
            for (line in File(from, name).readLines()) when {
                line.trim().startsWith("// phone-only") -> { check(!skip) { "$name: nested block" }; skip = true }
                line.trim() == "// end phone-only" -> { check(skip) { "$name: stray end" }; skip = false }
                skip || line.startsWith("import android") || line.startsWith("import kotlinx") -> {}
                else -> out.appendLine(line)
            }
            check(!skip) { "$name: open phone-only block" }
            File(to, name).writeText(out.toString())
        }
        // Labels the shared enums point at. The server never shows them.
        val names = to.listFiles()!!.flatMap { f -> Regex("""R\.string\.(\w+)""").findAll(f.readText()).map { it.groupValues[1] } }.toSortedSet()
        File(to, "R.kt").writeText("package com.ege.newswidget\n\nobject R { object string {\n" + names.joinToString("") { "    const val $it = 0\n" } + "} }\n")
    }
}
sourceSets.main { kotlin.srcDir(syncRules.map { shared.get().asFile.parentFile.parentFile.parentFile }) }
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_21) } }
java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
application { mainClass.set("com.ege.newswidget.MainKt")
    applicationDefaultJvmArgs = listOf("-Dstdout.encoding=UTF-8", "-Dfile.encoding=UTF-8", "-XX:+UseSerialGC", "-XX:MaxRAMPercentage=70", "-XX:TieredStopAtLevel=1") }
// One processor, like the service: threads that wait for each other only show there.
tasks.test { useJUnit(); jvmArgs("-XX:ActiveProcessorCount=1"); testLogging { events("failed"); showStandardStreams = true } }

// Same source, same bytes: kur.sh installs a package only if its SHA-256 is the one in paket.sha256.
tasks.withType<AbstractArchiveTask>().configureEach { isPreserveFileTimestamps = false; isReproducibleFileOrder = true }
