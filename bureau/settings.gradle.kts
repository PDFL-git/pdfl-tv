// Appli PC (Windows) de PDFL — projet Gradle à part, fabriqué par GitHub Actions (.github/workflows/pc.yml)
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "pdfl-pc"
