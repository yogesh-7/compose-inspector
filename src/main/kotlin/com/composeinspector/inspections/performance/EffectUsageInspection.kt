package com.composeinspector.inspections.performance

import com.composeinspector.analysis.ComposeDetector
import com.composeinspector.analysis.ComposePsi
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

/**
 * Effect misuse from android/skills `jetpack-compose-performance`, effects and threading:
 * - §2.8: several `LaunchedEffect`s with the same key in one block → one effect with `launch { }`s.
 * - §2.2: `DisposableEffect` with an empty `onDispose { }` → `SideEffect`.
 * - §2.7: `Handler.postDelayed`, `Timer`, `TimerTask` in a composable → `LaunchedEffect` + `delay()`.
 */
class EffectUsageInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtCallExpression) return
                when (ComposePsi.calleeName(element)) {
                    "LaunchedEffect" -> checkRepeatedLaunchedEffect(element, holder)
                    "DisposableEffect" -> checkEmptyOnDispose(element, holder)
                    "postDelayed", "Timer", "TimerTask", "schedule" -> checkLegacyTimer(element, holder)
                }
            }
        }
    }

    private fun checkRepeatedLaunchedEffect(call: KtCallExpression, holder: ProblemsHolder) {
        val block = call.parent as? KtBlockExpression ?: return
        val keys = keyText(call) ?: return
        val earlier = block.statements
            .takeWhile { it !== call }
            .filterIsInstance<KtCallExpression>()
            .any { ComposePsi.calleeName(it) == "LaunchedEffect" && keyText(it) == keys }
        if (!earlier) return

        holder.registerProblem(
            call.calleeExpression ?: call,
            "Another LaunchedEffect($keys) runs in this block. Combine them into one LaunchedEffect " +
                    "with a launch { } per task to save an effect node and coroutine launcher.",
        )
    }

    private fun keyText(call: KtCallExpression): String? =
        call.valueArgumentList?.arguments?.joinToString { it.text.trim() }

    private fun checkEmptyOnDispose(call: KtCallExpression, holder: ProblemsHolder) {
        val lambda = call.lambdaArguments.singleOrNull()?.getLambdaExpression() ?: return
        val onDispose = lambda.bodyExpression?.statements?.lastOrNull() as? KtCallExpression ?: return
        if (ComposePsi.calleeName(onDispose) != "onDispose") return
        val disposeBody = onDispose.lambdaArguments.singleOrNull()?.getLambdaExpression()?.bodyExpression
        if (disposeBody != null && disposeBody.statements.isNotEmpty()) return

        holder.registerProblem(
            call.calleeExpression ?: call,
            "DisposableEffect with an empty onDispose { } has nothing to clean up. Use SideEffect " +
                    "for work that runs after each successful composition.",
        )
    }

    private fun checkLegacyTimer(call: KtCallExpression, holder: ProblemsHolder) {
        if (!ComposeDetector.isInsideComposableBody(call)) return
        val name = ComposePsi.calleeName(call)
        // `schedule` only counts on a Timer: timer.schedule(task, delay)
        if (name == "schedule") {
            val receiver = (call.parent as? KtDotQualifiedExpression)
                ?.receiverExpression?.text ?: return
            if (!receiver.contains("Timer", ignoreCase = true)) return
        }
        if (PsiTreeUtil.getParentOfType(call, KtCallExpression::class.java)
                ?.let { ComposePsi.calleeName(it) == "LaunchedEffect" } == true
        ) return

        holder.registerProblem(
            call.calleeExpression ?: call,
            "'$name' in a composable runs outside the composition lifecycle and can leak. Use " +
                    "LaunchedEffect with delay(), which is cancelled when the composable leaves.",
        )
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeEffectUsageInspection"
    override fun isEnabledByDefault(): Boolean = true
}
