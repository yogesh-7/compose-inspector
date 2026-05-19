package com.composeinspector.analysis

import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.*

/**
 * Core utility for detecting Compose-specific constructs in Kotlin PSI.
 *
 * Provides methods to identify composable functions, modifier chains,
 * and Compose-aware context from the PSI tree.
 */
object ComposeDetector {

    private const val COMPOSABLE_ANNOTATION = "Composable"
    private const val COMPOSABLE_FQ_NAME = "androidx.compose.runtime.Composable"

    private val MODIFIER_CHAIN_STARTERS = setOf(
        "Modifier", "modifier"
    )

    private val COMPOSE_SIDE_EFFECTS = setOf(
        "LaunchedEffect",
        "SideEffect",
        "DisposableEffect",
        "rememberCoroutineScope",
        "rememberUpdatedState",
        "produceState",
        "derivedStateOf",
        "snapshotFlow"
    )

    private val COMPOSE_STATE_FUNCTIONS = setOf(
        "remember",
        "rememberSaveable",
        "mutableStateOf",
        "mutableIntStateOf",
        "mutableLongStateOf",
        "mutableFloatStateOf",
        "mutableDoubleStateOf",
        "mutableStateListOf",
        "mutableStateMapOf"
    )

    private val MUTABLE_COLLECTION_FACTORIES = setOf(
        "mutableListOf",
        "mutableMapOf",
        "mutableSetOf",
        "arrayListOf",
        "linkedSetOf",
        "linkedMapOf",
        "hashSetOf",
        "hashMapOf"
    )

    private val MUTABLE_COLLECTION_TYPES = setOf(
        "MutableList",
        "MutableMap",
        "MutableSet",
        "MutableCollection",
        "ArrayList",
        "LinkedList",
        "HashSet",
        "LinkedHashSet",
        "HashMap",
        "LinkedHashMap"
    )

    private val EXPENSIVE_CONSTRUCTORS = setOf(
        "SimpleDateFormat",
        "DecimalFormat",
        "NumberFormat",
        "DateFormat",
        "Regex",
        "Pattern",
        "Paint",
        "Path",
        "Matrix",
        "Canvas",
        "Bitmap",
        "MediaPlayer",
        "ObjectMapper",
        "Gson",
        "Moshi"
    )

    /**
     * Checks if a function has the @Composable annotation.
     */
    fun isComposableFunction(function: KtNamedFunction): Boolean {
        return function.annotationEntries.any { annotation ->
            val shortName = annotation.shortName?.asString()
            shortName == COMPOSABLE_ANNOTATION
        }
    }

    /**
     * Checks if a lambda expression is annotated with @Composable.
     */
    fun isComposableLambda(lambda: KtLambdaExpression): Boolean {
        val parent = lambda.parent
        if (parent is KtLambdaArgument) {
            val callExpression = parent.parent as? KtCallExpression
            // If the call is to a known composable, the trailing lambda is composable
            return callExpression?.calleeExpression?.text?.first()?.isUpperCase() == true
        }
        return false
    }

    /**
     * Checks if the given PSI element is inside a composable function body.
     */
    fun isInsideComposableBody(element: PsiElement): Boolean {
        var current: PsiElement? = element
        while (current != null) {
            if (current is KtNamedFunction && isComposableFunction(current)) {
                return true
            }
            if (current is KtLambdaExpression && isComposableLambda(current)) {
                return true
            }
            current = current.parent
        }
        return false
    }

    /**
     * Finds the enclosing composable function for a given element.
     */
    fun findEnclosingComposable(element: PsiElement): KtNamedFunction? {
        var current: PsiElement? = element
        while (current != null) {
            if (current is KtNamedFunction && isComposableFunction(current)) {
                return current
            }
            current = current.parent
        }
        return null
    }

    /**
     * Checks if an expression is a Modifier chain (starts with Modifier or modifier parameter).
     */
    fun isModifierChain(expression: KtExpression): Boolean {
        val text = expression.text
        return MODIFIER_CHAIN_STARTERS.any { starter ->
            text.startsWith("$starter.") || text == starter
        }
    }

