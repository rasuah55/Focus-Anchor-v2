plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
application { mainClass.set("dev.oneapp.desktop.MainKt") }
dependencies {
    implementation(project(":core"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
}

// The program with its own Java, so it runs on a computer without one: build/appImage/One, to be copied as it is.
tasks.register<Exec>("appImage") {
    dependsOn(tasks.named("installDist"))
    val lib = layout.buildDirectory.dir("install/desktop/lib")
    val out = layout.buildDirectory.dir("appImage")
    // jpackage refuses to write over an image that is there.
    doFirst { out.get().asFile.deleteRecursively() }
    commandLine(
        System.getProperty("java.home") + "/bin/jpackage", "--type", "app-image", "--name", "One",
        "--input", lib.get().asFile.path, "--main-jar", "desktop.jar", "--main-class", "dev.oneapp.desktop.MainKt",
        "--dest", out.get().asFile.path,
        // Named one by one: jdk.crypto.ec is what TLS needs, and nothing asks for it by itself.
        "--add-modules", "java.base,java.desktop,java.logging,java.naming,jdk.crypto.ec,jdk.unsupported",
    )
}
