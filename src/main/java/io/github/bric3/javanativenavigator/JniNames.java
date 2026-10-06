/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.psi.PsiArrayType;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiClassType;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiParameter;
import com.intellij.psi.PsiType;
import com.intellij.psi.util.ClassUtil;
import com.intellij.psi.util.TypeConversionUtil;
import java.util.List;
import org.jetbrains.annotations.Nullable;

final class JniNames {
  private static final String PREFIX = "Java_";

  private JniNames() {}

  static List<String> forMethod(PsiMethod method) {
    PsiClass declaringClass = method.getContainingClass();
    String binaryClassName = declaringClass == null ? null : ClassUtil.getJVMClassName(declaringClass);
    if (binaryClassName == null) {
      return List.of();
    }

    String shortName = PREFIX + encode(binaryClassName) + '_' + encode(method.getName());
    StringBuilder parameterDescriptor = new StringBuilder();
    for (PsiParameter parameter : method.getParameterList().getParameters()) {
      parameterDescriptor.append(descriptor(TypeConversionUtil.erasure(parameter.getType())));
    }
    return List.of(shortName, shortName + "__" + encode(parameterDescriptor));
  }

  static @Nullable String headerFileName(PsiMethod method) {
    PsiClass declaringClass = method.getContainingClass();
    String binaryClassName = declaringClass == null ? null : ClassUtil.getJVMClassName(declaringClass);
    return binaryClassName == null
        ? null
        : binaryClassName.replace('.', '_').replace('$', '_') + ".h";
  }

  static boolean isExportName(String name) {
    return decode(name) != null;
  }

  static @Nullable DecodedName decode(String name) {
    if (!name.startsWith(PREFIX)) {
      return null;
    }

    String body = name.substring(PREFIX.length());
    int descriptorDelimiter = body.indexOf("__");
    String ownerAndMethod = descriptorDelimiter < 0 ? body : body.substring(0, descriptorDelimiter);
    int methodDelimiter = lastSeparator(ownerAndMethod);
    if (methodDelimiter <= 0 || methodDelimiter == ownerAndMethod.length() - 1) {
      return null;
    }

    String owner = decode(ownerAndMethod.substring(0, methodDelimiter), '.');
    String method = decode(ownerAndMethod.substring(methodDelimiter + 1), '\0');
    String parameters = descriptorDelimiter < 0
        ? null
        : decode(body.substring(descriptorDelimiter + 2), '/');
    return owner == null || !isBinaryClassName(owner)
            || method == null || !isJavaIdentifier(method)
            || parameters == null && descriptorDelimiter >= 0
        ? null
        : new DecodedName(owner, method, parameters);
  }

  static String encode(CharSequence value) {
    StringBuilder encoded = new StringBuilder(value.length());
    for (int i = 0; i < value.length(); i++) {
      char character = value.charAt(i);
      if (isAsciiAlphanumeric(character)) {
        encoded.append(character);
      } else {
        switch (character) {
          case '/', '.' -> encoded.append('_');
          case '_' -> encoded.append("_1");
          case ';' -> encoded.append("_2");
          case '[' -> encoded.append("_3");
          default -> encoded.append("_0").append(String.format("%04x", (int) character));
        }
      }
    }
    return encoded.toString();
  }

  private static int lastSeparator(String encoded) {
    int separator = -1;
    for (int i = 0; i < encoded.length(); i++) {
      if (encoded.charAt(i) != '_') {
        continue;
      }
      int escapeLength = escapeLength(encoded, i);
      if (escapeLength == 0) {
        separator = i;
      } else {
        i += escapeLength - 1;
      }
    }
    return separator;
  }

  private static @Nullable String decode(String encoded, char separatorReplacement) {
    StringBuilder decoded = new StringBuilder(encoded.length());
    for (int i = 0; i < encoded.length(); i++) {
      char character = encoded.charAt(i);
      if (character != '_') {
        if (!isAsciiAlphanumeric(character)) {
          return null;
        }
        decoded.append(character);
        continue;
      }

      int escapeLength = escapeLength(encoded, i);
      if (escapeLength == 0) {
        if (separatorReplacement == '\0') {
          return null;
        }
        decoded.append(separatorReplacement);
        continue;
      }

      char escape = encoded.charAt(i + 1);
      switch (escape) {
        case '1' -> decoded.append('_');
        case '2' -> decoded.append(';');
        case '3' -> decoded.append('[');
        case '0' -> decoded.append((char) Integer.parseInt(encoded, i + 2, i + 6, 16));
        default -> throw new AssertionError(escape);
      }
      i += escapeLength - 1;
    }
    return decoded.toString();
  }

  private static int escapeLength(String value, int underscore) {
    if (underscore + 1 >= value.length()) {
      return 0;
    }
    char kind = value.charAt(underscore + 1);
    if (kind >= '1' && kind <= '3') {
      return 2;
    }
    if (kind != '0' || underscore + 6 > value.length()) {
      return 0;
    }
    for (int i = underscore + 2; i < underscore + 6; i++) {
      if (Character.digit(value.charAt(i), 16) < 0) {
        return 0;
      }
    }
    return 6;
  }

  private static boolean isAsciiAlphanumeric(char character) {
    return character >= 'A' && character <= 'Z'
        || character >= 'a' && character <= 'z'
        || character >= '0' && character <= '9';
  }

  private static String descriptor(PsiType type) {
    if (type instanceof PsiArrayType arrayType) {
      return '[' + descriptor(arrayType.getComponentType());
    }
    return switch (type.getCanonicalText()) {
      case "boolean" -> "Z";
      case "byte" -> "B";
      case "char" -> "C";
      case "short" -> "S";
      case "int" -> "I";
      case "long" -> "J";
      case "float" -> "F";
      case "double" -> "D";
      case "void" -> "V";
      default -> {
        PsiClass resolved = type instanceof PsiClassType classType ? classType.resolve() : null;
        String className = resolved == null ? type.getCanonicalText() : ClassUtil.getJVMClassName(resolved);
        yield "L" + className.replace('.', '/') + ";";
      }
    };
  }

  private static boolean isBinaryClassName(String name) {
    if (name.isEmpty()) {
      return false;
    }
    for (String part : name.split("\\.", -1)) {
      if (!isJavaIdentifier(part)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isJavaIdentifier(String value) {
    if (value.isEmpty() || !Character.isJavaIdentifierStart(value.charAt(0))) {
      return false;
    }
    for (int i = 1; i < value.length(); i++) {
      if (!Character.isJavaIdentifierPart(value.charAt(i))) {
        return false;
      }
    }
    return true;
  }

  record DecodedName(String binaryClassName, String methodName, @Nullable String parameterDescriptor) {}
}
