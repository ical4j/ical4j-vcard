/**
 * Copyright (c) 2012, Ben Fortuna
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
import net.fortuna.ical4j.data.UnfoldingReader;
import net.fortuna.ical4j.model.*;
import net.fortuna.ical4j.util.CompatibilityHints;

import java.io.*;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * vCard object builder.
 * 
 * $Id$
 *
 * Created on: 02/11/2008
 *
 * @author Ben
 *
 */
public final class VCardBuilder {

    private static final Charset DEFAULT_CHARSET = StandardCharsets.UTF_8;

    private static final Pattern VCARD_BEGIN = Pattern.compile("^BEGIN:VCARD$", Pattern.CASE_INSENSITIVE);
    
    private static final Pattern RELAXED_VCARD_BEGIN = Pattern.compile("^BEGIN:VCARD\\s*$", Pattern.CASE_INSENSITIVE);

    private static final Pattern VCARD_END = Pattern.compile("^END:VCARD$", Pattern.CASE_INSENSITIVE);
    
    private static final Pattern RELAXED_VCARD_END = Pattern.compile("^END:VCARD\\s*$", Pattern.CASE_INSENSITIVE);
    
    /**
     * A property name with an optional group, per RFC 6350 &sect;3.3: {@code [group "."] name}, where both group and
     * name are {@code 1*(ALPHA / DIGIT / "-")} ({@code x-name} is a subset of {@code iana-token}), followed by
     * {@code ;} or {@code :}. A line that doesn't match is skipped.
     */
    static final Pattern PROPERTY_NAME_PATTERN = Pattern.compile("^([A-Za-z0-9-]+\\.)?[A-Za-z0-9-]+(?=[;:])");

    /**
     * A vCard 2.1 property line whose parameters (the text before the first {@code :}) declare quoted-printable
     * encoding, either as {@code ENCODING=QUOTED-PRINTABLE} or as a bare {@code QUOTED-PRINTABLE} parameter.
     */
    private static final Pattern QUOTED_PRINTABLE_PROPERTY = Pattern.compile(
            "^[^:]*;(ENCODING=)?QUOTED-PRINTABLE(?=[;:])", Pattern.CASE_INSENSITIVE);

    /**
     * A text-style escape of a URI delimiter ({@code \:}, {@code \;} or {@code \,}), which is never valid in a URI.
     */
    private static final Pattern ESCAPED_URI_DELIMITER = Pattern.compile("\\\\([:;,])");
    
    private static final int BUFFER_SIZE = 1024;

    private final BufferedReader reader;

    private final GroupRegistry groupRegistry;

    private final VCardBuilderContext vCardBuilderContext;

    private final boolean relaxedParsing;

    /**
     * @param in an input stream providing vCard data
     */
    public VCardBuilder(InputStream in) {
        this(new InputStreamReader(in, DEFAULT_CHARSET));
    }
    
    /**
     * @param in a reader providing vCard data
     */
    public VCardBuilder(Reader in) {
        this(in, new GroupRegistry(), new VCardBuilderContext());
    }

    /**
     * @param in                       a reader providing vCard data
     * @param registry                 a group registry used to construct vCard objects
     * @param propertyFactoryRegistry  a property factory registry used to construct
     *                                 vCard objects
     * @param parameterFactoryRegistry a parameter factory registry used to construct
     *                                 vCard objects
     * @deprecated use {@link VCardBuilder#VCardBuilder(Reader, GroupRegistry, VCardBuilderContext)}
     */
    @Deprecated
    public VCardBuilder(Reader in, GroupRegistry registry, PropertyFactoryRegistry propertyFactoryRegistry,
                        ParameterFactoryRegistry parameterFactoryRegistry) {

        this(in, registry, new VCardBuilderContext());
    }

