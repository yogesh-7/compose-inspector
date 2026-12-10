package com.composeinspector.inspections.performance

import com.composeinspector.analysis.ComposePsi
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

/**
 * State derivations that cost more than they save.
 *
 * android/skills `jetpack-compose-performance`:
 * - lazy layouts §3: `derivedStateOf { list.size }` / `isEmpty()` wraps an O(1) read in a
 *   DerivedState with snapshot tracking; read the property directly.
 * - state and stability "Synchronous State Derivation": `produceState` + `snapshotFlow` over
 *   Compose state is asynchronous; derive it synchronously with `remember { derivedStateOf { } }`.
 */
class StateDerivationInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtCallExpression) return
                when (ComposePsi.calleeName(element)) {
                    "derivedStateOf" -> checkDerivedSize(element, holder)
                    "produceState" -> checkProduceStateSnapshotFlow(element, holder)
                }
            }
        }
    }

    private fun checkDerivedSize(call: KtCallExpression, holder: ProblemsHolder) {
        val lambda = call.lambdaArguments.singleOrNull()?.getLambdaExpression() ?: return
        val statement = lambda.bodyExpression?.statements?.singleOrNull() as? KtDotQualifiedExpression ?: return
        if (statement.receiverExpression !is KtNameReferenceExpression) return

        val selector = statement.selectorExpression
        val property = when {
            selector is KtNameReferenceExpression && selector.getReferencedName() == "size" -> "size"
            selector is KtCallExpression && selector.valueArguments.isEmpty() &&
                    ComposePsi.calleeName(selector) in SIZE_CHECKS -> "${ComposePsi.calleeName(selector)}()"
            else -> return
        }
        holder.registerProblem(
            call.calleeExpression ?: call,
            "derivedStateOf around '${statement.receiverExpression.text}.$property' costs more than the " +
                    "O(1) read it wraps. Read '${statement.text}' directly.",
        )
    }

    private fun checkProduceStateSnapshotFlow(call: KtCallExpression, holder: ProblemsHolder) {
        val lambda = call.lambdaArguments.singleOrNull()?.getLambdaExpression() ?: return
        val usesSnapshotFlow = PsiTreeUtil.collectElementsOfType(lambda, KtCallExpression::class.java)
            .any { ComposePsi.calleeName(it) == "snapshotFlow" }
        if (!usesSnapshotFlow) return

        holder.registerProblem(
            call.calleeExpression ?: call,
            "produceState + snapshotFlow derives Compose state asynchronously, a frame late. Derive " +
                    "it synchronously with remember { derivedStateOf { ... } } (computedStateOf on " +
                    "Compose 1.13+).",
        )
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeStateDerivationInspection"
    override fun isEnabledByDefault(): Boolean = true

    private companion object {
        val SIZE_CHECKS = setOf("isEmpty", "isNotEmpty")
    }
}
