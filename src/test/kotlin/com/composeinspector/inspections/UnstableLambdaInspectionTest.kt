package com.composeinspector.inspections

import com.composeinspector.inspections.stability.UnstableLambdaInspection
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class UnstableLambdaInspectionTest : BasePlatformTestCase() {

    override fun setUp() {
        super.setUp()
        myFixture.enableInspections(UnstableLambdaInspection())
        myFixture.addFileToProject(
            "androidx/compose/runtime/Composable.kt",
            """
            package androidx.compose.runtime

            @Target(AnnotationTarget.FUNCTION, AnnotationTarget.TYPE, AnnotationTarget.TYPE_PARAMETER)
            annotation class Composable

            class MutableState<T>(var value: T)
            fun <T> mutableStateOf(value: T): MutableState<T> = MutableState(value)
            inline fun <T> remember(calculation: () -> T): T = calculation()
            """.trimIndent(),
        )
        myFixture.addFileToProject(
            "androidx/compose/foundation/layout/Layouts.kt",
            """
            package androidx.compose.foundation.layout

            import androidx.compose.runtime.Composable

            @Composable
            inline fun Column(modifier: Any? = null, content: @Composable () -> Unit) { content() }

            @Composable
            inline fun Row(modifier: Any? = null, content: @Composable () -> Unit) { content() }
            """.trimIndent(),
        )
        myFixture.addFileToProject(
            "sample/Widgets.kt",
            """
            package sample

            import androidx.compose.runtime.Composable

            @Composable
            fun Button(onClick: () -> Unit, content: @Composable () -> Unit) { }

            @Composable
            fun Card(action: () -> Unit) { }

            @Composable
            fun Scaffold(topBar: @Composable () -> Unit, body: @Composable () -> Unit) { }

            @Composable
            inline fun Clickable(onClick: () -> Unit) { onClick() }

            @Composable
            inline fun Deferred(noinline onClick: () -> Unit) { }

            @Composable
            inline fun Nested(crossinline onClick: () -> Unit) { }

            class Holder(block: () -> Unit)
            """.trimIndent(),
        )
    }

    private fun lambdaWarnings(body: String): List<String> {
        myFixture.configureByText(
            "Screen.kt",
            """
            package sample

            import androidx.compose.runtime.Composable
            import androidx.compose.runtime.mutableStateOf
            import androidx.compose.runtime.remember
            import androidx.compose.foundation.layout.Column
            import androidx.compose.foundation.layout.Row

            @Composable
            fun Screen() {
                val count = remember { mutableStateOf(0) }
            $body
            }
            """.trimIndent(),
        )
        return myFixture.doHighlighting()
            .mapNotNull { it.description }
            .filter { it.startsWith("Lambda capturing mutable state") }
    }

    fun testColumnContentReadingStateIsNotFlagged() {
        assertEmpty(lambdaWarnings("    Column { Text(count.value) }"))
    }

    fun testRowContentWithModifierIsNotFlagged() {
        assertEmpty(lambdaWarnings("    Row(modifier = null) { Text(count.value) }"))
    }

    fun testNamedComposableContentIsNotFlagged() {
        assertEmpty(
            lambdaWarnings("    Scaffold(topBar = { Text(count.value) }, body = { Text(count.value) })")
        )
    }

    fun testComposableTrailingContentOfNonInlineCallIsNotFlagged() {
        val warnings = lambdaWarnings("    Button(onClick = { }) { Text(count.value) }")
        assertEmpty(warnings)
    }

    fun testCallbackToNonInlineComposableIsFlagged() {
        val warnings = lambdaWarnings("    Button(onClick = { count.value++ }) { }")
        assertEquals(1, warnings.size)
        assertTrue(warnings.single().contains("Button"))
    }

    fun testPositionalCallbackIsFlagged() {
        assertEquals(1, lambdaWarnings("    Card({ count.value++ })").size)
    }

    fun testCallbackNotNamedOnIsFlaggedWhenResolved() {
        assertEquals(1, lambdaWarnings("    Card(action = { count.value++ })").size)
    }

    fun testCallbackToInlineComposableIsNotFlagged() {
        assertEmpty(lambdaWarnings("    Clickable(onClick = { count.value++ })"))
    }

    fun testNoinlineCallbackIsFlagged() {
        assertEquals(1, lambdaWarnings("    Deferred(onClick = { count.value++ })").size)
    }

    fun testCrossinlineCallbackIsFlagged() {
        assertEquals(1, lambdaWarnings("    Nested { count.value++ }").size)
    }

    fun testConstructorLambdaIsNotFlagged() {
        assertEmpty(lambdaWarnings("    Holder { count.value++ }"))
    }

    fun testUnresolvedCallOnlyFlagsCallbackNamedArguments() {
        val warnings = lambdaWarnings(
            """
                Unknown { Text(count.value) }
                Unknown(content = { Text(count.value) })
                Unknown(onDismiss = { count.value = 0 })
            """.trimIndent().prependIndent("    ")
        )
        assertEquals(1, warnings.size)
    }
}
