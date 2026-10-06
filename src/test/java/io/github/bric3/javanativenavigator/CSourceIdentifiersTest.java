/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import java.util.List;
import junit.framework.TestCase;

public final class CSourceIdentifiersTest extends TestCase {
  public void testFindsDefinitionsAndPrototypesButNotCommentsStringsOrLongerNames() {
    String identifier = "Java_fixture_Native_run";
    String source = """
        // Java_fixture_Native_run
        const char *name = "Java_fixture_Native_run";
        void Java_fixture_Native_runner(void);
        void Java_fixture_Native_run(void);
        /* Java_fixture_Native_run */
        void Java_fixture_Native_run(void) {}
        """;

    assertEquals(
        List.of(source.indexOf(identifier, source.indexOf("void Java_fixture_Native_run(void);")),
            source.lastIndexOf(identifier)),
        CSourceIdentifiers.find(source, identifier));
  }
}
