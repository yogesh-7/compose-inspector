<div align="center">

<img src="src/main/resources/META-INF/pluginIcon.svg" width="96" alt="Compose Inspector icon"/>

# Compose Inspector

**Static analysis for Jetpack Compose, right inside Android Studio and IntelliJ IDEA.**
Catch modifier, stability, performance and complexity smells before they reach code review.

[![JetBrains Marketplace](https://img.shields.io/badge/JetBrains%20Marketplace-Compose%20Inspector-000000?logo=jetbrains)](https://plugins.jetbrains.com/plugin/31839)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![IntelliJ Platform](https://img.shields.io/badge/IntelliJ%20Platform-2024.1%2B-blue)

</div>

## What it catches

```kotlin
@Composable
fun ModifierOrderSmell() {
    Box(
        modifier = Modifier
            .background(Color.Red)       // ⚠️ Incorrect modifier ordering: background ignores the rounded clip
            .clip(RoundedCornerShape(12.dp))
    )                                    // 💡 Quick fix: move clip() before background()
}
```

| Group | Inspections | Quick fixes |
| --- | --- | --- |
| **Modifiers** | Incorrect ordering · Duplicate modifiers · Conflicting modifiers (e.g. `fillMaxWidth()` + `width()`) | Reorder · Remove duplicate or conflicting modifier |
| **Stability** | Mutable collection passed to a composable · Expensive object not wrapped in `remember` · Callback lambda (`onClick`, …) reading mutable state, passed to a non-inline composable | Wrap in `remember(keys) { }` · Switch to a read-only collection |
| **Performance** | Lazy `items` without `key` / `contentType`, or keyed on index / `hashCode()` · Per-item work in lazy items (`indexOf`, `CompositionLocal` reads, flow collection, effects, `BoxWithConstraints`) · Animated value read in composition instead of `graphicsLayer { }` / `offset { }` · `remember { }` reading parameters without keys · `derivedStateOf { list.size }` and `produceState` + `snapshotFlow` · Repeated `LaunchedEffect`s, empty `onDispose { }`, `Handler.postDelayed` / `Timer` · `Modifier.composed` and `onGloballyPositioned` | Add `remember` keys |
| **Complexity** | Composable over 100 lines · More than 8 parameters · Nesting deeper than 5 levels (all configurable) | – |

The performance rules follow the [`jetpack-compose-performance`](https://github.com/android/skills/tree/main/jetpack-compose/jetpack-compose-performance) skill in [android/skills](https://github.com/android/skills), including its scope guards: key rules apply only to lazy containers, and nothing suggests `@Stable`, `@Immutable` or `ImmutableList`.

All inspections live under **Settings → Editor → Inspections → Kotlin → Compose Inspector**, where you can turn each one on or off. A **Compose Inspector** tool window shows a dashboard of the current file.

## Install

**From the Marketplace:** in Android Studio or IntelliJ IDEA, open **Settings → Plugins → Marketplace**, search for **Compose Inspector** and click **Install**. Or install it from the [plugin page](https://plugins.jetbrains.com/plugin/31839).

Works with IntelliJ Platform 2024.1 (build 241) and newer, including current Android Studio releases.

## How to run it from source

Requirements: JDK 17.

```bash
git clone https://github.com/yogesh-7/compose-inspector.git
cd compose-inspector

# Launch a sandbox IDE with the plugin installed
./gradlew runIde

# Run the inspection tests
./gradlew test

# Build an installable ZIP into build/distributions/
./gradlew buildPlugin
```

In the sandbox IDE, open [`sample/SampleSmells.kt`](sample/SampleSmells.kt). It has one example of every smell, so you can watch each inspection and quick fix fire.

## Contributing

Ideas for new Compose inspections, bug reports and PRs are welcome. Open an issue describing the anti-pattern you want caught, with a short code sample.
