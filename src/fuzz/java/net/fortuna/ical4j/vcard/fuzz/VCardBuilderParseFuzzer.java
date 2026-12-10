/**
 * Copyright (c) 2026, Ben Fortuna
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 *  o Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *
 *  o Redistributions in binary form must reproduce the above copyright
 * notice, this list of conditions and the following disclaimer in the
 * documentation and/or other materials provided with the distribution.
 *
 *  o Neither the name of Ben Fortuna nor the names of any other contributors
 * may be used to endorse or promote products derived from this software
 * without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR
 * CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
 * EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
 * PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
 * PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF
 * LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING
 * NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package net.fortuna.ical4j.vcard.fuzz;

import net.fortuna.ical4j.data.ParserException;
import net.fortuna.ical4j.vcard.VCard;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * VCardBuilder#build on raw bytes. Byte 0 is the selector: bit 0 set chooses the relaxed compatibility hints, clear
 * the strict ones; the other bits are ignored. The rest of the input is the vCard text (decoded as UTF-8).
 * <p>
 * build returns or throws ParserException / IOException; any other throwable is a finding. toString() of an accepted
 * VCard never throws. A NullPointerException or ClassCastException wrapped as the cause of a ParserException is
 * reported too, as {@link WrappedRuntimeDefect} (low severity: a factory relying on a catch-all).
 */
public class VCardBuilderParseFuzzer {

    /** The low-severity signature: a programming error a catch-all turned into a ParserException. */
    public static class WrappedRuntimeDefect extends RuntimeException {
        WrappedRuntimeDefect(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static void fuzzerInitialize() {
        VCards.hints(false);
    }

    public static void fuzzerTestOneInput(byte[] input) {
        if (input.length < 1) {
            return;
        }
        VCards.hints((input[0] & 1) != 0);

        VCard card;
        try {
            card = VCards.builder(new ByteArrayInputStream(input, 1, input.length - 1)).build();
        } catch (ParserException e) {
            Throwable cause = e.getCause();
            if (cause instanceof NullPointerException || cause instanceof ClassCastException) {
                throw new WrappedRuntimeDefect("ParserException wrapping " + cause.getClass().getName()
                        + " (low severity): " + e.getMessage(), cause);
            }
            VCards.debug("rejected", e.getMessage());
            return;
        } catch (IOException e) {
            return;
        }
        if (card != null) {
            VCards.debug("parsed", card);
            card.toString();
        }
    }
}
