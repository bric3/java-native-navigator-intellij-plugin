/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

internal data class JniLookupResult(
    val targets: List<JniTarget>,
    val indexesUnavailable: Boolean,
) {
    companion object {
        fun unavailable() = JniLookupResult(emptyList(), true)
    }
}
