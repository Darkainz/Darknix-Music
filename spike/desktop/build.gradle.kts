plugins {
    kotlin("jvm")
    application
}

sourceSets["main"].kotlin.srcDir("../shared")

dependencies {
    implementation("com.github.MetrolistGroup.innertubex:innertubex:v0.14.0")
    implementation("io.ktor:ktor-client-okhttp:3.6.2")
    implementation("uk.co.caprica:vlcj:4.12.1")
}

application {
    mainClass.set("MainKt")
}
