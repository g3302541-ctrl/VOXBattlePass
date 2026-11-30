plugins {
    java
    id("com.gradleup.shadow") version "8.3.6"
}

group = "ru.vox"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.purpurmc.org/snapshots")
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // Purpur API 1.21.4 includes the Paper/Spigot/Bukkit API surface.
    compileOnly("org.purpurmc.purpur:purpur-api:1.21.4-R0.1-SNAPSHOT")
    // Bundle SQLite so the plugin does not rely on server-global libraries.
    implementation("org.xerial:sqlite-jdbc:3.47.2.0")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}

tasks.jar {
    enabled = false
}

tasks.shadowJar {
    archiveFileName.set("VOXBattlePass.jar")
    mergeServiceFiles()
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
