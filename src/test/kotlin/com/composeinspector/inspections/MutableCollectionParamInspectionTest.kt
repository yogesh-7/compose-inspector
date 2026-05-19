package com.composeinspector.inspections

import com.composeinspector.analysis.ComposeDetector
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import com.intellij.psi.util.PsiTreeUtil

/**
 * Tests for ComposeDetector utility methods.
 *
 * Tests the core detection logic (Composable annotation detection,
 * mutable collection detection, etc.) directly.
 */
class MutableCollectionParamInspectionTest : BasePlatformTestCase() {

    fun testIsComposableFunction_withAnnotation() {
        val file = myFixture.configureByText(
            "Test.kt",
            """
            annotation class Composable

            @Composable
            fun MyScreen() { }

            fun RegularFun() { }
            """.trimIndent()
        ) as KtFile

        val functions = PsiTreeUtil.findChildrenOfType(file, KtNamedFunction::class.java)
        val composableFn = functions.find { it.name == "MyScreen" }!!
        val regularFn = functions.find { it.name == "RegularFun" }!!

        assertTrue("@Composable function should be detected",
            ComposeDetector.isComposableFunction(composableFn))
        assertFalse("Regular function should not be detected",
            ComposeDetector.isComposableFunction(regularFn))
    }

    fun testIsMutableCollectionType() {
        assertTrue(ComposeDetector.isMutableCollectionType("MutableList<String>"))
        assertTrue(ComposeDetector.isMutableCollectionType("MutableMap<String, Int>"))
        assertTrue(ComposeDetector.isMutableCollectionType("MutableSet<String>"))
        assertTrue(ComposeDetector.isMutableCollectionType("ArrayList<String>"))
        assertTrue(ComposeDetector.isMutableCollectionType("HashMap<String, Int>"))

        assertFalse(ComposeDetector.isMutableCollectionType("List<String>"))
        assertFalse(ComposeDetector.isMutableCollectionType("Map<String, Int>"))
        assertFalse(ComposeDetector.isMutableCollectionType("Set<String>"))
        assertFalse(ComposeDetector.isMutableCollectionType("String"))
        assertFalse(ComposeDetector.isMutableCollectionType("Int"))
    }

    fun testModifierChainDetection() {
        val file = myFixture.configureByText(
            "Test2.kt",
            """
            val m = Modifier.padding(16).background(red)
            val x = something.doStuff()
            """.trimIndent()
        ) as KtFile

        val dotExprs = PsiTreeUtil.findChildrenOfType(
            file, org.jetbrains.kotlin.psi.KtDotQualifiedExpression::class.java
        )

        val modifierChains = dotExprs.filter { ComposeDetector.isModifierChain(it) }
        val nonModifierChains = dotExprs.filter { !ComposeDetector.isModifierChain(it) }

        assertTrue("Should detect Modifier chain", modifierChains.isNotEmpty())
        assertTrue("Should detect non-Modifier expression", nonModifierChains.isNotEmpty())
    }

    fun testGetModifierCalls_extractsNames() {
        val file = myFixture.configureByText(
            "Test3.kt",
            """
            val m = Modifier.padding(16).background(red).clip(shape)
            """.trimIndent()
        ) as KtFile

        val dotExprs = PsiTreeUtil.findChildrenOfType(
            file, org.jetbrains.kotlin.psi.KtDotQualifiedExpression::class.java
        )

        // Get the top-level dot expression (not nested ones)
        val topLevel = dotExprs.filter { it.parent !is org.jetbrains.kotlin.psi.KtDotQualifiedExpression }

        assertTrue("Should find top-level modifier chain", topLevel.isNotEmpty())

        val calls = ComposeDetector.getModifierCalls(topLevel.first())
        val callNames = calls.map { it.name }

        assertEquals("Should extract 3 modifier calls", 3, calls.size)
        assertEquals("First should be padding", "padding", callNames[0])
        assertEquals("Second should be background", "background", callNames[1])
        assertEquals("Third should be clip", "clip", callNames[2])
    }
}
