package com.composeinspector.analysis

import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtValueArgumentList
import org.jetbrains.kotlin.psi.KtValueArgumentName

/**
 * Small PSI helpers shared by the performance inspections. Everything here is syntax-based so it
 * behaves the same in K1 and K2 mode and when a dependency is not resolved.
 */
object ComposePsi {

    /** Virtualized containers. Key / contentType rules apply only inside these. */
    val LAZY_CONTAINERS = setOf(
        "LazyColumn",
        "LazyRow",
        "LazyVerticalGrid",
        "LazyHorizontalGrid",
        "LazyVerticalStaggeredGrid",
        "LazyHorizontalStaggeredGrid",
    )

    /** Receiver types of DSL helpers such as `fun LazyListScope.feed(...)`. */
    private val LAZY_SCOPE_TYPES = setOf("LazyListScope", "LazyGridScope", "LazyStaggeredGridScope")

    val ITEM_BUILDERS = setOf("items", "itemsIndexed", "item", "stickyHeader")

    private val ITEM_CONTENT_ARGUMENT_NAMES = setOf("itemContent", "content")

    fun calleeName(call: KtCallExpression): String? = call.calleeExpression?.text

    /** The call a lambda is passed to, as a trailing or a regular argument. */
    fun ownerCall(lambda: KtLambdaExpression): KtCallExpression? {
        return when (val parent = lambda.parent) {
            is KtLambdaArgument -> parent.parent as? KtCallExpression
            is KtValueArgument -> (parent.parent as? KtValueArgumentList)?.parent as? KtCallExpression
            else -> null
        }
    }

    /** The argument a lambda is passed as, or null when it isn't a call argument. */
    fun argumentOf(lambda: KtLambdaExpression): KtValueArgument? = lambda.parent as? KtValueArgument

    /** True for `items(...)`, `item { }` and friends called on the implicit lazy DSL receiver. */
    fun isLazyItemBuilder(call: KtCallExpression, names: Set<String> = ITEM_BUILDERS): Boolean {
        if (calleeName(call) !in names) return false
        val parent = call.parent
        if (parent is KtQualifiedExpression && parent.selectorExpression == call) {
            if (parent.receiverExpression.text != "this") return false
        }
        return isInsideLazyDsl(call)
    }

    /** True when [element] sits in a lazy container's DSL block, outside any item content. */
    fun isInsideLazyDsl(element: PsiElement): Boolean {
        var current: PsiElement? = element.parent
        while (current != null) {
            when (current) {
                is KtLambdaExpression -> {
                    val name = ownerCall(current)?.let(::calleeName)
                    if (name in LAZY_CONTAINERS) return true
                    if (name in ITEM_BUILDERS) return false
                }
                is KtNamedFunction -> {
                    val receiver = current.receiverTypeReference?.text?.substringBefore('<')?.trim()
                    return receiver in LAZY_SCOPE_TYPES
                }
            }
            current = current.parent
        }
        return false
    }

    /**
     * The content lambda of the lazy item that [element] is composed in, or null when [element]
     * is not inside lazy item content. `key = { }` and `contentType = { }` lambdas don't count.
     */
    fun enclosingLazyItemContent(element: PsiElement): KtLambdaExpression? {
        var current: PsiElement? = element.parent
        while (current != null && current !is KtNamedFunction) {
            if (current is KtLambdaExpression && isLazyItemContent(current)) return current
            current = current.parent
        }
        return null
    }

    private fun isLazyItemContent(lambda: KtLambdaExpression): Boolean {
        val call = ownerCall(lambda) ?: return false
        if (!isLazyItemBuilder(call)) return false
        val argument = lambda.parent
        if (argument is KtLambdaArgument) return true
        val name = (argument as? KtValueArgument)?.getArgumentName()?.asName?.asString()
        return name in ITEM_CONTENT_ARGUMENT_NAMES
    }

    /** The named function an element is written in (lambdas included). */
    fun enclosingFunction(element: PsiElement): KtNamedFunction? =
        PsiTreeUtil.getParentOfType(element, KtNamedFunction::class.java)

    /** The block statements of a function or lambda body that directly contains [element]. */
    fun enclosingBlock(element: PsiElement): KtBlockExpression? =
        PsiTreeUtil.getParentOfType(element, KtBlockExpression::class.java)

    /**
     * Names declared in [function] (its parameters, and local `val`/`var`s declared outside
     * [scope]) that [scope] reads. Keys for a `remember` around [scope] come from this.
     */
    fun outerNamesReadIn(
        scope: KtExpression,
        function: KtNamedFunction,
        includeLocals: Boolean,
    ): List<String> {
        val candidates = linkedSetOf<String>()
        function.valueParameters.mapNotNullTo(candidates) { it.name }
        if (includeLocals) {
            PsiTreeUtil.findChildrenOfType(function.bodyExpression, KtProperty::class.java)
                .filter { it.isLocal && !PsiTreeUtil.isAncestor(scope, it, false) }
                .filter { it.textOffset < scope.textOffset }
                .mapNotNullTo(candidates) { it.name }
        }
        if (candidates.isEmpty()) return emptyList()

        val shadowed = PsiTreeUtil.findChildrenOfType(scope, KtDeclaration::class.java)
            .filter { it is KtProperty || it is KtParameter }
            .mapNotNull { it.name }
            .toSet()

        val read = linkedSetOf<String>()
        for (reference in PsiTreeUtil.findChildrenOfType(scope, KtNameReferenceExpression::class.java)) {
            val name = reference.getReferencedName()
            if (name !in candidates || name in shadowed) continue
            if (reference.parent is KtValueArgumentName) continue
            val parent = reference.parent
            if (parent is KtQualifiedExpression && parent.selectorExpression == reference) continue
            read += name
        }
        return read.toList()
    }
}
