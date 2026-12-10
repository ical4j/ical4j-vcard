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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Parameter and value boundaries of a content line (issue #39): quoted parameter values keep their {@code :},
 * {@code ;} and {@code ,}, an unquoted value keeps its {@code =}, parameters don't share values, and correctly parsed
 * input is unchanged.
 */
public class VCardBuilderParameterTest {

    @AfterEach
    public void tearDown() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, false);
    }

    /** A card with the given content line on line 4. */
    private static String card(String line) {
        return "BEGIN:VCARD\r\nVERSION:4.0\r\nFN:x\r\n" + line + "\r\nEND:VCARD\r\n";
    }

    private static Property parse(String line, boolean relaxed) throws IOException, ParserException {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, relaxed);
        List<Property> properties = new VCardBuilder(new StringReader(card(line))).build()
                .getEntities().get(0).getProperties();
        assertEquals(3, properties.size(), "properties parsed from " + line);
        return properties.get(2);
    }

    /** The parameters as {@code NAME=[value]}, in order. */
    private static List<String> params(Property property) {
        return property.getParameters().stream().map(p -> p.getName() + "=[" + p.getValue() + "]")
                .collect(Collectors.toList());
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testColonInQuotedValue(boolean relaxed) throws Exception {
        Property p = parse("NOTE;X-P=\"a:b\":hello", relaxed);
        assertEquals(List.of("X-P=[a:b]"), params(p));
        assertEquals("hello", p.getValue());
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testSemicolonInQuotedValue(boolean relaxed) throws Exception {
        Property p = parse("NOTE;LABEL=\"x;y\":v", relaxed);
        assertEquals(List.of("LABEL=[x;y]"), params(p));
        assertEquals("v", p.getValue());
    }

    @Test
    public void testQuotedDelimitersAndLaterParameters() throws Exception {
        Property p = parse("NOTE;X-P=\"a;b=c:d,e\";X-Q=z:v:w", false);
        assertEquals(List.of("X-P=[a;b=c:d,e]", "X-Q=[z]"), params(p));
        assertEquals("v:w", p.getValue());
    }

    @Test
    public void testQuotedTypeList() throws Exception {
        Property p = parse("TEL;TYPE=\"work,voice\":1", false);
        assertEquals(List.of("TYPE=[work,voice]"), params(p));
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testEqualsInUnquotedValue(boolean relaxed) throws Exception {
        assertEquals(List.of("X-P=[a=b]"), params(parse("NOTE;X-P=a=b:v", relaxed)));
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testBareParameterDoesNotInheritValue(boolean relaxed) throws Exception {
        assertEquals(List.of("TYPE=[work]", "FOO=[null]"), params(parse("TEL;TYPE=work;FOO:1", relaxed)));
    }

    @Test
    public void testEmptyValue() throws Exception {
        assertEquals(List.of("LABEL=[]"), params(parse("NOTE;LABEL=:x", false)));
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testBareParametersHaveNoValue(boolean relaxed) throws Exception {
        Property p = parse("TEL;HOME;VOICE:+1 555", relaxed);
        assertEquals(List.of("HOME=[null]", "VOICE=[null]"), params(p));
        assertEquals("+1 555", p.getValue());
    }

    @Test
    public void testUnterminatedQuoteStrict() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, false);
        ParserException e = assertThrows(ParserException.class,
                () -> new VCardBuilder(new StringReader(card("NOTE;X-P=\"abc:def"))).build());
        assertEquals(4, e.getLineNo());
        assertTrue(e.getMessage().contains("NOTE"), e.getMessage());
    }

    @Test
    public void testUnterminatedQuoteRelaxed() throws Exception {
        Property p = parse("NOTE;X-P=\"abc:def", true);
        assertEquals("def", p.getValue());
        List<Parameter> found = p.getParameters("X-P");
        assertEquals(1, found.size());
    }

    @Test
    public void testQuotedLanguageUnchanged() throws Exception {
        assertEquals(List.of("LANGUAGE=[en]"), params(parse("NOTE;LANGUAGE=\"en\":x", false)));
    }

    @Test
    public void testCaretNewlineUnchanged() throws Exception {
        assertEquals(List.of("X-P=[a\nb]"), params(parse("NOTE;X-P=a^nb:x", false)));
    }

    @Test
    public void testUnquotedListUnchanged() throws Exception {
        assertEquals(List.of("TYPE=[work,voice]"), params(parse("TEL;TYPE=work,voice:1", false)));
    }

    @Test
    public void testGroupAndColonInValue() throws Exception {
        Property p = parse("item1.URL;TYPE=home:http://example.com:8080/x", false);
        assertEquals(List.of("TYPE=[home]"), params(p));
        assertEquals("http://example.com:8080/x", p.getValue());
    }
}
