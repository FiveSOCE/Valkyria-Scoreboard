plugins { java }
group = "com.valkyria"
version = "0.1.0"
repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")
}
val paperVersion = providers.gradleProperty("paperApiVersion").orElse("1.21.11-R0.1-SNAPSHOT")
val javaVersion = providers.gradleProperty("compileJavaVersion").map(String::toInt).orElse(21)
dependencies {
    compileOnly("io.papermc.paper:paper-api:${paperVersion.get()}")
    compileOnly("me.clip:placeholderapi:2.11.6")
}
java { toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion.get())) }
tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8"; options.release.set(javaVersion.get()) }
tasks.jar { archiveFileName.set("ValkyriaScoreboard_1.21.11-26.3.jar") }
tasks.processResources { filesMatching("plugin.yml") { expand("version" to project.version) } }
