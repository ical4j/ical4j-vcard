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
import net.fortuna.ical4j.util.CompatibilityHints;
import net.fortuna.ical4j.validate.ValidationException;
import net.fortuna.ical4j.vcard.VCard;
import net.fortuna.ical4j.vcard.VCardBuilder;
import net.fortuna.ical4j.vcard.VCardOutputter;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;

/**
 * Shared helpers of the vCard harnesses: the compatibility hint sets, a fresh builder per input (VCardBuilder reads
 * the relaxed-parsing hint in its constructor), the non-validating outputter, and the reproduce-mode debug output.
 * A slimmed copy of ical4j's {@code Ical} helper.
 */
public final class VCards {

    public static final String[] HINT_KEYS = {
            CompatibilityHints.KEY_RELAXED_PARSING, CompatibilityHints.KEY_RELAXED_UNFOLDING,
            CompatibilityHints.KEY_RELAXED_VALIDATION, CompatibilityHints.KEY_OUTLOOK_COMPATIBILITY,
            CompatibilityHints.KEY_NOTES_COMPATIBILITY};

    /** In reproduce mode, the harnesses print the case they decoded from the input (FUZZ_MODE=reproduce). */
    public static final boolean DEBUG = "reproduce".equals(System.getenv("FUZZ_MODE"));

    private VCards() {
    }

    public static void debug(String what, Object value) {
        if (DEBUG) {
            System.err.println("[case] " + what + ": " + value);
        }
    }

    /** strict (false): every hint off; relaxed (true): relaxed parsing, unfolding, validation, Outlook and Notes. */
    public static void hints(boolean relaxed) {
        for (String key : HINT_KEYS) {
            CompatibilityHints.setHintEnabled(key, relaxed);
        }
        debug("hints", relaxed ? "relaxed" : "strict");
    }

    public static boolean relaxed() {
        return CompatibilityHints.isHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING);
    }

    /** A new builder, constructed after the hints of the current input are set. */
    public static VCardBuilder builder(InputStream in) {
        return new VCardBuilder(in);
    }

    public static VCard parse(String text) throws IOException, ParserException {
        return new VCardBuilder(new StringReader(text)).build();
    }

    /** Writes with the non-validating outputter (the default fold length). */
    public static String write(VCard card) throws IOException {
        StringWriter out = new StringWriter();
        try {
            new VCardOutputter(false).output(card, out);
        } catch (ValidationException e) {
            throw new AssertionError("the non-validating outputter validated", e);
        }
        return out.toString();
    }

    public static String abbreviate(String s, int max) {
        if (s == null) {
            return "null";
        }
        String shown = s.replace("\r", "\\r").replace("\n", "\\n");
        return shown.length() <= max ? shown : shown.substring(0, max) + "…(" + s.length() + " chars)";
    }
}
