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
import net.fortuna.ical4j.vcard.property.Key;
import net.fortuna.ical4j.vcard.property.Logo;
import net.fortuna.ical4j.vcard.property.Photo;
import net.fortuna.ical4j.vcard.property.Sound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.URI;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PHOTO, LOGO, SOUND and KEY values are read as a URI or as inline base64 data (issue #51), and written back
 * unchanged.
 */
public class BinaryPropertyValueTest {

    private static final byte[] DATA = {0, 1, 2, 3};

    @AfterEach
    public void tearDown() {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, false);
    }

    /** Each property name with each value of the relaxed parsing hint. */
    static Stream<Arguments> propertiesAndHints() {
        return Stream.of("PHOTO", "LOGO", "SOUND", "KEY")
                .flatMap(name -> Stream.of(Arguments.of(name, false), Arguments.of(name, true)));
    }

    private static String card(String version, String line) {
        return "BEGIN:VCARD\r\nVERSION:" + version + "\r\nFN:x\r\n" + line + "\r\nEND:VCARD\r\n";
    }

    private static VCard build(String version, String line, boolean relaxed) throws IOException, ParserException {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, relaxed);
        return new VCardBuilder(new StringReader(card(version, line))).build();
    }

    private static Property parse(String version, String line, boolean relaxed)
            throws IOException, ParserException {
        List<Property> properties = build(version, line, relaxed).getEntities().get(0).getProperties();
        assertEquals(3, properties.size(), "properties parsed from " + line);
        return properties.get(2);
    }

    /** The content line the property is written back as. */
    private static String written(String version, String line, boolean relaxed) throws Exception {
        StringWriter out = new StringWriter();
        new VCardOutputter(false).output(build(version, line, relaxed), out);
        return out.toString().split("\r\n")[3];
    }

    private static URI uriOf(Property property) {
        if (property instanceof Photo) {
            return ((Photo) property).getUri();
        } else if (property instanceof Logo) {
            return ((Logo) property).getUri();
        } else if (property instanceof Sound) {
            return ((Sound) property).getUri();
        }
        return ((Key) property).getUri();
    }

    private static byte[] binaryOf(Property property) {
        if (property instanceof Photo) {
            return ((Photo) property).getBinary();
        } else if (property instanceof Logo) {
            return ((Logo) property).getBinary();
        } else if (property instanceof Sound) {
            return ((Sound) property).getBinary();
        }
        return ((Key) property).getBinary();
    }

    @ParameterizedTest(name = "{0} relaxed: {1}")
    @MethodSource("propertiesAndHints")
    public void testUriWithoutValueParameter(String name, boolean relaxed) throws Exception {
        String line = name + ":http://x.org/a";
        Property property = parse("4.0", line, relaxed);
        assertEquals(URI.create("http://x.org/a"), uriOf(property));
        assertNull(binaryOf(property));
        assertEquals("http://x.org/a", property.getValue());
        assertEquals(line, written("4.0", line, relaxed));
    }

    @ParameterizedTest(name = "{0} relaxed: {1}")
    @MethodSource("propertiesAndHints")
    public void testDataUri(String name, boolean relaxed) throws Exception {
        String line = name + ":data:image/png;base64,iVBORw0KGgo=";
        assertEquals("data:image/png;base64,iVBORw0KGgo=", parse("4.0", line, relaxed).getValue());
        assertEquals(line, written("4.0", line, relaxed));
    }

    @ParameterizedTest(name = "{0} relaxed: {1}")
    @MethodSource("propertiesAndHints")
    public void testValueParameterIgnoresCase(String name, boolean relaxed) throws Exception {
        for (String value : new String[]{"uri", "URI", "Uri", "URL", "url"}) {
            Property property = parse("4.0", name + ";VALUE=" + value + ":http://x.org/a", relaxed);
            assertEquals(URI.create("http://x.org/a"), uriOf(property), "VALUE=" + value);
            assertEquals("http://x.org/a", property.getValue(), "VALUE=" + value);
        }
    }

    @ParameterizedTest(name = "{0} relaxed: {1}")
    @MethodSource("propertiesAndHints")
    public void testValueUrlWrittenBack(String name, boolean relaxed) throws Exception {
        String line = name + ";VALUE=URL:http://x.org/a";
        assertEquals(line, written("3.0", line, relaxed));
    }

    @ParameterizedTest(name = "{0} relaxed: {1}")
    @MethodSource("propertiesAndHints")
    public void testInlineBase64(String name, boolean relaxed) throws Exception {
        String[][] forms = {
                {"3.0", ";ENCODING=b;TYPE=JPEG"},
                {"3.0", ";ENCODING=B"},
                {"2.1", ";ENCODING=BASE64"},
                {"2.1", ";JPEG;BASE64"},
                {"3.0", ""},
        };
        for (String[] form : forms) {
            String line = name + form[1] + ":AAECAw==";
            Property property = parse(form[0], line, relaxed);
            assertArrayEquals(DATA, binaryOf(property), line);
            assertNull(uriOf(property), line);
            assertEquals("AAECAw==", property.getValue(), line);
            assertEquals("AAECAw==", parse(form[0], written(form[0], line, relaxed), relaxed).getValue(), line);
        }
    }

    @ParameterizedTest(name = "{0} relaxed: {1}")
    @MethodSource("propertiesAndHints")
    public void testInvalidBase64Rejected(String name, boolean relaxed) {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, relaxed);
        ParserException e = assertThrows(ParserException.class, () -> new VCardBuilder(new StringReader(
                card("3.0", name + ";ENCODING=b:not base64!"))).build());
        assertEquals(4, e.getLineNo());
        assertTrue(e.getMessage().contains(name), e.getMessage());
    }

    @ParameterizedTest(name = "{0} relaxed: {1}")
    @MethodSource("propertiesAndHints")
    public void testInvalidUriRejected(String name, boolean relaxed) {
        CompatibilityHints.setHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING, relaxed);
        ParserException e = assertThrows(ParserException.class, () -> new VCardBuilder(new StringReader(
                card("4.0", name + ":http://x.org/a b"))).build());
        assertEquals(4, e.getLineNo());
        assertTrue(e.getMessage().contains(name), e.getMessage());
    }

    @ParameterizedTest(name = "relaxed: {0}")
    @ValueSource(booleans = {false, true})
    public void testBdayValueTextIgnoresCase(boolean relaxed) throws Exception {
        assertEquals("circa 1800", parse("4.0", "BDAY;VALUE=text:circa 1800", relaxed).getValue());
    }
}
