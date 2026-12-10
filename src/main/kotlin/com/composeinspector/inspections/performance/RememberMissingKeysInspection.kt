package com.composeinspector.inspections.performance

import com.composeinspector.analysis.ComposeDetector
import com.composeinspector.analysis.ComposePsi
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtPsiFactory

/**
 * `remember { }` without keys that reads a parameter of the composable keeps the first value
 * forever: when the parameter changes, the cached result goes stale.
 *
 * android/skills `jetpack-compose-performance`, state and stability §5. State seeds
 * (`remember { mutableStateOf(initial) }`) and `derivedStateOf` are left alone: the first reads
 * the initial value on purpose, and the second must not take state reads as keys.
 */
class RememberMissingKeysInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtCallExpression) return
                if (ComposePsi.calleeName(element) != "remember") return
                if (element.valueArguments.any { it !is KtLambdaArgument }) return
                val lambda = element.lambdaArguments.singleOrNull()?.getLambdaExpression() ?: return
                val body = lambda.bodyExpression ?: return
                if (seedsState(body.statements.lastOrNull())) return

                val function = ComposePsi.enclosingFunction(element) ?: return
                if (!ComposeDetector.isComposableFunction(function)) return

                val keys = ComposePsi.outerNamesReadIn(body, function, includeLocals = false)
                if (keys.isEmpty()) return

                holder.registerProblem(
                    element.calleeExpression ?: element,
                    "remember reads ${keys.joinToString { "'$it'" }} but has no keys, so it keeps the " +
                            "first value when ${if (keys.size == 1) "it changes" else "they change"}. " +
                            "Pass ${if (keys.size == 1) "it" else "them"} as keys: " +
                            "remember(${keys.joinToString()}) { ... }.",
                    AddRememberKeysQuickFix(keys),
                )
            }
        }
    }

    /** `mutableStateOf(initial)`, `derivedStateOf { }`, `Animatable(initial)`, possibly `.apply { }`-ed. */
    private fun seedsState(statement: KtExpression?): Boolean {
        val call = when (statement) {
            is KtCallExpression -> statement
            is KtQualifiedExpression -> statement.receiverExpression as? KtCallExpression
            else -> null
        } ?: return false
        val name = ComposePsi.calleeName(call) ?: return false
        return ComposeDetector.isStateCall(call) || name in STATE_SEEDS
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeRememberMissingKeysInspection"
    override fun isEnabledByDefault(): Boolean = true

    private companion object {
        val STATE_SEEDS = setOf(
            "derivedStateOf",
            "computedStateOf",
            "Animatable",
            "MutableTransitionState",
            "mutableIntStateOf",
            "mutableLongStateOf",
            "mutableFloatStateOf",
            "mutableDoubleStateOf",
        )
    }
}

/** `remember { ... }` → `remember(a, b) { ... }`. */
class AddRememberKeysQuickFix(private val keys: List<String>) : LocalQuickFix {

    override fun getName(): String = "Add keys: remember(${keys.joinToString()})"
    override fun getFamilyName(): String = "Add remember keys"

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val call = PsiTreeUtil.getParentOfType(descriptor.psiElement, KtCallExpression::class.java, false)
            ?: return
        val lambda = call.lambdaArguments.singleOrNull()?.getLambdaExpression() ?: return
        val typeArguments = call.typeArgumentList?.text.orEmpty()
        val replacement = KtPsiFactory(project)
            .createExpression("remember$typeArguments(${keys.joinToString()}) ${lambda.text}")
        call.replace(replacement)
    }
}
