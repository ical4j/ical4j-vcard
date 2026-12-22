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

package net.fortuna.ical4j.vcard.fuzz;

import net.fortuna.ical4j.model.Parameter;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.vcard.Entity;
import net.fortuna.ical4j.vcard.VCard;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * A deep comparison of two vCards: the entity count, then for each entity its properties in order (name, group
 * prefix, decoded value, parameters in order). Returns where they first differ, or null. A copy, for entities, of
 * ical4j's {@code Diff}.
 */
public final class Diff {

    private Diff() {
    }

    public static String cards(VCard a, VCard b) {
        List<Entity> x = a.getEntities();
        List<Entity> y = b.getEntities();
        if (x.size() != y.size()) {
            return x.size() + " entities vs " + y.size();
        }
        for (int i = 0; i < x.size(); i++) {
            String d = properties(x.get(i).getProperties(), y.get(i).getProperties(), "VCARD[" + i + "]");
            if (d != null) {
                return d;
            }
        }
        return null;
    }

    private static String names(List<Property> properties) {
        return properties.stream().map(Diff::fullName).collect(Collectors.joining(",", "[", "]"));
    }

    static String fullName(Property p) {
        return p.getPrefix() != null ? p.getPrefix() + "." + p.getName() : p.getName();
    }

    public static String properties(List<Property> a, List<Property> b, String where) {
        if (a.size() != b.size()) {
            return where + ": " + a.size() + " properties " + names(a) + " vs " + b.size() + " " + names(b);
        }
        for (int i = 0; i < a.size(); i++) {
            String d = property(a.get(i), b.get(i), where + "/" + i);
            if (d != null) {
                return d;
            }
        }
        return null;
    }

    public static String property(Property p, Property q, String where) {
        String at = where + ":" + fullName(p);
        if (!p.getName().equalsIgnoreCase(q.getName())) {
            return where + ": property " + p.getName() + " became " + q.getName();
        }
        if (!equalsIgnoreCase(p.getPrefix(), q.getPrefix())) {
            return at + ": group " + p.getPrefix() + " became " + q.getPrefix();
        }
        if (!Objects.equals(p.getValue(), q.getValue())) {
            return at + ": value [" + VCards.abbreviate(p.getValue(), 200) + "] became ["
                    + VCards.abbreviate(q.getValue(), 200) + "]";
        }
        List<Parameter> x = p.getParameters();
        List<Parameter> y = q.getParameters();
        if (x.size() != y.size()) {
            return at + ": " + x.size() + " parameters " + params(x) + " vs " + y.size() + " " + params(y);
        }
        for (int i = 0; i < x.size(); i++) {
            Parameter m = x.get(i);
            Parameter n = y.get(i);
            if (!m.getName().equalsIgnoreCase(n.getName()) || !Objects.equals(m.getValue(), n.getValue())) {
                return at + ": parameter " + i + " " + param(m) + " became " + param(n);
            }
        }
        return null;
    }

    private static boolean equalsIgnoreCase(String a, String b) {
        return a == null ? b == null : a.equalsIgnoreCase(b);
    }

    static String param(Parameter p) {
        return p.getName() + "=[" + VCards.abbreviate(p.getValue(), 100) + "]";
    }

    static String params(List<Parameter> parameters) {
        return parameters.stream().map(Diff::param).collect(Collectors.joining(";", "[", "]"));
    }
}
