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
package net.fortuna.ical4j.vcard.parameter;

import net.fortuna.ical4j.model.Content;
import net.fortuna.ical4j.model.Parameter;
import net.fortuna.ical4j.vcard.ParameterFactory;
import net.fortuna.ical4j.vcard.ParameterName;
import org.apache.commons.lang3.StringUtils;

import java.util.Locale;

/**
 * LANGUAGE parameter.
 * <p>
 * $Id$
 * <p>
 * Created on 21/08/2008
 *
 * @author Ben
 */
public final class Language extends Parameter {

    /**
     *
     */
    private static final long serialVersionUID = 8762124184853766503L;

    private final Locale locale;

    /**
     * @param value a vCard-compliant string representation
     *              of a language.
     */
    public Language(String value) {
        this(new Locale(requireValue(value)));
    }

    private static String requireValue(String value) {
        if (value == null) {
            throw new IllegalArgumentException("The LANGUAGE parameter requires a value");
        }
        return value;
    }

    /**
     * @param locale the locale for the language
     */
    public Language(Locale locale) {
        super(ParameterName.LANGUAGE.toString());
        this.locale = locale;
    }

    /**
     * @return the locale
     */
    public Locale getLocale() {
        return locale;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getValue() {
        final var b = new StringBuilder();
        b.append(locale.getLanguage());
        if (!StringUtils.isEmpty(locale.getCountry())) {
            b.append('-').append(locale.getCountry());
        }
        if (!StringUtils.isEmpty(locale.getVariant())) {
            b.append('-').append(locale.getVariant());
        }
        return b.toString();
    }

    public static class Factory extends Content.Factory implements ParameterFactory<Language> {
        public Factory() {
            super(ParameterName.LANGUAGE.toString());
        }

        public Language createParameter(String value) {
            return new Language(value);
        }
    }
}
