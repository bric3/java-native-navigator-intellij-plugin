/*
 * SPDX-License-Identifier: MPL-2.0
 */
package io.github.bric3.javanativenavigator

import com.intellij.psi.PsiElement
import com.intellij.psi.PsiIdentifier
import com.intellij.psi.PsiMethod
import org.jetbrains.uast.UMethod
import org.jetbrains.uast.getUParentForDeclarationLineMarkerElement
import org.jetbrains.uast.toUElementOfType

internal object JniMethod {
    fun fromDeclaration(element: PsiElement): PsiMethod? =
        element as? PsiMethod ?: element.toUElementOfType<UMethod>()?.javaPsi

    fun fromIdentifier(element: PsiElement): PsiMethod? =
        ((element as? PsiIdentifier)?.parent as? PsiMethod)
            ?: getUParentForDeclarationLineMarkerElement<UMethod>(element)?.javaPsi
}
