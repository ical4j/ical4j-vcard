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
import net.fortuna.ical4j.util.CompatibilityHints;
import net.fortuna.ical4j.vcard.ParameterFactory;
import net.fortuna.ical4j.vcard.ParameterName;

/**
 * PREF parameter.
 * <p>
 * $Id$
 * <p>
 * Created on: 30/12/2008
 *
 * @author Ben
 */
public final class Pref extends Parameter {

    private static final long serialVersionUID = -6246880477846039737L;

    /**
     * Support for pre-vCard 4.0 PREF parameter.
     */
    public static final Pref PREF = new Pref();

    private final Integer level;

    /**
     * @param value a string representation of a pref parameter value
     */
    public Pref(String value) {
        this(parseLevel(value));
    }

    private static Integer parseLevel(String value) {
        if (value == null) {
            throw new IllegalArgumentException("The PREF parameter requires a value");
        }
        return value.isEmpty() ? null : Integer.valueOf(value);
    }

    /**
     * @param level priority level for the pref parameter
     */
    public Pref(Integer level) {
        super(ParameterName.PREF.toString());
        if (level != null && level <= 0) {
            throw new IllegalArgumentException("The level of preferredness must be a positive integer");
        }
        this.level = level;
    }

    /**
     * Internal constructor.
     */
    private Pref() {
        super(ParameterName.PREF.toString());
        this.level = null;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getValue() {
        if (level != null) {
            return level.toString();
        }
        return null;
    }

    public static class Factory extends Content.Factory implements ParameterFactory<Pref> {
        public Factory() {
            super(ParameterName.PREF.toString());
        }

        /**
         * @param value the parameter value: null for a bare {@code PREF}, or {@code ""} for {@code PREF=}
         * @return a pref parameter. A bare or empty PREF is {@link Pref#PREF} under relaxed parsing, and is rejected
         * otherwise, as it has no level and its output ({@code PREF}) would not re-parse.
         */
        public Pref createParameter(String value) {
            if (value == null || value.isEmpty()) {
                if (CompatibilityHints.isHintEnabled(CompatibilityHints.KEY_RELAXED_PARSING)) {
                    return Pref.PREF;
                }
                throw new IllegalArgumentException("The PREF parameter requires a value");
            }
            return new Pref(value);
        }

        @Override
        public Pref createParameter() {
            return new Pref();
        }
    }
}
