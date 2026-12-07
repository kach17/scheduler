plugins { kotlin("jvm") }


kotlin { jvmToolchain(17) }

// Plain Kotlin, no test framework needed: `./gradlew :core:checks`
tasks.register<JavaExec>("checks") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("sched.core.AllChecksKt")
}
