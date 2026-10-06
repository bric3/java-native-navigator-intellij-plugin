/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.popup.JBPopup;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.SmartPointerManager;
import com.intellij.ui.SimpleColoredComponent;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.awt.RelativePoint;
import com.intellij.util.concurrency.AppExecutorUtil;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.UIUtil;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import java.util.List;
import java.util.concurrent.Callable;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import org.jetbrains.annotations.Nullable;

final class JniNavigationController {
  private JniNavigationController() {}

  static void navigate(PsiMethod method, @Nullable Editor editor) {
    navigate(method, editor, null);
  }

  static void navigate(PsiMethod method, RelativePoint popupPosition) {
    navigate(method, null, popupPosition);
  }

  private static void navigate(
      PsiMethod method,
      @Nullable Editor editor,
      @Nullable RelativePoint popupPosition) {
    Project project = method.getProject();
    var pointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(method);
    submit(project, editor, popupPosition, () -> {
      PsiMethod current = pointer.getElement();
      return current == null
          ? new JniLookupResult(List.of(), false)
          : new JniNavigationResolver(project).findNativeTargets(current);
    });
  }

  static void navigate(Project project, String nativeIdentifier, @Nullable Editor editor) {
    submit(project, editor, null,
        () -> new JniNavigationResolver(project).findJavaTargets(nativeIdentifier));
  }

  static void navigate(Project project, String nativeIdentifier, RelativePoint popupPosition) {
    submit(project, null, popupPosition,
        () -> new JniNavigationResolver(project).findJavaTargets(nativeIdentifier));
  }

  private static void submit(
      Project project,
      @Nullable Editor editor,
      @Nullable RelativePoint popupPosition,
      Callable<JniLookupResult> lookup) {
    ReadAction.nonBlocking(lookup)
        .inSmartMode(project)
        .withDocumentsCommitted(project)
        .expireWith(project)
        .finishOnUiThread(
            ModalityState.defaultModalityState(),
            result -> show(project, result, editor, popupPosition))
        .submit(AppExecutorUtil.getAppExecutorService());
  }

  private static void show(
      Project project,
      JniLookupResult result,
      @Nullable Editor editor,
      @Nullable RelativePoint popupPosition) {
    if (result.indexesUnavailable()) {
      showMessage(
          project,
          "JNI navigation is unavailable while indexes are updating",
          editor,
          popupPosition);
      return;
    }
    List<JniTarget> targets = result.targets().stream().filter(JniTarget::isValid).toList();
    if (targets.isEmpty()) {
      showMessage(project, "No JNI candidates found", editor, popupPosition);
    } else if (targets.size() == 1) {
      targets.getFirst().navigate();
    } else {
      JBPopup popup = JBPopupFactory.getInstance()
          .createPopupChooserBuilder(targets)
          .setTitle("JNI Candidates")
          .setRenderer(targetRenderer())
          .setItemChosenCallback(JniTarget::navigate)
          .createPopup();
      show(project, popup, editor, popupPosition);
    }
  }

  static ListCellRenderer<JniTarget> targetRenderer() {
    return new JniTargetRenderer();
  }

  private static final class JniTargetRenderer extends JPanel
      implements ListCellRenderer<JniTarget> {
    private final SimpleColoredComponent target = new SimpleColoredComponent();
    private final SimpleColoredComponent origin = new SimpleColoredComponent();

    private JniTargetRenderer() {
      super(new BorderLayout(JBUI.scale(8), 0));
      setOpaque(true);
      setBorder(JBUI.Borders.empty(UIUtil.getListCellPadding()));
      target.setOpaque(false);
      target.setIpad(new Insets(0, 0, 0, 0));
      origin.setOpaque(false);
      origin.setIpad(new Insets(0, 0, 0, 0));
      add(target, BorderLayout.WEST);
      add(origin, BorderLayout.CENTER);
    }

    @Override
    public Dimension getPreferredSize() {
      return UIUtil.updateListRowHeight(super.getPreferredSize());
    }

    @Override
    public Component getListCellRendererComponent(
        JList<? extends JniTarget> list,
        JniTarget value,
        int index,
        boolean selected,
        boolean hasFocus) {
      Color foreground = selected ? list.getSelectionForeground() : list.getForeground();
      setBackground(selected ? list.getSelectionBackground() : list.getBackground());

      target.clear();
      target.setFont(list.getFont());
      target.setIcon(value.icon());
      target.append(
          value.label(),
          new SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, foreground));

      JniTarget.Origin valueOrigin = value.origin();
      origin.clear();
      origin.setFont(list.getFont());
      origin.setVisible(valueOrigin != null);
      if (valueOrigin != null) {
        Color originForeground = selected ? foreground : UIUtil.getContextHelpForeground();
        origin.setIcon(valueOrigin.icon());
        origin.append(
            valueOrigin.label(),
            new SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, originForeground));
      }
      getAccessibleContext().setAccessibleName(
          valueOrigin == null ? value.label() : value.label() + " " + valueOrigin.label());
      return this;
    }
  }

  private static void showMessage(
      Project project,
      String message,
      @Nullable Editor editor,
      @Nullable RelativePoint popupPosition) {
    show(project, JBPopupFactory.getInstance().createMessage(message), editor, popupPosition);
  }

  private static void show(
      Project project,
      JBPopup popup,
      @Nullable Editor editor,
      @Nullable RelativePoint popupPosition) {
    if (editor != null) {
      popup.showInBestPositionFor(editor);
    } else if (popupPosition != null) {
      popup.show(popupPosition);
    } else {
      popup.showCenteredInCurrentWindow(project);
    }
  }
}
