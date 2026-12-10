package com.composeinspector.inspections.stability

import com.composeinspector.analysis.ComposeDetector
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtFunctionType
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtValueArgument

/**
 * Detects callback lambdas that read mutable state and are passed to composable functions.
 *
 * Only plain callbacks (`onClick`, `onValueChange`, `onDismiss`, ...) are checked. These lambdas
 * are skipped:
 * - Lambdas passed to a parameter of an `inline` function (`Column`, `Row`, `Box`, ...), unless the
 *   parameter is `noinline` or `crossinline`: the body is copied into the caller, so no lambda
 *   object exists at runtime.
 * - Lambdas passed to a `@Composable` function-type parameter (content blocks): the Compose
 *   compiler already remembers them, and reading state inside them is how that UI updates.
 */
class UnstableLambdaInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtCallExpression) return
                if (!ComposeDetector.isInsideComposableBody(element)) return

                val calleeName = element.calleeExpression?.text ?: return
                if (calleeName.isEmpty() || !calleeName[0].isUpperCase()) return

                val callee = resolveCallee(element)
                // Resolved to something that isn't a composable function (a class constructor,
                // a plain function): not this rule's concern.
                if (callee != null && !ComposeDetector.isComposableFunction(callee)) return

                for (arg in element.valueArguments) {
                    val argExpr = arg.getArgumentExpression() as? KtLambdaExpression ?: continue
                    if (!isCallbackArgument(arg, element, callee)) continue

                    val lambdaText = argExpr.bodyExpression?.text ?: continue
                    if (lambdaText.contains(".value") || lambdaText.contains("mutableState")) {
                        holder.registerProblem(
                            argExpr,
                            "Lambda capturing mutable state passed to $calleeName may cause " +
                                    "unnecessary recompositions. Consider using remember or " +
                                    "rememberUpdatedState for stable references.",
                        )
                    }
                }
            }
        }
    }

    /**
     * True when [arg] is a non-composable callback that exists as a lambda object at runtime.
     *
     * With an unresolved callee (missing dependency, broken index) only named arguments that look
     * like callbacks (`onSomething = { }`) are checked, so content blocks are never flagged.
     */
    private fun isCallbackArgument(
        arg: KtValueArgument,
        call: KtCallExpression,
        callee: KtNamedFunction?,
    ): Boolean {
        if (callee == null) {
            val name = arg.getArgumentName()?.asName?.asString() ?: return false
            return CALLBACK_NAME.matches(name)
        }
        val parameter = parameterFor(arg, call, callee) ?: return false
        if (isInlinedParameter(callee, parameter)) return false
        if (isComposableFunctionType(parameter)) return false
        return true
    }

    private fun resolveCallee(call: KtCallExpression): KtNamedFunction? {
        val callee = call.calleeExpression ?: return null
        return callee.references.firstNotNullOfOrNull { it.resolve() as? KtNamedFunction }
    }

    /** Maps an argument to the parameter it binds to: by name, trailing lambda, then position. */
    private fun parameterFor(
        arg: KtValueArgument,
        call: KtCallExpression,
        callee: KtNamedFunction,
    ): KtParameter? {
        val parameters = callee.valueParameters
        arg.getArgumentName()?.asName?.asString()?.let { name ->
            return parameters.firstOrNull { it.name == name }
        }
        if (arg is KtLambdaArgument) return parameters.lastOrNull()

        val index = call.valueArgumentList?.arguments?.indexOf(arg) ?: return null
        if (index < 0) return null
        // After a vararg, positions no longer line up with parameters.
        if (parameters.take(index).any { it.isVarArg }) return null
        return parameters.getOrNull(index)
    }

    /** A lambda passed here is copied into the caller: no lambda object, nothing to keep stable. */
    private fun isInlinedParameter(callee: KtNamedFunction, parameter: KtParameter): Boolean {
        if (!callee.hasModifier(KtTokens.INLINE_KEYWORD)) return false
        if (parameter.hasModifier(KtTokens.NOINLINE_KEYWORD)) return false
        if (parameter.hasModifier(KtTokens.CROSSINLINE_KEYWORD)) return false
        // Only non-null function types are inlined; `(() -> Unit)?` or `Any` stay objects.
        return parameter.typeReference?.typeElement is KtFunctionType
    }

    /** Content blocks such as `content: @Composable () -> Unit`. */
    private fun isComposableFunctionType(parameter: KtParameter): Boolean {
        val typeReference = parameter.typeReference ?: return false
        return typeReference.annotationEntries.any { it.shortName?.asString() == "Composable" }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeUnstableLambdaInspection"
    override fun isEnabledByDefault(): Boolean = true

    private companion object {
        val CALLBACK_NAME = Regex("on[A-Z].*")
    }
}
