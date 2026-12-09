/*
 * SPDX-License-Identifier: MPL-2.0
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
