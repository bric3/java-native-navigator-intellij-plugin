/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CSourceIdentifiersTest {
    @Test
    fun `finds definitions and prototypes but not comments strings or longer names`() {
        val identifier = "Java_fixture_Native_run"
        val source = """
            // Java_fixture_Native_run
            const char *name = "Java_fixture_Native_run";
            void Java_fixture_Native_runner(void);
            void Java_fixture_Native_run(void);
            /* Java_fixture_Native_run */
            void Java_fixture_Native_run(void) {}
        """.trimIndent()

        assertEquals(
            listOf(
                source.indexOf(identifier, source.indexOf("void Java_fixture_Native_run(void);")),
                source.lastIndexOf(identifier),
            ),
            CSourceIdentifiers.find(source, identifier),
        )
    }
}
