/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.psi.PsiArrayType
import com.intellij.psi.PsiClassType
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiType
import com.intellij.psi.util.ClassUtil
import com.intellij.psi.util.TypeConversionUtil

internal object JniNames {
    private const val PREFIX = "Java_"

    fun forMethod(method: PsiMethod): List<String> {
        val binaryClassName = method.containingClass?.let(ClassUtil::getJVMClassName)
            ?: return emptyList()
        val shortName = "$PREFIX${encode(binaryClassName)}_${encode(method.name)}"
        val parameterDescriptor = buildString {
            method.parameterList.parameters.forEach { parameter ->
                append(descriptor(TypeConversionUtil.erasure(parameter.type)))
            }
        }
        return listOf(shortName, "${shortName}__${encode(parameterDescriptor)}")
    }

    fun headerFileName(method: PsiMethod): String? =
        method.containingClass
            ?.let(ClassUtil::getJVMClassName)
            ?.replace('.', '_')
            ?.replace('$', '_')
            ?.plus(".h")

    fun isExportName(name: String): Boolean = decode(name) != null

    fun decode(name: String): DecodedName? {
        if (!name.startsWith(PREFIX)) return null

        val body = name.substring(PREFIX.length)
        val descriptorDelimiter = body.indexOf("__")
        val ownerAndMethod = if (descriptorDelimiter < 0) body else body.substring(0, descriptorDelimiter)
        val methodDelimiter = lastSeparator(ownerAndMethod)
        if (methodDelimiter <= 0 || methodDelimiter == ownerAndMethod.lastIndex) return null

        val owner = decode(ownerAndMethod.substring(0, methodDelimiter), '.')
        val method = decode(ownerAndMethod.substring(methodDelimiter + 1), '\u0000')
        val parameters = if (descriptorDelimiter < 0) {
            null
        } else {
            decode(body.substring(descriptorDelimiter + 2), '/') ?: return null
        }
        return if (owner == null || !isBinaryClassName(owner) || method == null || !isJavaIdentifier(method)) {
            null
        } else {
            DecodedName(owner, method, parameters)
        }
    }

    fun encode(value: CharSequence): String = buildString(value.length) {
        value.forEach { character ->
            if (character.isAsciiAlphanumeric()) {
                append(character)
            } else {
                when (character) {
                    '/', '.' -> append('_')
                    '_' -> append("_1")
                    ';' -> append("_2")
                    '[' -> append("_3")
                    else -> append("_0").append("%04x".format(character.code))
                }
            }
        }
    }

    private fun lastSeparator(encoded: String): Int {
        var separator = -1
        var index = 0
        while (index < encoded.length) {
            if (encoded[index] == '_') {
                val escapeLength = escapeLength(encoded, index)
                if (escapeLength == 0) {
                    separator = index
                } else {
                    index += escapeLength - 1
                }
            }
            index++
        }
        return separator
    }

    private fun decode(encoded: String, separatorReplacement: Char): String? = buildString(encoded.length) {
        var index = 0
        while (index < encoded.length) {
            val character = encoded[index]
            if (character != '_') {
                if (!character.isAsciiAlphanumeric()) return null
                append(character)
                index++
                continue
            }

            val escapeLength = escapeLength(encoded, index)
            if (escapeLength == 0) {
                if (separatorReplacement == '\u0000') return null
                append(separatorReplacement)
                index++
                continue
            }

            when (val escape = encoded[index + 1]) {
                '1' -> append('_')
                '2' -> append(';')
                '3' -> append('[')
                '0' -> append(Integer.parseInt(encoded, index + 2, index + 6, 16).toChar())
                else -> error("Unexpected JNI escape: $escape")
            }
            index += escapeLength
        }
    }

    private fun escapeLength(value: String, underscore: Int): Int {
        if (underscore + 1 >= value.length) return 0
        return when (value[underscore + 1]) {
            in '1'..'3' -> 2
            '0' -> if (underscore + 6 <= value.length &&
                (underscore + 2 until underscore + 6).all { value[it].digitToIntOrNull(16) != null }
            ) 6 else 0
            else -> 0
        }
    }

    private fun Char.isAsciiAlphanumeric(): Boolean =
        this in 'A'..'Z' || this in 'a'..'z' || this in '0'..'9'

    private fun descriptor(type: PsiType): String = when (type) {
        is PsiArrayType -> "[${descriptor(type.componentType)}"
        else -> when (type.canonicalText) {
            "boolean" -> "Z"
            "byte" -> "B"
            "char" -> "C"
            "short" -> "S"
            "int" -> "I"
            "long" -> "J"
            "float" -> "F"
            "double" -> "D"
            "void" -> "V"
            else -> {
                val className = (type as? PsiClassType)?.resolve()?.let(ClassUtil::getJVMClassName)
                    ?: type.canonicalText
                "L${className.replace('.', '/')};"
            }
        }
    }

    private fun isBinaryClassName(name: String): Boolean =
        name.isNotEmpty() && name.split('.').all(::isJavaIdentifier)

    private fun isJavaIdentifier(value: String): Boolean =
        value.isNotEmpty() && value.first().isJavaIdentifierStart() &&
            value.drop(1).all(Char::isJavaIdentifierPart)

    data class DecodedName(
        val binaryClassName: String,
        val methodName: String,
        val parameterDescriptor: String?,
    )
}
