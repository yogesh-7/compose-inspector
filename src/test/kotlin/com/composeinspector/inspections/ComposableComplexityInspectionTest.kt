package com.composeinspector.inspections

import com.composeinspector.analysis.ComposableAnalyzer
import com.composeinspector.analysis.ComposeDetector
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction

/**
 * Tests for ComposableAnalyzer complexity metrics.
 *
 * Tests the analysis logic directly on parsed Kotlin PSI.
 */
class ComposableComplexityInspectionTest : BasePlatformTestCase() {

    fun testSimpleFunction_lowComplexity() {
        val file = myFixture.configureByText(
            "Test.kt",
            """
            annotation class Composable

            @Composable
            fun SimpleScreen() {
                println("hello")
            }
            """.trimIndent()
        ) as KtFile

        val fn = PsiTreeUtil.findChildrenOfType(file, KtNamedFunction::class.java)
            .find { it.name == "SimpleScreen" }!!

        val metrics = ComposableAnalyzer.analyze(fn)

        assertTrue("Line count should be low", metrics.lineCount <= 5)
        assertEquals("Parameter count should be 0", 0, metrics.parameterCount)
        assertEquals(ComposableAnalyzer.ComplexityLevel.GREEN, metrics.complexityLevel)
    }

    fun testFunctionWithManyParams_higherComplexity() {
        val file = myFixture.configureByText(
            "Test2.kt",
            """
            annotation class Composable

            @Composable
            fun ComplexScreen(
                p1: String,
                p2: String,
                p3: String,
                p4: String,
                p5: String,
                p6: String,
                p7: String,
                p8: String,
                p9: String,
                p10: String,
                p11: String,
                p12: String
            ) {
                println(p1)
            }
            """.trimIndent()
        ) as KtFile

        val fn = PsiTreeUtil.findChildrenOfType(file, KtNamedFunction::class.java)
            .find { it.name == "ComplexScreen" }!!

        val metrics = ComposableAnalyzer.analyze(fn)

        assertEquals("Should have 12 parameters", 12, metrics.parameterCount)
        assertTrue("Line count should be recorded", metrics.lineCount > 0)
        assertTrue("Score should reflect many parameters (params contribute 24+ points)",
            metrics.complexityScore >= 24)
    }

    fun testComplexityLevels() {
        // Green
        val green = ComposableAnalyzer.ComposableMetrics(
            lineCount = 10, parameterCount = 2, nestingDepth = 1
        )
        assertEquals(ComposableAnalyzer.ComplexityLevel.GREEN, green.complexityLevel)

        // Yellow
        val yellow = ComposableAnalyzer.ComposableMetrics(
            lineCount = 100, parameterCount = 8, nestingDepth = 3,
            rememberCount = 3, sideEffectCount = 2
        )
        assertTrue("Should be at least yellow", yellow.complexityScore > 40)

        // Red
        val red = ComposableAnalyzer.ComposableMetrics(
            lineCount = 300, parameterCount = 8, nestingDepth = 5,
            rememberCount = 5, sideEffectCount = 4, callbackCount = 5, branchCount = 5
        )
        assertEquals(ComposableAnalyzer.ComplexityLevel.RED, red.complexityLevel)
    }

    fun testSuggestions_generated() {
        val metrics = ComposableAnalyzer.ComposableMetrics(
            lineCount = 150, parameterCount = 12, nestingDepth = 7,
            rememberCount = 8, sideEffectCount = 5
        )

        val suggestions = ComposableAnalyzer.generateSuggestions(metrics)

        assertTrue("Should suggest reducing lines",
            suggestions.any { it.contains("length") })
        assertTrue("Should suggest grouping params",
            suggestions.any { it.contains("parameters") })
        assertTrue("Should suggest extracting nesting",
            suggestions.any { it.contains("nesting") })
        assertTrue("Should suggest state holder",
            suggestions.any { it.contains("remember") })
        assertTrue("Should suggest reviewing side-effects",
            suggestions.any { it.contains("side-effects") })
    }
}
