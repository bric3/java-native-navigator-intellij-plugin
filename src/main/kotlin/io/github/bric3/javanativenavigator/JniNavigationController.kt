/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.ReadConstraint
import com.intellij.openapi.application.constrainedReadAction
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.psi.PsiMethod
import com.intellij.psi.SmartPointerManager
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.awt.RelativePoint
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.Insets
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.ListCellRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Service(Service.Level.PROJECT)
internal class JniNavigationController(
    private val project: Project,
    private val coroutineScope: CoroutineScope,
) {
    private fun navigate(method: PsiMethod, editor: Editor?, popupPosition: RelativePoint?) {
        val pointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(method)
        submit(editor, popupPosition) {
            pointer.element?.let { JniNavigationResolver(project).findNativeTargets(it) }
                ?: JniLookupResult(emptyList(), false)
        }
    }

    private fun navigate(nativeIdentifier: String, editor: Editor?, popupPosition: RelativePoint?) {
        submit(editor, popupPosition) {
            JniNavigationResolver(project).findJavaTargets(nativeIdentifier)
        }
    }

    private fun submit(
        editor: Editor?,
        popupPosition: RelativePoint?,
        lookup: () -> JniLookupResult,
    ) {
        coroutineScope.launch {
            val result = constrainedReadAction(
                ReadConstraint.inSmartMode(project),
                ReadConstraint.withDocumentsCommitted(project),
                action = lookup,
            )
            withContext(Dispatchers.EDT) {
                show(result, editor, popupPosition)
            }
        }
    }

    private fun show(result: JniLookupResult, editor: Editor?, popupPosition: RelativePoint?) {
        if (result.indexesUnavailable) {
            showMessage("JNI navigation is unavailable while indexes are updating", editor, popupPosition)
            return
        }
        val targets = result.targets.filter(JniTarget::isValid)
        when (targets.size) {
            0 -> showMessage("No JNI candidates found", editor, popupPosition)
            1 -> targets.first().navigate()
            else -> {
                val popup = JBPopupFactory.getInstance()
                    .createPopupChooserBuilder(targets)
                    .setTitle("JNI Candidates")
                    .setRenderer(targetRenderer())
                    .setItemChosenCallback(JniTarget::navigate)
                    .createPopup()
                show(popup, editor, popupPosition)
            }
        }
    }

    private fun showMessage(message: String, editor: Editor?, popupPosition: RelativePoint?) {
        show(JBPopupFactory.getInstance().createMessage(message), editor, popupPosition)
    }

    private fun show(popup: JBPopup, editor: Editor?, popupPosition: RelativePoint?) {
        when {
            editor != null -> popup.showInBestPositionFor(editor)
            popupPosition != null -> popup.show(popupPosition)
            else -> popup.showCenteredInCurrentWindow(project)
        }
    }

    companion object {
        fun navigate(method: PsiMethod, editor: Editor?) {
            method.project.service<JniNavigationController>().navigate(method, editor, null)
        }

        fun navigate(method: PsiMethod, popupPosition: RelativePoint) {
            method.project.service<JniNavigationController>().navigate(method, null, popupPosition)
        }

        fun navigate(project: Project, nativeIdentifier: String, editor: Editor?) {
            project.service<JniNavigationController>().navigate(nativeIdentifier, editor, null)
        }

        fun navigate(project: Project, nativeIdentifier: String, popupPosition: RelativePoint) {
            project.service<JniNavigationController>().navigate(nativeIdentifier, null, popupPosition)
        }

        fun targetRenderer(): ListCellRenderer<JniTarget> = JniTargetRenderer()
    }

    private class JniTargetRenderer : JPanel(BorderLayout(JBUI.scale(8), 0)), ListCellRenderer<JniTarget> {
        private val targetComponent = SimpleColoredComponent()
        private val originComponent = SimpleColoredComponent()

        init {
            isOpaque = true
            border = JBUI.Borders.empty(UIUtil.getListCellPadding())
            targetComponent.isOpaque = false
            targetComponent.ipad = Insets(0, 0, 0, 0)
            originComponent.isOpaque = false
            originComponent.ipad = Insets(0, 0, 0, 0)
            add(targetComponent, BorderLayout.WEST)
            add(originComponent, BorderLayout.CENTER)
        }

        override fun getPreferredSize(): Dimension = UIUtil.updateListRowHeight(super.getPreferredSize())

        override fun getListCellRendererComponent(
            list: JList<out JniTarget>,
            value: JniTarget,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean,
        ): Component {
            val foreground = if (isSelected) list.selectionForeground else list.foreground
            background = if (isSelected) list.selectionBackground else list.background

            targetComponent.clear()
            targetComponent.font = list.font
            targetComponent.icon = value.icon
            targetComponent.append(
                value.label,
                SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, foreground),
            )

            val origin = value.origin
            originComponent.clear()
            originComponent.font = list.font
            originComponent.isVisible = origin != null
            if (origin != null) {
                val originForeground = if (isSelected) foreground else UIUtil.getContextHelpForeground()
                originComponent.icon = origin.icon
                originComponent.append(
                    origin.label,
                    SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, originForeground),
                )
            }
            getAccessibleContext().accessibleName = if (origin == null) {
                value.label
            } else {
                "${value.label} ${origin.label}"
            }
            return this
        }
    }
}
