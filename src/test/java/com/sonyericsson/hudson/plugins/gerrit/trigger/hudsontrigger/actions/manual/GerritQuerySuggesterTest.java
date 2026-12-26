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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Tests {@link GerritQuerySuggester}.
 */
class GerritQuerySuggesterTest {

    private static final List<String> STATUS_TERMS = List.of(
            "status:open", "status:merged", "status:abandoned", "status:new");

    private static final List<String> IS_TERMS = List.of(
            "is:open", "is:merged", "is:abandoned", "is:closed", "is:mergeable", "is:submittable",
            "is:private", "is:watched", "is:starred", "is:reviewed", "is:owner", "is:reviewer");

    /**
     * Tests that null, empty and whitespace-only queries produce no suggestions.
     */
    @Test
    void testNullOrBlankQuery() {
        List<String> projects = List.of("axelera/bsp");
        assertEquals(List.of(), GerritQuerySuggester.suggest(null, projects));
        assertEquals(List.of(), GerritQuerySuggester.suggest("", projects));
        assertEquals(List.of(), GerritQuerySuggester.suggest("   ", projects));
    }

    /**
     * Tests status value suggestions.
     */
    @Test
    void testStatusValueSuggestions() {
        assertEquals(STATUS_TERMS, GerritQuerySuggester.suggest("status:", List.of()));
        assertEquals(List.of("status:open"), GerritQuerySuggester.suggest("status:op", List.of()));
        assertEquals(List.of("status:abandoned"), GerritQuerySuggester.suggest("status:ab", List.of()));
        assertEquals(List.of(), GerritQuerySuggester.suggest("status:zzz", List.of()));
        assertEquals(List.of(), GerritQuerySuggester.suggest("status:open", List.of()));
    }

    /**
     * Tests is value suggestions.
     */
    @Test
    void testIsValueSuggestions() {
        assertEquals(IS_TERMS, GerritQuerySuggester.suggest("is:", List.of()));
        assertEquals(List.of("is:open", "is:owner"), GerritQuerySuggester.suggest("is:o", List.of()));
        assertEquals(List.of("is:submittable"), GerritQuerySuggester.suggest("is:sub", List.of()));
        assertEquals(List.of(), GerritQuerySuggester.suggest("is:unknown", List.of()));
    }

    /**
     * Tests that partial static operators suggest complete terms, not bare operators.
     */
    @Test
    void testPartialOperatorSuggestsCompleteTerms() {
        assertEquals(STATUS_TERMS, GerritQuerySuggester.suggest("sta", List.of()));
        assertEquals(STATUS_TERMS, GerritQuerySuggester.suggest("s", List.of()));
        assertEquals(IS_TERMS, GerritQuerySuggester.suggest("is", List.of()));
        assertEquals(List.of(), GerritQuerySuggester.suggest("pro", List.of("axelera/bsp")));
        assertEquals(List.of(), GerritQuerySuggester.suggest("project", List.of("axelera/bsp")));
    }

    /**
     * Tests operator key matching is case insensitive while returning normalized terms.
     */
    @Test
    void testCaseInsensitiveKey() {
        assertEquals(List.of("status:open"), GerritQuerySuggester.suggest("STATUS:op", List.of()));
        assertEquals(List.of("is:submittable"), GerritQuerySuggester.suggest("Is:sub", List.of()));
    }

    /**
     * Tests that only the last token of the query is completed.
     */
    @Test
    void testLastTokenOnly() {
        List<String> projects = List.of("axelera/bsp", "other");
        assertEquals(List.of("project:axelera/bsp"),
                GerritQuerySuggester.suggest("status:open project:ax", projects));
        assertEquals(List.of("status:open"),
                GerritQuerySuggester.suggest("project:ax status:op", List.of()));
        assertEquals(List.of("project:axelera/bsp"),
                GerritQuerySuggester.suggest("  status:open   project:ax  ", projects));
    }

    /**
     * Tests that project prefix matches are returned before substring matches.
     */
    @Test
    void testProjectPrefixBeforeSubstring() {
        List<String> projects = List.of("infra/ci", "axelera/bsp", "team/axelera/kernel", "other");
        assertEquals(List.of("project:axelera/bsp", "project:team/axelera/kernel"),
                GerritQuerySuggester.suggest("project:axel", projects));
        assertEquals(List.of("project:axelera/bsp"),
                GerritQuerySuggester.suggest("project:bsp", projects));
    }

