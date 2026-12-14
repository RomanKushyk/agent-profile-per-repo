plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.20.1"
    id("org.jetbrains.changelog") version "2.5.0"
}

group = "dev.roman"
version = "1.0.0"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        val localIde = providers.gradleProperty("platformLocalPath")
        if (localIde.isPresent) local(localIde) else webstorm(providers.gradleProperty("platformVersion"))
        bundledPlugin("org.jetbrains.plugins.terminal")
    }
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

intellijPlatform {
    buildSearchableOptions = false
    pluginConfiguration {
        ideaVersion {
            // Explicit: the default is the build of whichever platform is selected, local or downloaded.
            sinceBuild = "262"
            // Open-ended: an IDE upgrade should not disable the plugin.
            untilBuild = provider { null }
        }
    }
    // Signing and publishing read CERTIFICATE_CHAIN, PRIVATE_KEY, PRIVATE_KEY_PASSWORD and
    // PUBLISH_TOKEN from the environment.
    pluginVerification {
        ides {
            // Locally, verifierLocalPath (an installed IDE, set in ~/.gradle/gradle.properties) plus
            // the compile platform cover both ends of the range without downloads; CI checks the
            // recommended IDEs.
            val localIde = providers.gradleProperty("verifierLocalPath")
            if (localIde.isPresent) {
                current()
                local(localIde)
            } else {
                recommended()
            }
        }
    }
}

changelog {
    repositoryUrl = "https://github.com/RomanKushyk/agent-profile-per-repo"
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
}
