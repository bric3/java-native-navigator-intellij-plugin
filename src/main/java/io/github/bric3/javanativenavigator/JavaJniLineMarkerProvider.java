/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.codeInsight.daemon.LineMarkerInfo;
import com.intellij.codeInsight.daemon.LineMarkerProviderDescriptor;
import com.intellij.codeInsight.daemon.NavigateAction;
import com.intellij.codeInsight.daemon.impl.GutterTooltipHelper;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.editor.markup.GutterIconRenderer;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiIdentifier;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifier;
import com.intellij.ui.awt.RelativePoint;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class JavaJniLineMarkerProvider extends LineMarkerProviderDescriptor {
  @Override
  public String getName() {
    return "JNI candidates";
  }

  @Override
  public @Nullable LineMarkerInfo<PsiElement> getLineMarkerInfo(@NotNull PsiElement element) {
    return null;
  }

  @Override
  public void collectSlowLineMarkers(
      @NotNull List<? extends PsiElement> elements,
      @NotNull Collection<? super LineMarkerInfo<?>> result) {
    for (PsiElement element : elements) {
      if (!(element instanceof PsiIdentifier)
          || !(element.getParent() instanceof PsiMethod method)
          || !method.hasModifierProperty(PsiModifier.NATIVE)) {
        continue;
      }
      List<PsiElement> targets = new JniNavigationResolver(method.getProject())
          .findNativeTargets(method)
          .targets()
          .stream()
          .map(JniTarget::navigationElement)
          .filter(Objects::nonNull)
          .toList();
      if (!targets.isEmpty()) {
        result.add(marker(element, targets));
      }
    }
  }

  private static LineMarkerInfo<PsiElement> marker(
      PsiElement element,
      List<PsiElement> targets) {
    var marker = new LineMarkerInfo<>(
        element,
        element.getTextRange(),
        AllIcons.Gutter.ImplementedMethod,
        ignored -> tooltip(targets),
        (event, identifier) -> {
          if (identifier.getParent() instanceof PsiMethod currentMethod) {
            JniNavigationController.navigate(currentMethod, new RelativePoint(event));
          }
        },
        GutterIconRenderer.Alignment.RIGHT);
    return NavigateAction.setNavigateAction(
        marker, "Navigate to JNI candidates", "GotoImplementation");
  }

  private static String tooltip(List<PsiElement> targets) {
    String title = targets.size() == 1 ? "Has JNI candidate in" : "Has JNI candidates in";
    return GutterTooltipHelper.getTooltipText(targets, title, true, "GotoImplementation");
  }
}
