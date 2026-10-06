/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.IndexNotReadyException
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiModifier
import com.intellij.psi.search.searches.DefinitionsScopedSearch
import com.intellij.util.Processor
import com.intellij.util.QueryExecutor

class JniDefinitionsSearcher : QueryExecutor<PsiElement, DefinitionsScopedSearch.SearchParameters> {
    override fun execute(
        parameters: DefinitionsScopedSearch.SearchParameters,
        consumer: Processor<in PsiElement>,
    ): Boolean = ReadAction.nonBlocking<Boolean> {
        executeInReadAction(parameters, consumer)
    }.executeSynchronously()

    private fun executeInReadAction(
        parameters: DefinitionsScopedSearch.SearchParameters,
        consumer: Processor<in PsiElement>,
    ): Boolean {
        val method = JniMethod.fromDeclaration(parameters.element) ?: return true
        if (!method.hasModifierProperty(PsiModifier.NATIVE)) return true
        try {
            for (target in JniNavigationResolver(method.project).findNativeTargets(method).targets) {
                val element = target.navigationElement()
                if (element != null && !consumer.process(element)) return false
            }
        } catch (_: IndexNotReadyException) {
            // Go to Implementation will retry when indexes are ready.
        }
        return true
    }
}
