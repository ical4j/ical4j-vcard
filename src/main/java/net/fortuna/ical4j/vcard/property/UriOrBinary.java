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

package net.fortuna.ical4j.vcard.property;

import net.fortuna.ical4j.model.Parameter;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.util.Strings;
import net.fortuna.ical4j.vcard.ParameterName;
import net.fortuna.ical4j.vcard.parameter.Value;
import org.apache.commons.codec.binary.Base64;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;

/**
 * Reads and writes the value of a property that is either a URI or inline binary data: {@code PHOTO},
 * {@code LOGO}, {@code SOUND} and {@code KEY}.
 *
 * <p>The value is a URI when the property has {@code VALUE=URI} or {@code VALUE=URL}. Otherwise it is base64
 * data when the property has {@code ENCODING=b} or {@code ENCODING=BASE64}. Otherwise it is a URI if it contains
 * {@code :}, which the base64 alphabet never does (the vCard 4.0 default, including {@code data:} URIs), and base64
 * data if not (vCard 2.1 and 3.0 inline data written without an {@code ENCODING} parameter). A value that is not a
 * valid URI or not valid base64 is rejected rather than partly decoded.</p>
 */
final class UriOrBinary {

    private UriOrBinary() {
    }

    /**
     * @param property the property the value belongs to
     * @param value    the property value
     * @return true if the value is a URI, false if it is base64 data
     */
    static boolean isUri(Property property, String value) {
        if (Optional.of(Value.URI).equals(property.getParameter(ParameterName.VALUE))
                || Optional.of(Value.URL).equals(property.getParameter(ParameterName.VALUE))) {
            return true;
        }
        final Optional<Parameter> encoding = property.getParameter(ParameterName.ENCODING);
        if (encoding.isPresent() && ("b".equalsIgnoreCase(encoding.get().getValue())
                || "BASE64".equalsIgnoreCase(encoding.get().getValue()))) {
            return false;
        }
        return value.indexOf(':') >= 0;
    }

    /**
     * @param value a URI string
     * @return the URI
     * @throws IllegalArgumentException if the value is not a valid URI
     */
    static URI parseUri(String value) {
        try {
            return new URI(value);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /**
     * @param value base64 data, which may contain whitespace
     * @return the decoded bytes
     * @throws IllegalArgumentException if the value contains characters outside the base64 alphabet
     */
    static byte[] decodeBase64(String value) {
        if (!Base64.isBase64(value)) {
            throw new IllegalArgumentException("Invalid base64 data");
        }
        return new Base64().decode(value);
    }

    /**
     * @param uri    the URI, if the value is a URI
     * @param binary the data, if the value is inline data
     * @return the URI string, else the base64 encoding of the data, else null
     */
    static String valueOf(URI uri, byte[] binary) {
        if (uri != null) {
            return Strings.valueOf(uri);
        } else if (binary != null) {
            return new String(new Base64().encode(binary));
        }
        return null;
    }
}
