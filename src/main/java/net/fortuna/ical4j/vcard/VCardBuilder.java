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
    
//    private static final Pattern PROPERTY_NAME_PATTERN = Pattern.compile("^\\w*\\.?\\w*(?=[;:])");
    /**
     * This is supposed to cover following cases
     */
    static final Pattern PROPERTY_NAME_PATTERN = Pattern.compile(
       "^(([a-zA-Z-\\d]+\\.)?[a-zA-Z]+(?=[;:]))|" +
        "(([a-zA-Z-\\d]+\\.)?[Xx]-[a-zA-Z-]+(?=[;:]))");
    
    private static final Pattern PROPERTY_VALUE_PATTERN = Pattern.compile("(?<=[:]).*$");

    private static final Pattern PARAMETERS_PATTERN = Pattern.compile("(?<=[;])[^:]*(?=[:])");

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
                Property property;
                try {
                    property = parseProperty(line, totalLineNo);
                } catch (URISyntaxException e) {
                    throw new ParserException("Error parsing line", totalLineNo, e);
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
     * @param line an unfolded content line
     * @param lineNo the line number, for error reporting
     * @return a property instance, or null where the line is skipped (no property name, or, under relaxed parsing,
     * no value)
     * @throws URISyntaxException where a property value is an invalid URI
     * @throws ParserException where the line has no value (strict parsing), a parameter has an empty name, or a
     * property or parameter factory rejects its value
     */
    private Property parseProperty(final String line, final int lineNo) throws URISyntaxException, ParserException {
        var matcher = PROPERTY_NAME_PATTERN.matcher(line);
        if (!matcher.find()) {
            return null;
        }
        final var name = matcher.group().toUpperCase();
        matcher = PROPERTY_VALUE_PATTERN.matcher(line);
        if (!matcher.find()) {
            // a name and parameters but no ':' value: never build a property with a null value
            if (relaxedParsing) {
                return null;
            }
            throw new ParserException("Missing ':' in property [" + name + "]", lineNo);
        }
        final var value = matcher.group(0);
        final var params = parseParameters(line, name, lineNo);
        try {
            var propertyBuilder = new PropertyBuilder(vCardBuilderContext.getPropertyFactorySupplier().get());
            propertyBuilder.name(name).value(value);
            params.forEach(propertyBuilder::parameter);
            return propertyBuilder.build();
        } catch (RuntimeException e) {
            throw new ParserException("Invalid property [" + name + "]: " + e.getMessage(), lineNo, e);
        }
    }

    private boolean isExtendedName(String name) {
        return name.startsWith("X-");
    }

    /**
     * @param line an unfolded content line
     * @param property the property name, for error reporting
     * @param lineNo the line number, for error reporting
     * @return the parameters of the line
     * @throws ParserException where a parameter has an empty name, or a parameter factory rejects its value
     */
    private List<Parameter> parseParameters(final String line, final String property, final int lineNo)
            throws ParserException {
        final List<Parameter> parameters = new ArrayList<>();
        final var matcher = PARAMETERS_PATTERN.matcher(line);
        if (matcher.find()) {
            var parameterBuilder = new ParameterBuilder(
                    vCardBuilderContext.getParameterFactorySupplier().get());

            final var params = matcher.group().split(";");
            for (var param : params) {
                final var vals = param.split("=");
                if (vals.length == 0 || vals[0].isEmpty()) {
                    throw new ParserException("Empty parameter name in property [" + property + "]", lineNo);
                }
                try {
                    parameterBuilder.name(vals[0]);
                    if (vals.length > 1) {
                        parameterBuilder.value(vals[1]);
                    }
                    parameters.add(parameterBuilder.build());
                } catch (RuntimeException e) {
                    throw new ParserException("Invalid parameter [" + vals[0] + "] in property [" + property + "]: "
                            + e.getMessage(), lineNo, e);
                }
            }
        }
        return parameters;
    }
}
