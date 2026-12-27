// Puts the app's compiled code and its unit-test classpath into one folder, so the news watch can run the app's own
// rules with plain java, without Gradle. Used by .github/workflows/haber-izleme.yml:  ./gradlew -I tools/izleme/sinif.init.gradle.kts :app:izlemeSinif
allprojects {
    if (path == ":app") tasks.register("izlemeSinif") {
        dependsOn(provider { (project.tasks.getByName("testDebugUnitTest") as Test).classpath })
        doLast {
            val out = rootProject.file("izleme-sinif").apply { deleteRecursively(); mkdirs() }
            val classpath = (project.tasks.getByName("testDebugUnitTest") as Test).classpath
            // The phone's native voice and screens are not needed; leaving them out keeps the cache small.
            val skip = Regex("onnxruntime|compose|glance|material|firebase|play-services|coil|credentials")
            classpath.files.filter { it.exists() }.forEachIndexed { i, f ->
                val name = "%03d-%s".format(i, f.name)
                if (f.isDirectory) f.copyRecursively(File(out, "$name.d")) else if (!skip.containsMatchIn(f.path)) f.copyTo(File(out, name))
            }
        }
    }
}
