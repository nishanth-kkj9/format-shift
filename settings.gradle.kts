pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

val withFfmpegKitNext = providers.gradleProperty("withFfmpegKitNext").orNull == "true"
val ffmpegKitMavenRepo = rootDir.resolve("app/local-maven")
val ffmpegKitPom = ffmpegKitMavenRepo.resolve(
    "com/arthenica/ffmpeg-kit-next/9.0.2/ffmpeg-kit-next-9.0.2.pom"
)
if (withFfmpegKitNext && !ffmpegKitPom.isFile) {
    throw GradleException(
        "FFmpegKitNext was enabled, but its local Maven POM is missing at " +
            ffmpegKitPom.absolutePath + ". Run scripts/build-ffmpegkit-next.sh first."
    )
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        if (withFfmpegKitNext) {
            // Generated locally; only the Gradle build resolves this repository.
            maven { url = uri(ffmpegKitMavenRepo) }
        }
    }
}

rootProject.name = "FormatShift"
include(":app")
