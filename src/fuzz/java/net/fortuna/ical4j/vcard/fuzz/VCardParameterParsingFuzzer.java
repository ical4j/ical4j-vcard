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

import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import net.fortuna.ical4j.data.ParserException;
import net.fortuna.ical4j.model.Parameter;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.vcard.Entity;
import net.fortuna.ical4j.vcard.VCard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Content-line parameters against the RFC 6350 §3.3 grammar. The input generates one entity,
 * {@code BEGIN:VCARD / VERSION:4.0 / FN:x / <line> / END:VCARD}, where the line is
 * <pre>
 *   [group "."] name *(";" param-name "=" param-value) ":" value
 *   param-value = *SAFE-CHAR / DQUOTE *QSAFE-CHAR DQUOTE
 * </pre>
 * and is parsed under strict hints. The generator's own intent is the reference: the parsed property has the
 * generated name and group (case-insensitively), the generated parameters in order (names case-insensitively, values
 * with the DQUOTEs removed), and the generated value with surrounding whitespace removed (ical4j's
 * {@code PropertyBuilder} trims property values, which is not a boundary defect). A rejected line is a finding: the
 * line is grammar-conformant.
 * <p>
 * The pools keep the reference independent of value semantics:
 * <ul>
 *   <li>properties: free-text ones (NOTE, TITLE, EMAIL, X-FOO, SORT-STRING, X-FOO-2), whose {@code getValue()} is
 *   the raw text when the value holds no backslash, so values are drawn without backslashes. SORT-STRING and X-FOO-2
 *   check the RFC 6350 name grammar (a hyphen in an IANA name, a digit in an x-name). TEL, ADR and other
 *   normalising or structured properties are left out;</li>
 *   <li>parameters: ones taken as free text (LABEL, ALTID, X-P, X-Q); TYPE, PREF, LANGUAGE and other parameters
 *   that parse their value are left out;</li>
 *   <li>parameter values hold no {@code ^}, so RFC 6868 caret decoding does not apply.</li>
 * </ul>
 */
public class VCardParameterParsingFuzzer {

    private static final String[] PROPERTIES = {"NOTE", "TITLE", "EMAIL", "X-FOO", "SORT-STRING", "X-FOO-2"};
    private static final String[] PARAMETERS = {"LABEL", "ALTID", "X-P", "X-Q"};
    private static final String[] GROUPS = {"item1", "G", "a-b-2"};
    /** Characters every param-value may hold (SAFE-CHAR), plus the interesting ones for a quoted value. */
    private static final char[] SAFE = {'a', 'Z', '0', '9', ' ', '-', '.', '=', '/', '@', '\'', 'é', ' '};
    private static final char[] QSAFE_ONLY = {':', ';', ','};
    private static final char[] VALUE = {'a', 'Z', '0', ' ', ':', ';', ',', '=', '"', '\'', '.', '@', 'é'};

    public static void fuzzerInitialize() {
        VCards.hints(false);
    }

    private static final class Param {
        final String name;
        final String value;
        final boolean quoted;

        Param(String name, String value, boolean quoted) {
            this.name = name;
            this.value = value;
            this.quoted = quoted;
        }

        String text() {
            return name + "=" + (quoted ? "\"" + value + "\"" : value);
        }
    }

    private static String chars(FuzzedDataProvider d, char[] alphabet, char[] extra, int max) {
        int n = d.consumeInt(0, max);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (extra != null && d.consumeBoolean()) {
                b.append(d.pickValue(extra));
            } else {
                b.append(d.pickValue(alphabet));
            }
        }
        return b.toString();
    }

    private static String randomCase(FuzzedDataProvider d, String s) {
        return d.consumeBoolean() ? s : s.toLowerCase();
    }

    public static void fuzzerTestOneInput(FuzzedDataProvider d) throws IOException {
        VCards.hints(false);
        String group = d.consumeBoolean() ? d.pickValue(GROUPS) : null;
        String name = randomCase(d, d.pickValue(PROPERTIES));
        List<Param> params = new ArrayList<>();
        int n = d.consumeInt(0, 4);
        for (int i = 0; i < n; i++) {
            String pname = randomCase(d, d.pickValue(PARAMETERS));
            boolean quoted = d.consumeBoolean();
            String pvalue = chars(d, SAFE, quoted ? QSAFE_ONLY : null, 12);
            params.add(new Param(pname, pvalue, quoted));
        }
        String value = chars(d, VALUE, null, 24);

        StringBuilder line = new StringBuilder();
        if (group != null) {
            line.append(group).append('.');
        }
        line.append(name);
        for (Param p : params) {
            line.append(';').append(p.text());
        }
        line.append(':').append(value);
        VCards.debug("line", line);

        String text = "BEGIN:VCARD\r\nVERSION:4.0\r\nFN:x\r\n" + line + "\r\nEND:VCARD\r\n";
        VCard card;
        try {
            card = VCards.parse(text);
        } catch (ParserException e) {
            throw new AssertionError("a grammar-conformant line is rejected: [" + line + "]: " + e.getMessage(), e);
        }
        List<Entity> entities = card.getEntities();
        if (entities.size() != 1) {
            throw new AssertionError(entities.size() + " entities parsed from [" + line + "]");
        }
        List<Property> properties = entities.get(0).getProperties();
        if (properties.size() != 3) {
            throw new AssertionError(properties.size() + " properties parsed, expected VERSION, FN and [" + line
                    + "]");
        }
        Property p = properties.get(2);
        String at = "[" + line + "]: ";
        if (!name.equalsIgnoreCase(p.getName())) {
            throw new AssertionError(at + "property name " + p.getName() + ", expected " + name);
        }
        if (group == null ? p.getPrefix() != null : !group.equalsIgnoreCase(p.getPrefix())) {
            throw new AssertionError(at + "group " + p.getPrefix() + ", expected " + group);
        }
        List<Parameter> parsed = p.getParameters();
        List<String> expected = new ArrayList<>();
        params.forEach(q -> expected.add(q.name + "=[" + q.value + "]"));
        if (parsed.size() != params.size()) {
            throw new AssertionError(at + parsed.size() + " parameters " + Diff.params(parsed) + ", expected "
                    + expected);
        }
        for (int i = 0; i < params.size(); i++) {
            Param want = params.get(i);
            Parameter got = parsed.get(i);
            if (!want.name.equalsIgnoreCase(got.getName()) || !want.value.equals(got.getValue())) {
                throw new AssertionError(at + "parameter " + i + " " + Diff.param(got) + ", expected " + want.name
                        + "=[" + want.value + "]");
            }
        }
        if (!value.trim().equals(p.getValue())) {
            throw new AssertionError(at + "value [" + p.getValue() + "], expected [" + value.trim() + "]");
        }
    }
}
