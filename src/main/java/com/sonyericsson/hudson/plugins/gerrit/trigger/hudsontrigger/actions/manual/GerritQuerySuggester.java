/*
 * The MIT License
 *
 * Copyright (c) 2026 Amarula Solutions. All rights reserved.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.actions.manual;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Generates auto-completion suggestions for Gerrit search query strings.
 *
 * <p>Suggestions are always complete search terms, for example {@code status:open} or
 * {@code project:my/project}, because Jenkins' textbox auto-completion appends a
 * delimiter after the selected suggestion.</p>
 */
final class GerritQuerySuggester {

    /**
     * Maximum number of suggestions returned for a query.
     */
    static final int MAX_SUGGESTIONS = 20;

    private static final String STATUS_KEY = "status";
    private static final String IS_KEY = "is";
    private static final String PROJECT_KEY = "project";
    private static final String PROJECT_PREFIX = PROJECT_KEY + ":";

    private static final List<String> STATUS_VALUES = List.of(
            "open", "merged", "abandoned", "new");

    private static final List<String> IS_VALUES = List.of(
            "open", "merged", "abandoned", "closed", "mergeable", "submittable",
            "private", "watched", "starred", "reviewed", "owner", "reviewer");

    private static final List<String> STATIC_TERMS = createStaticTerms();

    private GerritQuerySuggester() {
    }

    /**
     * Builds the complete terms that do not depend on the server configuration.
     *
     * @return the static complete terms.
     */
    private static List<String> createStaticTerms() {
        List<String> terms = new ArrayList<>();
        for (String value : STATUS_VALUES) {
            terms.add(STATUS_KEY + ":" + value);
        }
        for (String value : IS_VALUES) {
            terms.add(IS_KEY + ":" + value);
        }
        return List.copyOf(terms);
    }

    /**
     * Suggests completions for the last term of a Gerrit search query.
     *
     * @param query the current query text.
     * @param projects the cached Gerrit project names used to complete {@code project:} terms.
     * @return the suggested complete terms, at most {@link #MAX_SUGGESTIONS}.
     */
    static List<String> suggest(String query, List<String> projects) {
        if (query == null) {
            return List.of();
        }
        String trimmedQuery = query.trim();
        if (trimmedQuery.isEmpty()) {
            return List.of();
        }
        int lastSpace = trimmedQuery.lastIndexOf(' ');
        String token = trimmedQuery.substring(lastSpace + 1);
        if (token.isEmpty()) {
            return List.of();
        }
        String negation = "";
        String term = token;
        if (term.startsWith("-")) {
            negation = "-";
            term = term.substring(1);
            if (term.isEmpty()) {
                return List.of();
            }
        }
        List<String> suggestions = suggestTerm(term, projects);
        if (suggestions.isEmpty()) {
            return List.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String suggestion : suggestions) {
            if (suggestion.equals(term)) {
                continue;
            }
            result.add(negation + suggestion);
            if (result.size() >= MAX_SUGGESTIONS) {
                break;
            }
        }
        return List.copyOf(result);
    }

    /**
     * Suggests completions for a single query term.
     *
     * @param term the current term without negation prefix.
     * @param projects the cached Gerrit project names.
     * @return the suggested complete terms without negation prefix.
     */
    private static List<String> suggestTerm(String term, List<String> projects) {
        int colon = term.indexOf(':');
        if (colon < 0) {
            return suggestStaticTerms(term);
        }
        String key = term.substring(0, colon).toLowerCase(Locale.ROOT);
        String prefix = term.substring(colon + 1);
        switch (key) {
            case STATUS_KEY:
                return suggestValues(STATUS_KEY, STATUS_VALUES, prefix);
            case IS_KEY:
                return suggestValues(IS_KEY, IS_VALUES, prefix);
            case PROJECT_KEY:
                return suggestProjects(prefix, projects);
            default:
                return List.of();
        }
    }

    /**
     * Suggests static complete terms that start with the typed text.
     *
     * @param typed the typed term without a colon.
     * @return the matching complete terms.
     */
    private static List<String> suggestStaticTerms(String typed) {
        String lowerTyped = typed.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String term : STATIC_TERMS) {
            if (term.startsWith(lowerTyped)) {
                result.add(term);
                if (result.size() >= MAX_SUGGESTIONS) {
                    break;
                }
            }
        }
        return result;
    }

    /**
     * Suggests complete terms for a key with a fixed set of values.
     *
     * @param key the normalized query key.
     * @param values the possible values for the key.
     * @param prefix the typed value prefix.
     * @return the matching complete terms.
     */
    private static List<String> suggestValues(String key, List<String> values, String prefix) {
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value.startsWith(lowerPrefix)) {
                result.add(key + ":" + value);
            }
        }
        return result;
    }

    /**
     * Suggests complete {@code project:} terms from the cached project list.
     * Prefix matches are returned before substring matches.
     *
     * @param prefix the typed project name prefix.
     * @param projects the cached Gerrit project names.
     * @return the matching complete terms.
     */
    private static List<String> suggestProjects(String prefix, List<String> projects) {
        if (projects == null || projects.isEmpty()) {
            return List.of();
        }
        Set<String> matches = new LinkedHashSet<>();
        if (prefix.isEmpty()) {
            for (String project : projects) {
                addProject(matches, project);
                if (matches.size() >= MAX_SUGGESTIONS) {
                    break;
                }
            }
            return List.copyOf(matches);
        }
        for (String project : projects) {
            if (project != null && project.regionMatches(true, 0, prefix, 0, prefix.length())) {
                addProject(matches, project);
                if (matches.size() >= MAX_SUGGESTIONS) {
                    break;
                }
            }
        }
        if (matches.size() < MAX_SUGGESTIONS) {
            for (String project : projects) {
                if (project == null) {
                    continue;
                }
                if (!matches.contains(PROJECT_PREFIX + project) && containsIgnoreCase(project, prefix)) {
                    addProject(matches, project);
                    if (matches.size() >= MAX_SUGGESTIONS) {
                        break;
                    }
                }
            }
        }
        return List.copyOf(matches);
    }

    /**
     * Adds a non-empty project name to the suggestions as a complete term.
     *
     * @param matches the suggestion set.
     * @param project the project name.
     */
    private static void addProject(Set<String> matches, String project) {
        if (project != null && !project.isEmpty()) {
            matches.add(PROJECT_PREFIX + project);
        }
    }

    /**
     * Checks whether a string contains another string, ignoring case.
     *
     * @param value the string to search in.
     * @param needle the non-empty string to search for.
     * @return true if {@code value} contains {@code needle}, ignoring case.
     */
    private static boolean containsIgnoreCase(String value, String needle) {
        int max = value.length() - needle.length();
        for (int i = 0; i <= max; i++) {
            if (value.regionMatches(true, i, needle, 0, needle.length())) {
                return true;
            }
        }
        return false;
    }
}
