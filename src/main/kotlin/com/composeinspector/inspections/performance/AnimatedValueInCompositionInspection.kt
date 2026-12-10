package com.composeinspector.inspections.performance

import com.composeinspector.analysis.ComposeDetector
import com.composeinspector.analysis.ComposePsi
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty

/**
 * An animated value passed straight to a modifier is read in composition, so the composable
 * recomposes on every animation frame. Reading it in a lambda modifier defers it to layout or draw.
 *
 * android/skills `jetpack-compose-performance`: animation §1 A–C, state and stability §1.
 */
class AnimatedValueInCompositionInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtCallExpression) return
                val modifier = ComposePsi.calleeName(element) ?: return
                val advice = DEFERRED_FORM[modifier] ?: return
                if (!isModifierChainLink(element)) return
                if (element.valueArguments.any { it.getArgumentExpression() is KtLambdaExpression }) return
                if (element.lambdaArguments.isNotEmpty()) return
                if (!ComposeDetector.isInsideComposableBody(element)) return

                val function = ComposePsi.enclosingFunction(element) ?: return
                val animated = animatedLocals(function)
                if (animated.isEmpty()) return

                val read = element.valueArguments
                    .mapNotNull { it.getArgumentExpression() }
                    .flatMap { PsiTreeUtil.collectElementsOfType(it, KtNameReferenceExpression::class.java) }
                    .map { it.getReferencedName() }
                    .firstOrNull { it in animated }
                    ?: return

                holder.registerProblem(
                    element,
                    "Animated '$read' is read in composition by Modifier.$modifier(...), so this " +
                            "composable recomposes on every animation frame. $advice",
                )
            }
        }
    }

    private fun isModifierChainLink(call: KtCallExpression): Boolean {
        val parent = call.parent as? KtDotQualifiedExpression ?: return false
        return parent.selectorExpression == call
    }

    /** Local `val`s holding animation state: `animate*AsState`, `transition.animate*`, `Animatable`. */
    private fun animatedLocals(function: KtNamedFunction): Set<String> {
        return PsiTreeUtil.findChildrenOfType(function.bodyExpression, KtProperty::class.java)
            .filter { it.isLocal }
            .filter { property ->
                val source = property.delegateExpression ?: property.initializer ?: return@filter false
                val calls = PsiTreeUtil.collectElementsOfType(source, KtCallExpression::class.java)
                calls.any { call ->
                    val name = ComposePsi.calleeName(call) ?: return@any false
                    ANIMATION_CALL.matches(name) || name == "Animatable"
                }
            }
            .mapNotNull { it.name }
            .toSet()
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeAnimatedValueInCompositionInspection"
    override fun isEnabledByDefault(): Boolean = true

    private companion object {
        val ANIMATION_CALL = Regex("animate[A-Z]\\w*")

        private const val GRAPHICS_LAYER =
            "Set it inside Modifier.graphicsLayer { } so it is read in the draw phase."

        val DEFERRED_FORM = mapOf(
            "alpha" to GRAPHICS_LAYER,
            "scale" to GRAPHICS_LAYER,
            "rotate" to GRAPHICS_LAYER,
            "offset" to "Use the lambda form Modifier.offset { IntOffset(...) } so it is read in layout.",
            "absoluteOffset" to "Use the lambda form Modifier.absoluteOffset { IntOffset(...) } so it is read in layout.",
            "background" to "Draw it in Modifier.drawBehind { drawRect(...) } so it is read in the draw phase.",
            "size" to "Animate size with Modifier.layout { } or animateBounds so it is applied in layout.",
            "width" to "Animate size with Modifier.layout { } or animateBounds so it is applied in layout.",
            "height" to "Animate size with Modifier.layout { } or animateBounds so it is applied in layout.",
        )
    }
}
