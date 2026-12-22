dependencies {
    compileOnly(project(":api"))

    testImplementation(project(":api"))
    testImplementation("dev.folia:folia-api:26.3.build.31-stable")
}

tasks.processResources {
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
            "Minevanced-Core-Api" to 11,
            "Implementation-Title" to "Minevanced",
            "Implementation-Version" to project.version.toString()
        )
    }
}
