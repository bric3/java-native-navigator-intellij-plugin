/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.codeInsight.daemon.NavigateAction;
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo;
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerProvider;
import com.intellij.codeInsight.daemon.impl.GutterTooltipHelper;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.editor.markup.GutterIconRenderer;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiElement;
import com.intellij.ui.awt.RelativePoint;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

public final class NativeJniLineMarkerProvider extends RelatedItemLineMarkerProvider {
  @Override
  public String getName() {
    return "JNI candidates";
  }

  @Override
  protected void collectNavigationMarkers(
      @NotNull PsiElement element,
      @NotNull Collection<? super RelatedItemLineMarkerInfo<?>> result) {
    if (element.getFirstChild() != null || !JniNames.isExportName(element.getText())) {
      return;
    }
    var marker = new RelatedItemLineMarkerInfo<>(
        element,
        element.getTextRange(),
        AllIcons.Gutter.ImplementingMethod,
        NativeJniLineMarkerProvider::tooltip,
        (event, identifier) -> JniNavigationController.navigate(
            identifier.getProject(), identifier.getText(), new RelativePoint(event)),
        GutterIconRenderer.Alignment.RIGHT,
        List::of);
    NavigateAction.setNavigateAction(
        marker, "Navigate to Java native declarations", "GotoSuperMethod");
    result.add(marker);
  }

  private static String tooltip(PsiElement identifier) {
    return tooltip(identifier.getProject(), identifier.getText());
  }

  static String tooltip(Project project, String identifier) {
    JniLookupResult result = new JniNavigationResolver(project).findJavaTargets(identifier);
    if (result.indexesUnavailable()) {
      return "JNI navigation is unavailable while indexes are updating";
    }
    List<PsiElement> targets = result.targets().stream()
        .map(JniTarget::navigationElement)
        .filter(Objects::nonNull)
        .toList();
    if (targets.isEmpty()) {
      return "No Java native declarations found";
    }
    String title = targets.size() == 1
        ? "Has Java native declaration in"
        : "Has Java native declarations in";
    return GutterTooltipHelper.getTooltipText(targets, title, true, "GotoSuperMethod");
  }
}
