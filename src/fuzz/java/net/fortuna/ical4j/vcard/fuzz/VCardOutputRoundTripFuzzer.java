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
import net.fortuna.ical4j.model.Parameter;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.vcard.Entity;
import net.fortuna.ical4j.vcard.VCard;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Parse, write (non-validating VCardOutputter, FoldingWriter), parse. Byte 0 as in {@link VCardBuilderParseFuzzer}.
 * <p>
 * For an input that parses and writes: every property name, parameter name and group prefix of the first model is an
 * RFC 6350 §3.3 name ({@code [A-Za-z0-9-]+}); the output re-parses under the same hints; the second model equals the
 * first ({@link Diff}); a second write is byte-identical; the output ends with CRLF, no physical line holds another
 * CR or LF, and none is over 75 chars. Lines over 75 UTF-8 octets are a separate minor signature,
 * {@link LineOverSeventyFiveOctets} (FoldingWriter counts UTF-16 chars).
 * <p>
 * An input that does not parse, or whose first model does not write, is left to {@link VCardBuilderParseFuzzer}.
 */
public class VCardOutputRoundTripFuzzer {

    /** The minor signature: a physical line within 75 chars but over 75 UTF-8 octets. */
    public static class LineOverSeventyFiveOctets extends AssertionError {
        LineOverSeventyFiveOctets(String message) {
            super(message);
        }
    }

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9-]+");

    public static void fuzzerInitialize() {
        VCards.hints(false);
    }

    private static void checkName(String kind, String name, String where) {
        if (name != null && !NAME.matcher(name).matches()) {
            throw new AssertionError("illegal " + kind + " name [" + VCards.abbreviate(name, 200) + "] in " + where);
        }
    }

    private static void checkNames(VCard card) {
        int i = 0;
        for (Entity entity : card.getEntities()) {
            String where = "VCARD[" + i++ + "]";
            for (Property p : entity.getProperties()) {
                checkName("group", p.getPrefix(), where);
                checkName("property", p.getName(), where);
                for (Parameter q : p.getParameters()) {
                    checkName("parameter", q.getName(), where + "/" + p.getName());
                }
            }
        }
    }

    public static void fuzzerTestOneInput(byte[] input) throws IOException {
        if (input.length < 1) {
            return;
        }
        VCards.hints((input[0] & 1) != 0);

        VCard first;
        String out;
        try {
            first = VCards.builder(new ByteArrayInputStream(input, 1, input.length - 1)).build();
            if (first == null) {
                return;
            }
            out = VCards.write(first);
        } catch (ParserException | IOException | RuntimeException e) {
            // VCardBuilderParseFuzzer's findings: not a round-trip drift
            return;
        }
        VCards.debug("output", out);
        // a corruption of the first parse that is stable on re-parse is invisible to the round trip
        checkNames(first);

        VCard second;
        try {
            second = VCards.parse(out);
        } catch (ParserException e) {
            throw new AssertionError("the output does not re-parse: " + e.getMessage() + "\n"
                    + VCards.abbreviate(out, 2000), e);
        }
        String diff = Diff.cards(first, second);
        if (diff != null) {
            throw new AssertionError("re-parsed vCard differs: " + diff);
        }
        String again = VCards.write(second);
        if (!again.equals(out)) {
            throw new AssertionError("second write differs from the first:\n" + VCards.abbreviate(out, 1500)
                    + "\n--- vs ---\n" + VCards.abbreviate(again, 1500));
        }
        checkLines(out);
    }

    private static void checkLines(String out) {
        if (out.isEmpty()) {
            return;
        }
        if (!out.endsWith("\r\n")) {
            throw new AssertionError("output does not end with CRLF");
        }
        String[] lines = out.substring(0, out.length() - 2).split("\r\n", -1);
        String octetViolation = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.indexOf('\r') >= 0 || line.indexOf('\n') >= 0) {
                throw new AssertionError("bare CR or LF inside physical line " + (i + 1) + ": ["
                        + VCards.abbreviate(line, 200) + "]");
            }
            if (line.length() > 75) {
                throw new AssertionError("physical line " + (i + 1) + " is " + line.length() + " chars long");
            }
            int octets = line.getBytes(StandardCharsets.UTF_8).length;
            if (octets > 75 && octetViolation == null) {
                octetViolation = "physical line " + (i + 1) + " is " + line.length() + " chars but " + octets
                        + " UTF-8 octets (RFC 6350 §3.2: 75 octets)";
            }
        }
        if (octetViolation != null) {
            throw new LineOverSeventyFiveOctets(octetViolation);
        }
    }
}
