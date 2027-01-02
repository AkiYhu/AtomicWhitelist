plugins {
    id("com.android.application") version "9.1.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

// Keep generated build output outside the source tree when the sibling
// workspace exists (or ATOMICWHITELIST_WORKSPACE points to one). CI checkouts
// without a workspace keep Gradle's default build/ directories.
val workspaceDir: File? = System.getenv("ATOMICWHITELIST_WORKSPACE")
    ?.takeIf { it.isNotBlank() }
    ?.let(::file)
    ?: rootProject.layout.projectDirectory.dir("../AtomicWhitelist-Workspace").asFile
        .takeIf { it.isDirectory }

if (workspaceDir != null) {
    layout.buildDirectory.set(File(workspaceDir, "build/root"))
    subprojects {
        val relative = path.removePrefix(":").replace(':', '/')
        layout.buildDirectory.set(File(workspaceDir, "build/$relative"))
    }
}
