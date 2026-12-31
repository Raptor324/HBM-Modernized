// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-License-Identifier: LGPL-3.0-only
//
// Port from NTM Next (com.hbm.util.DecodeException), commit 3f9a261a.

package com.hbm_m.radiation.ntmnext;

/** Error decoding saved radiation data of a chunk. */
final class DecodeException extends Exception {

    DecodeException(String message) {
        super(message);
    }
}
