/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import java.util.List;

record JniLookupResult(List<JniTarget> targets, boolean indexesUnavailable) {
  static JniLookupResult unavailable() {
    return new JniLookupResult(List.of(), true);
  }
}