    /**
     * Extracts the ordered list of modifier method names from a modifier chain expression.
     *
     * For `Modifier.fillMaxWidth().padding(16.dp).background(Color.Red)`,
     * returns ["fillMaxWidth", "padding", "background"]
     */
    fun getModifierCalls(expression: KtExpression): List<ModifierCall> {
        val calls = mutableListOf<ModifierCall>()
        collectModifierCalls(expression, calls)
        return calls
    }

    private fun collectModifierCalls(expression: KtExpression, calls: MutableList<ModifierCall>) {
        when (expression) {
            is KtDotQualifiedExpression -> {
                // Recurse into the receiver (left side)
                collectModifierCalls(expression.receiverExpression, calls)
                // Process the selector (right side)
                val selector = expression.selectorExpression
                if (selector is KtCallExpression) {
                    val name = selector.calleeExpression?.text ?: return
                    calls.add(ModifierCall(name, selector))
                }
            }
            is KtCallExpression -> {
                val name = expression.calleeExpression?.text ?: return
                if (name !in MODIFIER_CHAIN_STARTERS) {
                    calls.add(ModifierCall(name, expression))
                }
            }
            // Base case: "Modifier" reference - nothing to add
        }
    }

    /**
     * Checks if a call expression is creating a mutable collection.
     */
    fun isMutableCollectionFactory(callExpression: KtCallExpression): Boolean {
        val calleeName = callExpression.calleeExpression?.text ?: return false
        return calleeName in MUTABLE_COLLECTION_FACTORIES
    }

    /**
     * Checks if a type reference refers to a mutable collection type.
     */
    fun isMutableCollectionType(typeText: String): Boolean {
        return MUTABLE_COLLECTION_TYPES.any { mutableType ->
            typeText.startsWith(mutableType) ||
                    typeText.contains("<") && typeText.substringBefore("<").trim() in MUTABLE_COLLECTION_TYPES
        }
    }

    /**
     * Checks if a constructor call is for an expensive object.
     */
    fun isExpensiveConstructor(callExpression: KtCallExpression): Boolean {
        val calleeName = callExpression.calleeExpression?.text ?: return false
        return calleeName in EXPENSIVE_CONSTRUCTORS
    }

    /**
     * Checks if an expression is wrapped in a remember { } call.
     */
    fun isWrappedInRemember(element: PsiElement): Boolean {
        var current: PsiElement? = element.parent
        while (current != null) {
            if (current is KtCallExpression) {
                val calleeName = current.calleeExpression?.text
                if (calleeName in COMPOSE_STATE_FUNCTIONS || calleeName == "remember" || calleeName == "rememberSaveable") {
                    return true
                }
            }
            // Don't go past function boundaries
            if (current is KtNamedFunction || current is KtLambdaExpression) {
                break
            }
            current = current.parent
        }
        return false
    }

    /**
     * Checks if a call expression is a Compose side-effect.
     */
    fun isSideEffectCall(callExpression: KtCallExpression): Boolean {
        val calleeName = callExpression.calleeExpression?.text ?: return false
        return calleeName in COMPOSE_SIDE_EFFECTS
    }

    /**
     * Checks if a call expression is a remember/state call.
     */
    fun isStateCall(callExpression: KtCallExpression): Boolean {
        val calleeName = callExpression.calleeExpression?.text ?: return false
        return calleeName in COMPOSE_STATE_FUNCTIONS
    }

    /**
     * Finds all composable functions in a Kotlin file.
     */
    fun findComposableFunctions(file: KtFile): List<KtNamedFunction> {
        return PsiTreeUtil.findChildrenOfType(file, KtNamedFunction::class.java)
            .filter { isComposableFunction(it) }
    }

    /**
     * Represents a single modifier call within a chain.
     */
    data class ModifierCall(
        val name: String,
        val element: KtCallExpression
    )
}
