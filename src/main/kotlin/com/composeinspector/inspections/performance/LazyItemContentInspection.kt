package com.composeinspector.inspections.performance

import com.composeinspector.analysis.ComposePsi
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

/**
 * Work that runs once per lazy item and belongs in the parent, or that misfires because lazy
 * items are pre-composed before they are visible.
 *
 * android/skills `jetpack-compose-performance`: lazy layouts §2, §5, §6; effects §2.4 and
 * "No item-level impression effects"; layouts §4 (subcomposition).
 */
class LazyItemContentInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                when (element) {
                    is KtCallExpression -> checkCall(element, holder)
                    is KtDotQualifiedExpression -> checkCompositionLocal(element, holder)
                }
            }
        }
    }

    private fun checkCall(call: KtCallExpression, holder: ProblemsHolder) {
        val name = ComposePsi.calleeName(call) ?: return
        val message = when (name) {
            "indexOf", "indexOfFirst", "indexOfLast" ->
                "'$name' inside a lazy item scans the list for every item (O(N²)) and can go out " +
                        "of bounds during updates. Use itemsIndexed to get the index."
            "collectAsState", "collectAsStateWithLifecycle" ->
                "'$name' inside a lazy item collects the flow once per visible item. Collect it " +
                        "once above the lazy layout and pass the value down."
            "LaunchedEffect", "DisposableEffect" ->
                "'$name' inside a lazy item also runs for items pre-fetched off screen, so impressions " +
                        "fire early or falsely. Use Modifier.onVisibilityChanged for impressions, and " +
                        "register listeners once at screen level."
            "BoxWithConstraints", "SubcomposeLayout" ->
                "'$name' inside a lazy item subcomposes on every item. Prefer standard modifiers, " +
                        "Modifier.layout or a LayoutModifierNode."
            else -> return
        }
        val itemContent = ComposePsi.enclosingLazyItemContent(call) ?: return
        if (name.startsWith("indexOf") && !searchesTheItemList(call, itemContent)) return
        holder.registerProblem(call.calleeExpression ?: call, message)
    }

    /** Only `list.indexOf(...)` on the list the lazy items come from, not `text.indexOf(' ')`. */
    private fun searchesTheItemList(call: KtCallExpression, itemContent: KtLambdaExpression): Boolean {
        val qualified = call.parent as? KtDotQualifiedExpression ?: return false
        if (qualified.selectorExpression != call) return false
        val builder = ComposePsi.ownerCall(itemContent) ?: return false
        val source = builder.valueArguments.firstOrNull {
            val argumentName = it.getArgumentName()?.asName?.asString()
            argumentName == null || argumentName == "items"
        }?.getArgumentExpression() ?: return false
        return qualified.receiverExpression.text == source.text
    }

    /** `LocalContext.current`, `LocalDensity.current`, ... read per item. */
    private fun checkCompositionLocal(expression: KtDotQualifiedExpression, holder: ProblemsHolder) {
        val receiver = expression.receiverExpression as? KtNameReferenceExpression ?: return
        val local = receiver.getReferencedName()
        if (!COMPOSITION_LOCAL.matches(local)) return
        if ((expression.selectorExpression as? KtNameReferenceExpression)?.getReferencedName() != "current") return
        if (ComposePsi.enclosingLazyItemContent(expression) == null) return

        holder.registerProblem(
            expression,
            "'$local.current' is read in every lazy item. Read it once in the parent and pass the " +
                    "value down as a parameter.",
        )
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeLazyItemContentInspection"
    override fun isEnabledByDefault(): Boolean = true

    private companion object {
        val COMPOSITION_LOCAL = Regex("Local[A-Z]\\w*")
    }
}
