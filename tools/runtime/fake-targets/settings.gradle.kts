// Runtime test harness only (never shipped): fake apps whose package names and view IDs match the detection targets,
// so the real ShortsHunter pipeline can be exercised on an emulator without YouTube / Instagram / TikTok installed.
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "fake-targets"
include(":youtube", ":instagram", ":tiktok")
