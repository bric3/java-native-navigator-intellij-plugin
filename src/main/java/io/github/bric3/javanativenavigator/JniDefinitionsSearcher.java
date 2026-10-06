/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.project.IndexNotReadyException;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.search.searches.DefinitionsScopedSearch;
import com.intellij.util.Processor;
import com.intellij.util.QueryExecutor;
import org.jetbrains.annotations.NotNull;

public final class JniDefinitionsSearcher
    implements QueryExecutor<PsiElement, DefinitionsScopedSearch.SearchParameters> {
  @Override
  public boolean execute(
      @NotNull DefinitionsScopedSearch.SearchParameters parameters,
      @NotNull Processor<? super PsiElement> consumer) {
    return ReadAction.compute(() -> executeInReadAction(parameters, consumer));
  }

  private static boolean executeInReadAction(
      DefinitionsScopedSearch.SearchParameters parameters,
      Processor<? super PsiElement> consumer) {
    if (!(parameters.getElement() instanceof PsiMethod method)
        || !method.hasModifierProperty(PsiModifier.NATIVE)) {
      return true;
    }
    try {
      for (JniTarget target : new JniNavigationResolver(method.getProject())
          .findNativeTargets(method).targets()) {
        PsiElement element = target.navigationElement();
        if (element != null && !consumer.process(element)) {
          return false;
        }
      }
    } catch (IndexNotReadyException ignored) {
      // Go to Implementation will retry when indexes are ready.
    }
    return true;
  }
}