    /**
     * @param in       a reader providing vCard data
     * @param registry a group registry used to construct vCard objects
     */
    public VCardBuilder(Reader in, GroupRegistry registry, VCardBuilderContext vCardBuilderContext) {
        this.reader = new BufferedReader(new UnfoldingReader(in, BUFFER_SIZE), BUFFER_SIZE);
        this.groupRegistry = registry;
        this.vCardBuilderContext = vCardBuilderContext;
        this.relaxedParsing = CompatibilityHints.isHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING);
    }

    /**
     * @return a new vCard object instance
     * @throws IOException where a problem occurs reading vCard data
     * @throws ParserException where parsing vCard data fails, including where a property or parameter value is
     * malformed: the exception carries the line number and, where a value was rejected, the original exception as
     * its cause. No other exception is thrown for malformed content.
     */
    public VCard build() throws IOException, ParserException {
        final List<Entity> entities = new ArrayList<>();
        while (true) {
            final var entity = build(false);
            if (entity == null) {
                break;
            } else {
                entities.add(entity);
            }
        }
        return new VCard(new EntityList(entities));
    }
    
    /**
     * @return a vcard instance
     * @throws IOException 
     * @throws ParserException 
     */
    private Entity build(boolean single) throws IOException, ParserException {
        Entity entity = null;
        
        String line = null;
        String lastLine = null;
        int nonBlankLineNo = 0;
        int totalLineNo = 0;
        boolean end = false;
        
        Pattern beginPattern = null;
        Pattern endPattern = null;
        if (relaxedParsing) {
        	beginPattern = RELAXED_VCARD_BEGIN;
        	endPattern = RELAXED_VCARD_END;
        } else {
        	beginPattern = VCARD_BEGIN;
        	endPattern = VCARD_END;
        }
        
        while ((single || !end) && (line = reader.readLine()) != null) {
        	totalLineNo++;
            if (line.trim().isEmpty()) {
        		continue; // ignore blank lines
        	}
            nonBlankLineNo++;
            if (nonBlankLineNo == 1) {
                if (!beginPattern.matcher(line).matches()) {
                    throw new ParserException(nonBlankLineNo);
                }
                entity = new Entity();
            }
            else if (!endPattern.matcher(line).matches()) {
                final var propertyLineNo = totalLineNo;
                if (line.endsWith("=") && QUOTED_PRINTABLE_PROPERTY.matcher(line).find()) {
                    // a quoted-printable soft line break: the value continues on the next line
                    String next;
                    while (line.endsWith("=") && (next = reader.readLine()) != null) {
                        totalLineNo++;
                        if (next.trim().isEmpty()) {
                            break;
                        }
                        line = line.substring(0, line.length() - 1) + next;
                    }
                }
                Property property;
                try {
                    property = parseProperty(line, propertyLineNo);
                } catch (URISyntaxException e) {
                    throw new ParserException("Error parsing line", propertyLineNo, e);
                }
                if (property != null) {
                    entity.add(property);
                }
            } else if (endPattern.matcher(line).matches()) {
            	end = true;
            }
            if (!line.trim().isEmpty()) {
                lastLine = line;
            }
        }
        
        if (single && (nonBlankLineNo <= 1 || !endPattern.matcher(lastLine).matches())) {
            throw new ParserException(totalLineNo);
        }

        return entity;
    }

    /**
     * Parses a content line. After the property name, the line is scanned according to RFC 6350 &sect;3.3: parameters
     * are separated by {@code ;}, a parameter value is a comma-separated list of items that are either DQUOTE-quoted
     * (and so may contain {@code :}, {@code ;} and {@code ,}) or unquoted, and the property value starts at the first
     * {@code :} outside a parameter value.
     *
     * @param line an unfolded content line
     * @param lineNo the line number, for error reporting
     * @return a property instance, or null where the line is skipped (no property name, or, under relaxed parsing,
     * no value)
     * @throws URISyntaxException where a property value is an invalid URI
     * @throws ParserException where the line has no value (strict parsing), a quoted parameter value is not closed
     * (strict parsing), a parameter has an empty name, or a property or parameter factory rejects its value. Under
     * relaxed parsing, a value rejected as an invalid URI because it contains a text-escaped {@code :}, {@code ;} or
     * {@code ,} is first retried once without those backslashes; if the retry fails too, the original error is
     * reported, with the retry's exception suppressed.
     */
    private Property parseProperty(final String line, final int lineNo) throws URISyntaxException, ParserException {
        final var matcher = PROPERTY_NAME_PATTERN.matcher(line);
        if (!matcher.find()) {
            return null;
        }
        final var name = matcher.group().toUpperCase();

        // find the boundaries first, so a line without a value is handled before any parameter is checked
        final List<String[]> rawParams = new ArrayList<>();
        var pos = matcher.end();
        while (pos < line.length() && line.charAt(pos) == ';') {
            pos = scanParameter(line, pos + 1, name, lineNo, rawParams);
        }
        if (pos >= line.length() || line.charAt(pos) != ':') {
            // a name and parameters but no ':' value: never build a property with a null value
            if (relaxedParsing) {
                return null;
            }
            throw new ParserException("Missing ':' in property [" + name + "]", lineNo);
        }
        final var value = line.substring(pos + 1);

        final List<Parameter> params = new ArrayList<>();
        for (var raw : rawParams) {
            params.add(buildParameter(raw[0], raw[1], name, lineNo));
        }
        try {
            return buildProperty(name, value, params);
        } catch (RuntimeException e) {
            if (relaxedParsing && hasCause(e, URISyntaxException.class)
                    && ESCAPED_URI_DELIMITER.matcher(value).find()) {
                // some vCard 3.0 exporters escape URI delimiters as if the value were text (e.g. https\://)
                try {
                    return buildProperty(name, ESCAPED_URI_DELIMITER.matcher(value).replaceAll("$1"), params);
                } catch (RuntimeException retry) {
                    e.addSuppressed(retry);
                }
            }
            throw new ParserException("Invalid property [" + name + "]: " + e.getMessage(), lineNo, e);
        }
    }

    private Property buildProperty(final String name, final String value, final List<Parameter> params)
            throws URISyntaxException {
        var propertyBuilder = new PropertyBuilder(vCardBuilderContext.getPropertyFactorySupplier().get());
        propertyBuilder.name(name).value(value);
        params.forEach(propertyBuilder::parameter);
        return propertyBuilder.build();
    }

    private static boolean hasCause(Throwable e, final Class<? extends Throwable> type) {
        for (var cause = e; cause != null; cause = cause.getCause()) {
            if (type.isInstance(cause)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Scans one parameter starting at {@code start} (just after its {@code ;}) and adds its name and raw value to
     * {@code rawParams}. The raw value is kept exactly as written, DQUOTEs included, as ical4j's parameter codec
     * removes them; it is {@code ""} after a bare {@code =} and null where there is no {@code =}.
     *
     * @return the position of the character that ended the parameter ({@code ;}, {@code :} or the end of the line)
     */
    private int scanParameter(final String line, final int start, final String property, final int lineNo,
                              final List<String[]> rawParams) throws ParserException {
        final var length = line.length();
        var pos = start;
        while (pos < length && "=;:".indexOf(line.charAt(pos)) < 0) {
            pos++;
        }
        final var paramName = line.substring(start, pos);
        String rawValue = null;
        if (pos < length && line.charAt(pos) == '=') {
            final var valueStart = ++pos;
            while (true) {
                if (pos < length && line.charAt(pos) == '"') {
                    final var close = line.indexOf('"', pos + 1);
                    if (close >= 0) {
                        pos = close + 1;
                    } else if (!relaxedParsing) {
                        throw new ParserException("Unterminated quoted value in parameter [" + paramName
                                + "] of property [" + property + "]", lineNo);
                    }
                    // relaxed: an unclosed DQUOTE is an ordinary character
                }
                while (pos < length && ",;:".indexOf(line.charAt(pos)) < 0) {
                    pos++;
                }
                if (pos < length && line.charAt(pos) == ',') {
                    pos++;
                } else {
                    break;
                }
            }
            rawValue = line.substring(valueStart, pos);
        }
        rawParams.add(new String[] {paramName, rawValue});
        return pos;
    }

    /**
     * @return a parameter built from its own name and raw value only
     * @throws ParserException where the name is empty, or a parameter factory rejects the value
     */
    private Parameter buildParameter(final String paramName, final String rawValue, final String property,
                                     final int lineNo) throws ParserException {
        if (paramName.isEmpty()) {
            throw new ParserException("Empty parameter name in property [" + property + "]", lineNo);
        }
        try {
            var parameterBuilder = new ParameterBuilder(vCardBuilderContext.getParameterFactorySupplier().get());
            parameterBuilder.name(paramName);
            if (rawValue != null) {
                parameterBuilder.value(rawValue);
            }
            return parameterBuilder.build();
        } catch (RuntimeException e) {
            throw new ParserException("Invalid parameter [" + paramName + "] in property [" + property + "]: "
                    + e.getMessage(), lineNo, e);
        }
    }

    private boolean isExtendedName(String name) {
        return name.startsWith("X-");
    }
}
