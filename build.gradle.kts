import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.intellij.platform")
}

group = "com.composeinspector"
version = "1.0.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation("junit:junit:4.13.2")

    intellijPlatform {
        intellijIdeaCommunity("2024.1")

        bundledPlugin("org.jetbrains.kotlin")

        pluginVerifier()
        zipSigner()
        testFramework(TestFrameworkType.Platform)
    }
}

intellijPlatform {
    pluginConfiguration {
        id = "com.composeinspector.compose-inspector"
        name = "Compose Inspector"
        version = project.version.toString()

        description = """
            <h2>Compose Inspector</h2>
            <p>Static analysis for scalable Jetpack Compose codebases.</p>
            <p>Detect Compose code smells before they become architecture problems.</p>
            <br/>
            <h3>Features (MVP)</h3>
            <ul>
                <li><b>Modifier Smell Detector</b> — Detects problematic modifier chains, ordering issues, conflicts, and duplicates</li>
                <li><b>Stability Inspector</b> — Flags unstable parameters, mutable collections, and non-remembered expensive objects</li>
                <li><b>Composable Complexity Analyzer</b> — Warns when composables become too large, deeply nested, or have too many parameters</li>
            </ul>
            <br/>
            <h3>Quick Fixes</h3>
            <ul>
                <li>Reorder modifiers automatically</li>
                <li>Wrap objects with remember { }</li>
                <li>Replace mutable collections with immutable alternatives</li>
                <li>Remove conflicting/duplicate modifiers</li>
            </ul>
        """.trimIndent()

        ideaVersion {
            sinceBuild = "241"
            untilBuild = provider { null }
        }

        vendor {
            name = "Compose Inspector"
            url = "https://github.com/yogesh-7/compose-inspector"
        }
    }
}

tasks {
    wrapper {
        gradleVersion = "9.0"
    }
}
