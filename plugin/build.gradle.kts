import java.io.File
import java.security.MessageDigest

dependencies {
    compileOnly(project(":api"))

    testImplementation(project(":api"))
    testImplementation("dev.folia:folia-api:26.3.build.31-stable")
}

val resourcePackDirectory = rootProject.layout.projectDirectory.dir("resourcepack/src/main/resources")
val resourcePackArchive = layout.buildDirectory.file(
    "resourcepack/Minevanced-ResourcePack-${project.version}.zip"
)
val resourcePack = tasks.register<org.gradle.api.tasks.bundling.Zip>("resourcePack") {
    from(resourcePackDirectory)
    archiveFileName.set("Minevanced-ResourcePack-${project.version}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("resourcepack"))
}
val generateResourcePackHash = tasks.register("generateResourcePackHash") {
    dependsOn(resourcePack)
    val zipFile = resourcePackArchive.get().asFile
    val outputDirectory = layout.buildDirectory.dir("generated/resourcepack").get().asFile
    inputs.file(zipFile)
    outputs.dir(outputDirectory)
    doLast {
        outputDirectory.mkdirs()
        val digest = MessageDigest.getInstance("SHA-1")
        zipFile.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) {
                    break
                }
                digest.update(buffer, 0, read)
            }
        }
        val hash = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        File(outputDirectory, "resourcepack.sha1").writeText(hash)
    }
}

tasks.processResources {
    dependsOn(generateResourcePackHash)
    from(layout.buildDirectory.dir("generated/resourcepack"))
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("plugin.yml") {
        expand("version" to version)
    }
}

tasks.jar {
    archiveBaseName.set("Minevanced")
    archiveVersion.set(project.version.toString())

    dependsOn(":api:classes", ":core:classes")
    from(project(":api").extensions.getByType<SourceSetContainer>()["main"].output)
    from(project(":core").extensions.getByType<SourceSetContainer>()["main"].output)

    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    manifest {
        attributes(
            "Minevanced-Plugin" to "Minevanced",
            "Minevanced-Version" to project.version.toString(),
            "Minevanced-Core-Api" to 8,
            "Implementation-Title" to "Minevanced",
            "Implementation-Version" to project.version.toString()
        )
    }
}
