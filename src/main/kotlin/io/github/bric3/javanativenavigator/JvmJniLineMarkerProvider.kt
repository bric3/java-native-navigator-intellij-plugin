/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProviderDescriptor
import com.intellij.codeInsight.daemon.NavigateAction
import com.intellij.codeInsight.daemon.impl.GutterTooltipHelper
import com.intellij.icons.AllIcons
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiModifier
import com.intellij.ui.awt.RelativePoint

class JvmJniLineMarkerProvider : LineMarkerProviderDescriptor() {
    override fun getName(): String = "JNI candidates"

    override fun getLineMarkerInfo(element: PsiElement): LineMarkerInfo<PsiElement>? = null

    override fun collectSlowLineMarkers(
        elements: List<PsiElement>,
        result: MutableCollection<in LineMarkerInfo<*>>,
    ) {
        for (element in elements) {
            val method = JniMethod.fromIdentifier(element) ?: continue
            if (!method.hasModifierProperty(PsiModifier.NATIVE)) continue

            val targets = JniNavigationResolver(method.project)
                .findNativeTargets(method)
                .targets
                .mapNotNull(JniTarget::navigationElement)
            if (targets.isNotEmpty()) result += marker(element, targets)
        }
    }

    private fun marker(element: PsiElement, targets: List<PsiElement>): LineMarkerInfo<PsiElement> {
        val marker = LineMarkerInfo(
            element,
            element.textRange,
            AllIcons.Gutter.ImplementedMethod,
            { tooltip(targets) },
            { event, identifier ->
                JniMethod.fromIdentifier(identifier)?.let { method ->
                    JniNavigationController.navigate(method, RelativePoint(event))
                }
            },
            GutterIconRenderer.Alignment.RIGHT,
            { "Navigate to JNI candidates" },
        )
        return NavigateAction.setNavigateAction(
            marker,
            "Navigate to JNI candidates",
            "GotoImplementation",
        )
    }

    private fun tooltip(targets: List<PsiElement>): String {
        val title = if (targets.size == 1) "Has JNI candidate in" else "Has JNI candidates in"
        return GutterTooltipHelper.getTooltipText(targets, title, true, "GotoImplementation")
    }
}
