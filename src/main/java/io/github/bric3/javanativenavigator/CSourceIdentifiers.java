/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.openapi.progress.ProgressManager;
import java.util.ArrayList;
import java.util.List;

final class CSourceIdentifiers {
  private CSourceIdentifiers() {}

  // ponytail: this handles ordinary C/C++ comments and literals; use the Nova lexer if raw-string
  // false positives become observable in real projects.
  static List<Integer> find(CharSequence source, String identifier) {
    List<Integer> offsets = new ArrayList<>();
    State state = State.CODE;
    for (int i = 0; i < source.length(); i++) {
      ProgressManager.checkCanceled();
      char current = source.charAt(i);
      char next = i + 1 < source.length() ? source.charAt(i + 1) : '\0';
      switch (state) {
        case CODE -> {
          if (current == '/' && next == '/') {
            state = State.LINE_COMMENT;
            i++;
          } else if (current == '/' && next == '*') {
            state = State.BLOCK_COMMENT;
            i++;
          } else if (current == '"') {
            state = State.STRING;
          } else if (current == '\'') {
            state = State.CHARACTER;
          } else if (matchesIdentifier(source, identifier, i)) {
            offsets.add(i);
            i += identifier.length() - 1;
          }
        }
        case LINE_COMMENT -> {
          if (current == '\n') {
            state = State.CODE;
          }
        }
        case BLOCK_COMMENT -> {
          if (current == '*' && next == '/') {
            state = State.CODE;
            i++;
          }
        }
        case STRING -> {
          if (current == '\\') {
            i++;
          } else if (current == '"') {
            state = State.CODE;
          }
        }
        case CHARACTER -> {
          if (current == '\\') {
            i++;
          } else if (current == '\'') {
            state = State.CODE;
          }
        }
      }
    }
    return offsets;
  }

  private static boolean matchesIdentifier(CharSequence source, String identifier, int offset) {
    if (offset + identifier.length() > source.length()) {
      return false;
    }
    for (int i = 0; i < identifier.length(); i++) {
      if (source.charAt(offset + i) != identifier.charAt(i)) {
        return false;
      }
    }
    return (offset == 0 || !isIdentifierPart(source.charAt(offset - 1)))
        && (offset + identifier.length() == source.length()
            || !isIdentifierPart(source.charAt(offset + identifier.length())));
  }

  private static boolean isIdentifierPart(char character) {
    return character == '_' || Character.isLetterOrDigit(character);
  }

  private enum State {
    CODE,
    LINE_COMMENT,
    BLOCK_COMMENT,
    STRING,
    CHARACTER
  }
}
