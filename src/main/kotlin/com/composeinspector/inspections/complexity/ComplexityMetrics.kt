package com.composeinspector.inspections.complexity

/**
 * Data classes for composable complexity reporting.
 */

/**
 * Holds all computed metrics for a composable function.
 */
data class ComposableMetricsReport(
    val functionName: String,
    val lineCount: Int,
    val parameterCount: Int,
    val nestingDepth: Int,
    val rememberCount: Int,
    val sideEffectCount: Int,
    val callbackCount: Int,
    val modifierChainLength: Int,
    val branchCount: Int,
    val complexityScore: Int,
    val complexityLevel: ComplexityLevel,
    val suggestions: List<String>
)

/**
 * Complexity level with display properties.
 */
enum class ComplexityLevel(val label: String, val emoji: String, val description: String) {
    GREEN("Healthy", "🟢", "This composable has good complexity levels."),
    YELLOW("Moderate", "🟡", "This composable is getting complex. Consider refactoring."),
    RED("Problematic", "🔴", "This composable is too complex. Refactoring is strongly recommended.")
}

/**
 * Represents a single complexity issue found in a composable.
 */
data class ComplexityIssue(
    val metric: String,
    val currentValue: Int,
    val threshold: Int,
    val message: String,
    val suggestion: String
)

/**
 * Configurable thresholds for complexity analysis.
 */
data class ComplexityThresholds(
    val maxLineCount: Int = 100,
    val maxParameterCount: Int = 8,
    val maxNestingDepth: Int = 5,
    val maxRememberCount: Int = 5,
    val maxSideEffectCount: Int = 3,
    val maxCallbackCount: Int = 5,
    val maxBranchCount: Int = 5,
    val yellowScoreThreshold: Int = 40,
    val redScoreThreshold: Int = 70
)
