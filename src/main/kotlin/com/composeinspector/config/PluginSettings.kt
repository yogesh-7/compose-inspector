package com.composeinspector.config

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.project.Project

/**
 * Persistent plugin settings stored per-project.
 *
 * Configurable thresholds for complexity analysis,
 * enabled/disabled inspection categories, and severity overrides.
 */
@Service(Service.Level.PROJECT)
@State(
    name = "ComposeSmellDetectorSettings",
    storages = [Storage("composeSmellDetector.xml")]
)
class PluginSettings : PersistentStateComponent<PluginSettings.State> {

    data class State(
        // Complexity thresholds
        var maxComposableLineCount: Int = 100,
        var maxParameterCount: Int = 8,
        var maxNestingDepth: Int = 5,
        var maxRememberCount: Int = 5,
        var maxSideEffectCount: Int = 3,

        // Complexity score thresholds
        var yellowScoreThreshold: Int = 40,
        var redScoreThreshold: Int = 70,

        // Enabled categories
        var modifierInspectionsEnabled: Boolean = true,
        var stabilityInspectionsEnabled: Boolean = true,
        var complexityInspectionsEnabled: Boolean = true,

        // Custom expensive types (in addition to defaults)
        var customExpensiveTypes: String = "",

        // Custom mutable collection types (in addition to defaults)
        var customMutableTypes: String = ""
    )

    private var state = State()

    override fun getState(): State = state

    override fun loadState(state: State) {
        this.state = state
    }

    companion object {
        fun getInstance(project: Project): PluginSettings {
            return project.getService(PluginSettings::class.java)
        }
    }
}
