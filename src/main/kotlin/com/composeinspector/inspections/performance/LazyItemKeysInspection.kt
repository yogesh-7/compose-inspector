package com.composeinspector.inspections.performance

import com.composeinspector.analysis.ComposePsi
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

/**
 * `items` / `itemsIndexed` in a lazy container need a stable `key` and a `contentType`.
 *
 * android/skills `jetpack-compose-performance`, lazy layouts §1. Applies only to virtualized
 * containers (`LazyColumn`, `LazyRow`, lazy grids); `Column`/`Row` loops are never flagged.
 * Also flags keys that change when the list changes: `hashCode()` or the item index.
 */
class LazyItemKeysInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtCallExpression) return
                if (!ComposePsi.isLazyItemBuilder(element, KEYED_BUILDERS)) return

                val named = element.valueArguments.associateBy { it.getArgumentName()?.asName?.asString() }
                val key = named["key"]
                val missing = buildList {
                    if (key == null) add("key")
                    if (named["contentType"] == null) add("contentType")
                }
                if (missing.isNotEmpty()) {
                    holder.registerProblem(
                        element.calleeExpression ?: element,
                        "Lazy ${ComposePsi.calleeName(element)} without ${missing.joinToString(" and ")}. " +
                                "A stable primitive key keeps item state across reorders, and contentType " +
                                "lets Compose reuse item compositions while scrolling.",
                    )
                }

                val keyLambda = key?.getArgumentExpression() as? KtLambdaExpression ?: return
                unstableKeyReason(keyLambda)?.let { reason ->
                    holder.registerProblem(
                        keyLambda,
                        "Lazy item key $reason changes when items are inserted, removed or reordered. " +
                                "Use a unique, deterministic id such as item.id.",
                    )
                }
            }
        }
    }

    private fun unstableKeyReason(keyLambda: KtLambdaExpression): String? {
        val body = keyLambda.bodyExpression?.text?.trim() ?: return null
        if (body.endsWith("hashCode()")) return "based on hashCode()"

        // itemsIndexed(key = { index, _ -> index })
        val parameters = keyLambda.valueParameters
        if (parameters.size == 2) {
            val indexName = parameters.first().name ?: return null
            val statement = keyLambda.bodyExpression?.statements?.singleOrNull()
            if (statement is KtNameReferenceExpression && statement.getReferencedName() == indexName) {
                return "based on the item index"
            }
        }
        return null
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeLazyItemKeysInspection"
    override fun isEnabledByDefault(): Boolean = true

    private companion object {
        val KEYED_BUILDERS = setOf("items", "itemsIndexed")
    }
}
