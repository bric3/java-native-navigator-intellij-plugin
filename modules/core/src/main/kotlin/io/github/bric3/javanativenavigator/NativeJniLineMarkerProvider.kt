/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.codeInsight.daemon.NavigateAction
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider
import com.intellij.codeInsight.daemon.impl.GutterTooltipHelper
import com.intellij.icons.AllIcons
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.ui.awt.RelativePoint

class NativeJniLineMarkerProvider : RelatedItemLineMarkerProvider() {
    override fun getName(): String = "JNI candidates"

    override fun collectNavigationMarkers(
        element: PsiElement,
        result: MutableCollection<in RelatedItemLineMarkerInfo<*>>,
    ) {
        if (element.firstChild != null || !JniNames.isExportName(element.text)) return
        val marker = RelatedItemLineMarkerInfo(
            element,
            element.textRange,
            AllIcons.Gutter.ImplementingMethod,
            ::tooltip,
            { event, identifier ->
                JniNavigationController.navigate(
                    identifier.project,
                    identifier.text,
                    RelativePoint(event),
                )
            },
            GutterIconRenderer.Alignment.RIGHT,
            { emptyList() },
        )
        NavigateAction.setNavigateAction(
            marker,
            "Navigate to JVM native declarations",
            "GotoSuperMethod",
        )
        result += marker
    }

    private fun tooltip(identifier: PsiElement): String = tooltip(identifier.project, identifier.text)

    companion object {
        fun tooltip(project: Project, identifier: String): String {
            val result = JniNavigationResolver(project).findJavaTargets(identifier)
            if (result.indexesUnavailable) {
                return "JNI navigation is unavailable while indexes are updating"
            }
            val targets = result.targets.mapNotNull(JniTarget::navigationElement)
            if (targets.isEmpty()) return "No JVM native declarations found"
            val title = if (targets.size == 1) {
                "Has JVM native declaration in"
            } else {
                "Has JVM native declarations in"
            }
            return GutterTooltipHelper.getTooltipText(targets, title, true, "GotoSuperMethod")
        }
    }
}
