// The game rules: plain Kotlin with no Android in it, so it can be tested quickly on any machine.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

tasks.withType<Test> {
    // The bank tests read the real question packs from the app.
    systemProperty("packs", rootProject.file("app/src/main/assets/questions").absolutePath)
}
