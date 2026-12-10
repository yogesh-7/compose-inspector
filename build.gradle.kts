import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.intellij.platform")
}

group = "com.composeinspector"
version = "1.1.1"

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
                <li><b>Performance Inspector</b> — Rules from the android/skills jetpack-compose-performance skill: lazy keys and contentType, per-item work in lazy items, animated values read in composition, remember keys, state derivation, effect misuse, Modifier.composed</li>
                <li><b>Composable Complexity Analyzer</b> — Warns when composables become too large, deeply nested, or have too many parameters</li>
            </ul>
            <br/>
            <h3>Quick Fixes</h3>
            <ul>
                <li>Reorder modifiers automatically</li>
                <li>Wrap objects with remember(keys) { }</li>
                <li>Add missing remember keys</li>
                <li>Replace mutable collections with immutable alternatives</li>
                <li>Remove conflicting/duplicate modifiers</li>
            </ul>
        """.trimIndent()

        changeNotes = """
            <h3>1.1.1</h3>
            <ul>
                <li>New performance inspections based on the android/skills jetpack-compose-performance skill: lazy item keys and contentType, per-item work in lazy items, animated values read in composition, remember without keys, wasteful state derivation, effect misuse, Modifier.composed and onGloballyPositioned</li>
                <li>New quick fix: add missing remember keys</li>
                <li>"Wrap with remember" now adds the keys the expression reads</li>
                <li>Fixed: the unstable lambda inspection no longer flags Column / Row / Box content or other @Composable content blocks</li>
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
