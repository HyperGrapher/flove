// Only for the recorded takes: tests write files outside the build folder, so they always run.
allprojects {
    tasks.withType<Test>().configureEach {
        outputs.upToDateWhen { false }
        outputs.cacheIf { false }
        maxHeapSize = "4g"
        maxParallelForks = 3
        System.getenv("FILM_RENDER")?.let { systemProperty("robolectric.pixelCopyRenderMode", it) }
        testLogging { showStandardStreams = false }
    }
}
