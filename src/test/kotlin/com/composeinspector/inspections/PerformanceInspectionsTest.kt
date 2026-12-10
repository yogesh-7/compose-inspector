package com.composeinspector.inspections

import com.composeinspector.inspections.performance.AnimatedValueInCompositionInspection
import com.composeinspector.inspections.performance.EffectUsageInspection
import com.composeinspector.inspections.performance.LazyItemContentInspection
import com.composeinspector.inspections.performance.LazyItemKeysInspection
import com.composeinspector.inspections.performance.LegacyModifierApiInspection
import com.composeinspector.inspections.performance.RememberMissingKeysInspection
import com.composeinspector.inspections.performance.StateDerivationInspection
import com.composeinspector.inspections.stability.UnrememberedObjectInspection
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Rules taken from android/skills `jetpack-compose-performance`. The inspections are syntax-based,
 * so the snippets don't need the real Compose libraries: only `@Composable` is declared.
 */
class PerformanceInspectionsTest : BasePlatformTestCase() {

    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject(
            "androidx/compose/runtime/Composable.kt",
            """
            package androidx.compose.runtime

            @Target(AnnotationTarget.FUNCTION, AnnotationTarget.TYPE, AnnotationTarget.TYPE_PARAMETER)
            annotation class Composable
            """.trimIndent(),
        )
    }

    private fun problems(inspection: LocalInspectionTool, code: String): List<String> {
        myFixture.enableInspections(inspection)
        myFixture.configureByText(
            "Test.kt",
            "import androidx.compose.runtime.Composable\n\n" + code.trimIndent(),
        )
        return myFixture.doHighlighting()
            .filter { it.inspectionToolId == inspection.shortName }
            .mapNotNull { it.description }
    }

    // ── Lazy item keys ───────────────────────────────────────────────────────

    fun testLazyItemsWithoutKeyAndContentTypeIsFlagged() {
        val found = problems(
            LazyItemKeysInspection(),
            """
            @Composable
            fun Feed(list: List<Post>) {
                LazyColumn { items(list) { Row(it) } }
            }
            """,
        )
        assertEquals(1, found.size)
        assertTrue(found.single().contains("key and contentType"))
    }

    fun testLazyItemsWithKeyOnlyIsFlaggedForContentType() {
        val found = problems(
            LazyItemKeysInspection(),
            """
            @Composable
            fun Feed(list: List<Post>) {
                LazyColumn { items(list, key = { it.id }) { Row(it) } }
            }
            """,
        )
        assertEquals(1, found.size)
        assertTrue(found.single().contains("without contentType"))
    }

    fun testLazyItemsWithKeyAndContentTypeIsClean() {
        assertEmpty(
            problems(
                LazyItemKeysInspection(),
                """
                @Composable
                fun Feed(list: List<Post>) {
                    LazyColumn { items(list, key = { it.id }, contentType = { it.type }) { Row(it) } }
                }
                """,
            )
        )
    }

    fun testNonLazyColumnLoopIsNotFlagged() {
        assertEmpty(
            problems(
                LazyItemKeysInspection(),
                """
                @Composable
                fun Feed(list: List<Post>) {
                    Column { list.forEach { Row(it) } }
                    Column { items(list) { Row(it) } }
                }
                """,
            )
        )
    }

    fun testLazyScopeExtensionIsChecked() {
        val found = problems(
            LazyItemKeysInspection(),
            """
            fun LazyListScope.feed(list: List<Post>) {
                items(list) { Row(it) }
            }
            """,
        )
        assertEquals(1, found.size)
    }

    fun testIndexAndHashCodeKeysAreFlagged() {
        val found = problems(
            LazyItemKeysInspection(),
            """
            @Composable
            fun Feed(list: List<Post>) {
                LazyColumn {
                    itemsIndexed(list, key = { index, _ -> index }, contentType = { _, _ -> 0 }) { _, p -> Row(p) }
                    items(list, key = { it.hashCode() }, contentType = { 0 }) { Row(it) }
                }
            }
            """,
        )
        assertEquals(2, found.size)
        assertTrue(found.any { it.contains("item index") })
        assertTrue(found.any { it.contains("hashCode()") })
    }

    // ── Lazy item content ────────────────────────────────────────────────────

    fun testPerItemWorkIsFlagged() {
        val found = problems(
            LazyItemContentInspection(),
            """
            @Composable
            fun Feed(list: List<Post>, flow: Flow<Int>) {
                LazyColumn {
                    items(list, key = { it.id }, contentType = { 0 }) { post ->
                        val index = list.indexOf(post)
                        val context = LocalContext.current
                        val count = flow.collectAsStateWithLifecycle(0)
                        LaunchedEffect(post.id) { log(post) }
                        BoxWithConstraints { }
                        val space = post.title.indexOf(' ')
                    }
                }
            }
            """,
        )
        assertEquals(found.joinToString("\n"), 5, found.size)
    }

    fun testSameCallsOutsideLazyItemsAreClean() {
        assertEmpty(
            problems(
                LazyItemContentInspection(),
                """
                @Composable
                fun Screen(list: List<Post>, flow: Flow<Int>) {
                    val context = LocalContext.current
                    val count = flow.collectAsStateWithLifecycle(0)
                    LaunchedEffect(Unit) { }
                    Column { list.forEach { post -> list.indexOf(post) } }
                    LazyColumn(modifier = Modifier.padding(LocalDensity.current.density)) { }
                }
                """,
            )
        )
    }

    // ── Animated values read in composition ──────────────────────────────────

    fun testAnimatedValueInModifierIsFlagged() {
        val found = problems(
            AnimatedValueInCompositionInspection(),
            """
            @Composable
            fun Fade(visible: Boolean) {
                val alpha by animateFloatAsState(if (visible) 1f else 0f)
                val shift by animateDpAsState(if (visible) 0.dp else 8.dp)
                Box(Modifier.alpha(alpha).offset(x = shift))
            }
            """,
        )
        assertEquals(2, found.size)
        assertTrue(found.any { it.contains("graphicsLayer") })
        assertTrue(found.any { it.contains("offset { IntOffset") })
    }

    fun testDeferredOrStaticReadsAreClean() {
        assertEmpty(
            problems(
                AnimatedValueInCompositionInspection(),
                """
                @Composable
                fun Fade(visible: Boolean) {
                    val alpha by animateFloatAsState(if (visible) 1f else 0f)
                    val fixed = 0.5f
                    Box(Modifier.graphicsLayer { this.alpha = alpha }.alpha(fixed).offset { IntOffset(0, 0) })
                }
                """,
            )
        )
    }

    // ── remember keys ────────────────────────────────────────────────────────

    fun testRememberReadingParameterWithoutKeyIsFlaggedAndFixed() {
        val found = problems(
            RememberMissingKeysInspection(),
            """
            @Composable
            fun Label(timestamp: Long, locale: Locale) {
                val text = remember { format(timestamp, locale) }
            }
            """,
        )
        assertEquals(1, found.size)
        assertTrue(found.single().contains("'timestamp', 'locale'"))

        myFixture.launchAction(myFixture.getAllQuickFixes().single { it.text == "Add keys: remember(timestamp, locale)" })
        assertTrue(myFixture.file.text.contains("remember(timestamp, locale) { format(timestamp, locale) }"))
    }

    fun testRememberPatternsThatNeedNoKeysAreClean() {
        assertEmpty(
            problems(
                RememberMissingKeysInspection(),
                """
                @Composable
                fun Screen(initial: Int, threshold: Int, timestamp: Long) {
                    val keyed = remember(timestamp) { format(timestamp) }
                    val seeded = remember { mutableStateOf(initial) }
                    val derived = remember { derivedStateOf { count > threshold } }
                    val selector = remember { Clock.timestamp }
                    val named = remember { Stamp(timestamp = 1) }
                    val shadowed = remember { listOf(1).map { timestamp -> timestamp + 1 } }
                }
                """,
            )
        )
    }

    fun testWrapWithRememberQuickFixAddsKeys() {
        myFixture.enableInspections(UnrememberedObjectInspection())
        myFixture.configureByText(
            "Test.kt",
            """
            import androidx.compose.runtime.Composable

            @Composable
            fun Date(pattern: String) {
                val formatter = SimpleDateFormat(pattern)
            }
            """.trimIndent(),
        )
        myFixture.launchAction(myFixture.getAllQuickFixes().single { it.text == "Wrap with remember" })
        assertTrue(myFixture.file.text, myFixture.file.text.contains("remember(pattern) { SimpleDateFormat(pattern) }"))
    }

    // ── State derivation ─────────────────────────────────────────────────────

    fun testWastefulDerivationsAreFlagged() {
        val found = problems(
            StateDerivationInspection(),
            """
            @Composable
            fun Screen(items: List<Int>, listState: LazyListState) {
                val count by remember { derivedStateOf { items.size } }
                val empty by remember { derivedStateOf { items.isEmpty() } }
                val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
                val late by produceState(0) { snapshotFlow { listState.firstVisibleItemIndex }.collect { value = it } }
            }
            """,
        )
        assertEquals(found.joinToString("\n"), 3, found.size)
    }

    // ── Effects ──────────────────────────────────────────────────────────────

    fun testEffectMisuseIsFlagged() {
        val found = problems(
            EffectUsageInspection(),
            """
            @Composable
            fun Screen(id: String) {
                LaunchedEffect(Unit) { loadA() }
                LaunchedEffect(Unit) { loadB() }
                LaunchedEffect(id) { loadC(id) }
                DisposableEffect(Unit) {
                    log()
                    onDispose { }
                }
                DisposableEffect(id) {
                    val listener = register()
                    onDispose { listener.remove() }
                }
                Handler(Looper.getMainLooper()).postDelayed({ hide() }, 3000L)
            }

            fun notComposable() {
                Handler(Looper.getMainLooper()).postDelayed({ hide() }, 3000L)
            }
            """,
        )
        assertEquals(found.joinToString("\n"), 3, found.size)
        assertTrue(found.any { it.contains("Combine them") })
        assertTrue(found.any { it.contains("SideEffect") })
        assertTrue(found.any { it.contains("delay()") })
    }

    // ── Legacy modifier APIs ─────────────────────────────────────────────────

    fun testComposedAndOnGloballyPositionedAreFlagged() {
        val found = problems(
            LegacyModifierApiInspection(),
            """
            fun Modifier.shimmer(): Modifier = composed { this }

            @Composable
            fun Screen() {
                Box(Modifier.onGloballyPositioned { }.onPlaced { })
            }
            """,
        )
        assertEquals(2, found.size)
    }
}
