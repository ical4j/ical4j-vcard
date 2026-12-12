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
 * Property names follow RFC 6350 &sect;3.3 (issue #46), and vCard 2.1 quoted-printable soft line breaks are joined
 * instead of relying on the name pattern to skip their continuation lines.
 */
public class VCardBuilderPropertyNameTest {

    @AfterEach
    public void tearDown() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, false);
    }

    /** A card with the given content lines from line 4. */
    private static String card(String... lines) {
        return "BEGIN:VCARD\r\nVERSION:2.1\r\nFN:x\r\n" + String.join("\r\n", lines) + "\r\nEND:VCARD\r\n";
    }

    /** The properties after VERSION and FN. */
    private static List<Property> parse(boolean relaxed, String... lines) throws IOException, ParserException {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, relaxed);
        List<Property> properties = new VCardBuilder(new StringReader(card(lines))).build()
                .getEntities().get(0).getProperties();
        return properties.subList(2, properties.size());
    }

    private static List<String> describe(List<Property> properties) {
        return properties.stream().map(p -> p.getName() + "=[" + p.getValue() + "]").collect(Collectors.toList());
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testHyphenatedIanaName(boolean relaxed) throws Exception {
        assertEquals(List.of("SORT-STRING=[abc]"), describe(parse(relaxed, "SORT-STRING:abc")));
    }

    @Test
    public void testHyphenatedNameWithGroup() throws Exception {
        List<Property> found = parse(false, "item1.SORT-STRING:x");
        assertEquals(List.of("SORT-STRING=[x]"), describe(found));
        assertEquals("ITEM1", found.get(0).getPrefix());
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testNameWithoutFactory(boolean relaxed) throws Exception {
        assertEquals(List.of("CONTACT-URI=[mailto:a@b.c]"), describe(parse(relaxed, "CONTACT-URI:mailto:a@b.c")));
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testExtensionNamesWithDigits(boolean relaxed) throws Exception {
        assertEquals(List.of("X-ABC1=[x]", "X-FOO-2=[y]", "VND-1234-FOO=[z]"),
                describe(parse(relaxed, "X-ABC1:x", "X-FOO-2:y", "VND-1234-FOO:z")));
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testNameOutsideGrammarSkipped(boolean relaxed) throws Exception {
        assertEquals(List.of("NOTE=[n]"), describe(parse(relaxed, "X-messaging/gadu-All:452342", "NOTE:n")));
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testSoftLineBreakJoined(boolean relaxed) throws Exception {
        assertEquals(List.of("LABEL=[3.10=0D=0AKaiserslautern 67663=0D=0ADeutschland]", "NOTE=[n]"),
                describe(parse(relaxed, "LABEL;WORK;ENCODING=QUOTED-PRINTABLE:3.10=0D=0AKaiserslautern 67663=",
                        "=0D=0ADeutschland", "NOTE:n")));
    }

    @Test
    public void testBareQuotedPrintableParameterJoined() throws Exception {
        assertEquals(List.of("NOTE=[ab]"), describe(parse(false, "NOTE;QUOTED-PRINTABLE:a=", "b")));
    }

    @Test
    public void testConsecutiveSoftLineBreaksJoined() throws Exception {
        assertEquals(List.of("NOTE=[abc]", "TITLE=[t]"),
                describe(parse(false, "NOTE;encoding=quoted-printable:a=", "b=", "c", "TITLE:t")));
    }

    @Test
    public void testTrailingEqualsWithoutQuotedPrintableNotJoined() throws Exception {
        assertEquals(List.of("NOTE=[a=]", "TITLE=[y]"), describe(parse(false, "NOTE:a=", "TITLE:y")));
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testStrayContinuationSkipped(boolean relaxed) throws Exception {
        assertEquals(List.of("NOTE=[x]", "TITLE=[t]"),
                describe(parse(relaxed, "NOTE:x", "=0D=0ADeutschland", "TITLE:t")));
    }

    @Test
    public void testJoinedPropertyErrorReportsFirstLine() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, false);
        ParserException e = assertThrows(ParserException.class, () -> new VCardBuilder(new StringReader(
                card("GEO;ENCODING=QUOTED-PRINTABLE:ab=", "c"))).build());
        assertEquals(4, e.getLineNo());
        assertTrue(e.getMessage().contains("GEO"), e.getMessage());
    }

    @Test
    public void testMissingColonStrict() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, false);
        ParserException e = assertThrows(ParserException.class,
                () -> new VCardBuilder(new StringReader(card("SORT-STRING;X-P=a"))).build());
        assertEquals(4, e.getLineNo());
        assertTrue(e.getMessage().contains("SORT-STRING"), e.getMessage());
    }
}
