package com.composeinspector.inspections

import com.composeinspector.analysis.ModifierChainAnalyzer
import com.composeinspector.analysis.ComposeDetector
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtPsiFactory

/**
 * Tests for modifier order detection logic.
 *
 * Tests the analysis layer directly rather than via the inspection
 * to avoid Compose dependency resolution issues in the test sandbox.
 */
class ModifierOrderInspectionTest : BasePlatformTestCase() {

    fun testBackgroundBeforeClip_isDetected() {
        val file = myFixture.configureByText(
            "Test.kt",
            """
            val m = Modifier.background(red).clip(round)
            """.trimIndent()
        )

        val ktFile = file as KtFile
        val factory = KtPsiFactory(project)

        // Create mock modifier calls
        val bgCall = factory.createExpression("background(red)") as KtCallExpression
        val clipCall = factory.createExpression("clip(round)") as KtCallExpression

        val calls = listOf(
            ComposeDetector.ModifierCall("background", bgCall),
            ComposeDetector.ModifierCall("clip", clipCall)
        )

        val smells = ModifierChainAnalyzer.checkOrdering(calls)

        assertTrue("Should detect background before clip", smells.isNotEmpty())
        assertTrue("Should mention rounded corners",
            smells.any { it.message.contains("rounded corners") })
    }

    fun testClipBeforeBackground_isClean() {
        val factory = KtPsiFactory(project)

        val clipCall = factory.createExpression("clip(round)") as KtCallExpression
        val bgCall = factory.createExpression("background(red)") as KtCallExpression

        val calls = listOf(
            ComposeDetector.ModifierCall("clip", clipCall),
            ComposeDetector.ModifierCall("background", bgCall)
        )

        val smells = ModifierChainAnalyzer.checkOrdering(calls)

        assertTrue("Correct order should have no smells", smells.isEmpty())
    }

    fun testConflictingModifiers_fillMaxWidthAndWidth() {
        val factory = KtPsiFactory(project)

        val fillCall = factory.createExpression("fillMaxWidth()") as KtCallExpression
        val widthCall = factory.createExpression("width(120)") as KtCallExpression

        val calls = listOf(
            ComposeDetector.ModifierCall("fillMaxWidth", fillCall),
            ComposeDetector.ModifierCall("width", widthCall)
        )

        val smells = ModifierChainAnalyzer.checkConflicts(calls)

        assertTrue("Should detect conflicting modifiers", smells.isNotEmpty())
        assertTrue("Should mention ineffective",
            smells.any { it.message.contains("ineffective") })
    }

    fun testDuplicateModifiers_consecutivePadding() {
        val factory = KtPsiFactory(project)

        val pad1 = factory.createExpression("padding(16)") as KtCallExpression
        val pad2 = factory.createExpression("padding(8)") as KtCallExpression

        val calls = listOf(
            ComposeDetector.ModifierCall("padding", pad1),
            ComposeDetector.ModifierCall("padding", pad2)
        )

        val smells = ModifierChainAnalyzer.checkDuplicates(calls)

        assertTrue("Should detect duplicate padding", smells.isNotEmpty())
        assertTrue("Should mention duplicate",
            smells.any { it.message.contains("consecutive") })
    }

    fun testFullAnalysis_multipleSmells() {
        val factory = KtPsiFactory(project)

        val bgCall = factory.createExpression("background(red)") as KtCallExpression
        val clipCall = factory.createExpression("clip(round)") as KtCallExpression
        val fillCall = factory.createExpression("fillMaxWidth()") as KtCallExpression
        val widthCall = factory.createExpression("width(120)") as KtCallExpression

        val calls = listOf(
            ComposeDetector.ModifierCall("background", bgCall),
            ComposeDetector.ModifierCall("clip", clipCall),
            ComposeDetector.ModifierCall("fillMaxWidth", fillCall),
            ComposeDetector.ModifierCall("width", widthCall)
        )

        val smells = ModifierChainAnalyzer.analyze(calls)

        assertTrue("Should detect multiple smells", smells.size >= 2)
    }

    fun testNoSmells_cleanChain() {
        val factory = KtPsiFactory(project)

        val clipCall = factory.createExpression("clip(round)") as KtCallExpression
        val bgCall = factory.createExpression("background(red)") as KtCallExpression
        val padCall = factory.createExpression("padding(16)") as KtCallExpression

        val calls = listOf(
            ComposeDetector.ModifierCall("clip", clipCall),
            ComposeDetector.ModifierCall("background", bgCall),
            ComposeDetector.ModifierCall("padding", padCall)
        )

        val smells = ModifierChainAnalyzer.analyze(calls)

        assertTrue("Clean chain should have no smells", smells.isEmpty())
    }
}
