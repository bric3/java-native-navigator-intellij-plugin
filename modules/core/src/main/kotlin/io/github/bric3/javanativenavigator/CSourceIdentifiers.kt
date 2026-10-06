/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.openapi.progress.ProgressManager

internal object CSourceIdentifiers {
    // ponytail: this handles ordinary C/C++ comments and literals; use the Nova lexer if raw-string
    // false positives become observable in real projects.
    fun find(source: CharSequence, identifier: String): List<Int> {
        val offsets = mutableListOf<Int>()
        var state = State.CODE
        var index = 0
        while (index < source.length) {
            ProgressManager.checkCanceled()
            val current = source[index]
            val next = source.getOrElse(index + 1) { '\u0000' }
            when (state) {
                State.CODE -> when {
                    current == '/' && next == '/' -> {
                        state = State.LINE_COMMENT
                        index++
                    }
                    current == '/' && next == '*' -> {
                        state = State.BLOCK_COMMENT
                        index++
                    }
                    current == '"' -> state = State.STRING
                    current == '\'' -> state = State.CHARACTER
                    matchesIdentifier(source, identifier, index) -> {
                        offsets += index
                        index += identifier.length - 1
                    }
                }
                State.LINE_COMMENT -> if (current == '\n') state = State.CODE
                State.BLOCK_COMMENT -> if (current == '*' && next == '/') {
                    state = State.CODE
                    index++
                }
                State.STRING -> if (current == '\\') {
                    index++
                } else if (current == '"') {
                    state = State.CODE
                }
                State.CHARACTER -> if (current == '\\') {
                    index++
                } else if (current == '\'') {
                    state = State.CODE
                }
            }
            index++
        }
        return offsets
    }

    private fun matchesIdentifier(source: CharSequence, identifier: String, offset: Int): Boolean {
        if (offset + identifier.length > source.length) return false
        for (index in identifier.indices) {
            if (source[offset + index] != identifier[index]) return false
        }
        return (offset == 0 || !isIdentifierPart(source[offset - 1])) &&
            (offset + identifier.length == source.length ||
                !isIdentifierPart(source[offset + identifier.length]))
    }

    private fun isIdentifierPart(character: Char): Boolean =
        character == '_' || character.isLetterOrDigit()

    private enum class State {
        CODE,
        LINE_COMMENT,
        BLOCK_COMMENT,
        STRING,
        CHARACTER,
    }
}
