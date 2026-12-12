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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.StringReader;
import java.net.URISyntaxException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Text-escaped delimiters in URI values (issue #19): under relaxed parsing, a URI value rejected because of
 * {@code \:}, {@code \;} or {@code \,} is retried once without the backslashes; strict parsing still rejects it.
 */
public class VCardBuilderEscapedUriTest {

    @AfterEach
    public void tearDown() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, false);
    }

    /** A card with the given content line on line 4. */
    private static String card(String line) {
        return "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:x\r\n" + line + "\r\nEND:VCARD\r\n";
    }

    private static Property parse(String line, boolean relaxed) throws IOException, ParserException {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, relaxed);
        List<Property> properties = new VCardBuilder(new StringReader(card(line))).build()
                .getEntities().get(0).getProperties();
        assertEquals(3, properties.size(), "properties parsed from " + line);
        return properties.get(2);
    }

    @Test
    public void testEscapedColonRelaxed() throws Exception {
        Property url = parse("item3.URL:https\\://en.wikipedia.org/wiki/Abraham_Lincoln", true);
        assertEquals("URL", url.getName());
        assertEquals("ITEM3", url.getPrefix());
        assertEquals("https://en.wikipedia.org/wiki/Abraham_Lincoln", url.getValue());
    }

    @Test
    public void testEscapedColonStrict() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, false);
        ParserException e = assertThrows(ParserException.class, () -> new VCardBuilder(new StringReader(
                card("item3.URL:https\\://en.wikipedia.org/wiki/Abraham_Lincoln"))).build());
        assertEquals(4, e.getLineNo());
        assertTrue(e.getMessage().contains("URL"), e.getMessage());
    }

    @Test
    public void testEscapedCommaAndSemicolon() throws Exception {
        assertEquals("http://x.org/a?b=1,2;c", parse("URL:http\\://x.org/a?b=1\\,2\\;c", true).getValue());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "MEMBER:urn\\:uuid\\:1|urn:uuid:1",
            "IMPP:xmpp\\:a@b.c|xmpp:a@b.c",
            "UID:urn\\:uuid\\:1|urn:uuid:1",
            "CALADRURI:mailto\\:a@b.c|mailto:a@b.c",
            "SOURCE:http\\://x.org/s|http://x.org/s"})
    public void testOtherUriProperties(String line, String expected) throws Exception {
        assertEquals(expected, parse(line, true).getValue());
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testTextValueNotUnescaped(boolean relaxed) throws Exception {
        assertEquals("a\\:b", parse("NOTE:a\\:b", relaxed).getValue());
    }

    @Test
    public void testRetryThatStillFails() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, true);
        ParserException e = assertThrows(ParserException.class,
                () -> new VCardBuilder(new StringReader(card("URL:http\\\\://x.org/a"))).build());
        assertEquals(4, e.getLineNo());
        assertTrue(e.getMessage().contains("URL"), e.getMessage());
        // the cause is the first attempt (the value as written), the retry is attached as suppressed
        assertInstanceOf(URISyntaxException.class, e.getCause().getCause());
        assertTrue(e.getCause().getCause().getMessage().contains("http\\\\://"), e.getCause().getCause().getMessage());
        assertEquals(1, e.getCause().getSuppressed().length);
    }
}