    /**
     * Tests that project matching ignores case while preserving the configured project name.
     */
    @Test
    void testProjectCaseInsensitive() {
        List<String> projects = List.of("Axelera/Bsp");
        assertEquals(List.of("project:Axelera/Bsp"),
                GerritQuerySuggester.suggest("project:ax", projects));
        assertEquals(List.of("project:Axelera/Bsp"),
                GerritQuerySuggester.suggest("project:AX", projects));
    }

    /**
     * Tests that an empty project prefix returns the first cached projects.
     */
    @Test
    void testProjectEmptyPrefix() {
        List<String> projects = List.of("a/b", "c/d");
        assertEquals(List.of("project:a/b", "project:c/d"),
                GerritQuerySuggester.suggest("project:", projects));
    }

    /**
     * Tests that a complete project term is not suggested again.
     */
    @Test
    void testProjectExactTermFiltered() {
        List<String> projects = List.of("foo/bar", "foo/bar-baz");
        assertEquals(List.of("project:foo/bar-baz"),
                GerritQuerySuggester.suggest("project:foo/bar", projects));
    }

    /**
     * Tests that the number of suggestions is capped.
     */
    @Test
    void testProjectSuggestionLimit() {
        int count = GerritQuerySuggester.MAX_SUGGESTIONS * 2;
        List<String> projects = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            projects.add("team/project-" + i);
        }
        List<String> suggestions = GerritQuerySuggester.suggest("project:team", projects);
        assertEquals(GerritQuerySuggester.MAX_SUGGESTIONS, suggestions.size());
        assertEquals("project:team/project-0", suggestions.get(0));
        assertEquals("project:team/project-19", suggestions.get(GerritQuerySuggester.MAX_SUGGESTIONS - 1));
    }

    /**
     * Tests that null, empty and duplicate project names are ignored.
     */
    @Test
    void testProjectSuggestionsIgnoreNullAndDuplicates() {
        List<String> projects = Arrays.asList(null, "", "a/b", "a/b");
        assertEquals(List.of("project:a/b"), GerritQuerySuggester.suggest("project:", projects));
    }

    /**
     * Tests that missing project lists produce no project suggestions.
     */
    @Test
    void testMissingProjectList() {
        assertEquals(List.of(), GerritQuerySuggester.suggest("project:ax", null));
        assertEquals(List.of(), GerritQuerySuggester.suggest("project:ax", List.of()));
    }

    /**
     * Tests that a leading negation is preserved on suggestions.
     */
    @Test
    void testNegation() {
        assertEquals(List.of("-status:open"),
                GerritQuerySuggester.suggest("status:open -status:op", List.of()));
        assertEquals(List.of("-is:submittable"),
                GerritQuerySuggester.suggest("-is:sub", List.of()));
        assertEquals(List.of("-project:axelera/bsp"),
                GerritQuerySuggester.suggest("-project:ax", List.of("axelera/bsp")));
        assertEquals(List.of(), GerritQuerySuggester.suggest("-", List.of()));
        assertEquals(List.of(), GerritQuerySuggester.suggest("status:open -", List.of()));
    }

    /**
     * Tests that unknown, quoted and unsupported operators do not produce suggestions or errors.
     */
    @Test
    void testUnknownAndQuotedTokens() {
        assertEquals(List.of(), GerritQuerySuggester.suggest("message:\"fix", List.of()));
        assertEquals(List.of(), GerritQuerySuggester.suggest("foo:bar", List.of()));
        assertEquals(List.of(), GerritQuerySuggester.suggest("branch:main", List.of()));
        assertEquals(List.of(), GerritQuerySuggester.suggest("foo", List.of("foo/bar")));
        assertEquals(List.of(), GerritQuerySuggester.suggest("\"status:op\"", List.of()));
    }

    /**
     * Tests that no suggestion is ever a bare operator.
     */
    @Test
    void testNoBareOperatorSuggestions() {
        List<String> projects = List.of("axelera/bsp");
        List<String> queries = List.of(
                "s", "st", "sta", "status", "status:", "i", "is", "is:",
                "pro", "project", "project:");
        for (String query : queries) {
            for (String suggestion : GerritQuerySuggester.suggest(query, projects)) {
                assertFalse(suggestion.endsWith(":"),
                        "Bare operator suggestion '" + suggestion + "' for query '" + query + "'");
            }
        }
    }
}
