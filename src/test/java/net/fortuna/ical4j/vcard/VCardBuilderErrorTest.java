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

package net.fortuna.ical4j.vcard;

import net.fortuna.ical4j.data.ParserException;
import net.fortuna.ical4j.model.Parameter;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.util.CompatibilityHints;
import net.fortuna.ical4j.vcard.parameter.Pref;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How {@link VCardBuilder#build()} reports malformed content (issue #38): only {@link ParserException}, with the line
 * number, naming the property, and never caused by a NullPointerException or ClassCastException; and the lenient input
 * that keeps parsing.
 */
public class VCardBuilderErrorTest {

    @AfterEach
    public void tearDown() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, false);
    }

    /** A card with the given content line on line 4. */
    private static String card(String line) {
        return "BEGIN:VCARD\r\nVERSION:4.0\r\nFN:x\r\n" + line + "\r\nEND:VCARD\r\n";
    }

    private static VCard build(String text, boolean relaxed) throws IOException, ParserException {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, relaxed);
        return new VCardBuilder(new StringReader(text)).build();
    }

    static Stream<Arguments> malformed() {
        return Stream.of(
                // values a factory rejects
                Arguments.of("ADR;TYPE=work:;Szczecin", false, "ADR"),
                Arguments.of("GEO:abc", false, "GEO"),
                Arguments.of("GEO:abc", true, "GEO"),
                Arguments.of("TZ:-05KIND00", false, "TZ"),
                Arguments.of("BDAY:1983-02-43", false, "BDAY"),
                Arguments.of("REV:", false, "REV"),
                Arguments.of("REV:", true, "REV"),
                Arguments.of("REV:20071109", false, "REV"),
                Arguments.of("REV:20071109", true, "REV"),
                Arguments.of("URL:http://", false, "URL"),
                Arguments.of("URL:http://", true, "URL"),
                Arguments.of("UID:urn:", false, "UID"),
                Arguments.of("EMAIL;PREF=0:a@b.c", false, "EMAIL"),
                // parameters that need a value
                Arguments.of("NOTE;TYPE:x", false, "NOTE"),
                Arguments.of("NOTE;TYPE:x", true, "NOTE"),
                Arguments.of("NOTE;LANGUAGE:x", false, "NOTE"),
                Arguments.of("NOTE;LANGUAGE:x", true, "NOTE"),
                Arguments.of("EMAIL;PREF;INTERNET:a@b.c", false, "EMAIL"),
                Arguments.of("EMAIL;PREF=;INTERNET:a@b.c", false, "EMAIL"),
                Arguments.of("NOTE;SORT-AS:x", true, "NOTE"),
                Arguments.of("NOTE;GEO:x", true, "NOTE"),
                Arguments.of("NOTE;TZ:x", true, "NOTE"),
                // empty parameter names
                Arguments.of("NOTE;=:x", false, "NOTE"),
                Arguments.of("NOTE;=:x", true, "NOTE"),
                Arguments.of("NOTE;;X-P=a:x", false, "NOTE"),
                // a property line without a colon, under strict parsing
                Arguments.of("PHOTO;ENCODING=b", false, "PHOTO"));
    }

    @ParameterizedTest(name = "{0} (relaxed: {1})")
    @MethodSource("malformed")
    public void testMalformedRaisesParserException(String line, boolean relaxed, String property) {
        ParserException e = assertThrows(ParserException.class, () -> build(card(line), relaxed));
        assertEquals(4, e.getLineNo(), "line number");
        assertTrue(e.getMessage().contains(property), "message names " + property + ": " + e.getMessage());
        Throwable cause = e.getCause();
        assertFalse(cause instanceof NullPointerException || cause instanceof ClassCastException,
                "cause hides a programming error: " + cause);
    }

    private static Property onlyProperty(VCard card, String name) {
        List<Property> found = card.getEntities().get(0).getProperties(name);
        assertEquals(1, found.size(), name + " properties");
        return found.get(0);
    }

    static Stream<Arguments> revisionTimestamps() {
        return Stream.of(
                Arguments.of("20071109T104602Z", false, "20071109T104602Z"),
                Arguments.of("20071109T104602+0530", true, "20071109T051602Z"));
    }

    @ParameterizedTest(name = "REV:{0} (relaxed: {1})")
    @MethodSource("revisionTimestamps")
    public void testRevisionTimestampRoundTrip(String value, boolean relaxed, String expected) throws Exception {
        VCard card = build(card("REV:" + value), relaxed);
        StringWriter out = new StringWriter();
        new VCardOutputter(false).output(card, out);
        assertEquals(expected, onlyProperty(build(out.toString(), false), "REV").getValue());
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testBareParametersKeepParsing(boolean relaxed) throws Exception {
        Property tel = onlyProperty(build(card("TEL;HOME;VOICE:+1 555"), relaxed), "TEL");
        assertEquals("+1 555", tel.getValue());
        List<Parameter> params = tel.getParameters();
        assertEquals(List.of("HOME", "VOICE"), params.stream().map(Parameter::getName).collect(Collectors.toList()));
        assertNull(params.get(0).getValue());
        assertNull(params.get(1).getValue());
    }

    @Test
    public void testBarePrefUnderRelaxedParsing() throws Exception {
        Property email = onlyProperty(build(card("EMAIL;PREF;INTERNET:a@b.c"), true), "EMAIL");
        assertEquals("a@b.c", email.getValue());
        assertTrue(email.getParameter("PREF").isPresent());
    }

    /**
     * An empty PREF ({@code PREF=}) is read like a bare one: {@link Pref#PREF} under relaxed parsing (rejected under
     * strict parsing, see {@link #malformed()}), and the written card parses again.
     */
    @Test
    public void testEmptyPrefUnderRelaxedParsing() throws Exception {
        VCard card = build(card("EMAIL;PREF=;INTERNET:a@b.c"), true);
        Property email = onlyProperty(card, "EMAIL");
        assertSame(Pref.PREF, email.getParameter("PREF").orElseThrow());

        StringWriter out = new StringWriter();
        new VCardOutputter(false).output(card, out);
        assertTrue(onlyProperty(build(out.toString(), true), "EMAIL").getParameter("PREF").isPresent());
    }

    @Test
    public void testIncompleteAddressUnderRelaxedParsing() throws Exception {
        onlyProperty(build(card("ADR;WORK:;Szczecin"), true), "ADR");
    }

    @Test
    public void testMissingColonIsSkippedUnderRelaxedParsing() throws Exception {
        VCard card = build(card("NOTE;X-P=a"), true);
        assertTrue(card.getEntities().get(0).getProperties("NOTE").isEmpty());
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testContinuationLineIsSkipped(boolean relaxed) throws Exception {
        String text = "BEGIN:VCARD\r\nVERSION:2.1\r\nFN:x\r\nNOTE;ENCODING=QUOTED-PRINTABLE:Street=\r\n"
                + "=0D=0ADeutschland\r\nEND:VCARD\r\n";
        onlyProperty(build(text, relaxed), "NOTE");
    }
}
