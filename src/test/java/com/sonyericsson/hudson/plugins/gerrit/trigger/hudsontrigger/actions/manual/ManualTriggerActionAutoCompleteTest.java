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

import com.sonyericsson.hudson.plugins.gerrit.trigger.GerritServer;
import com.sonyericsson.hudson.plugins.gerrit.trigger.PluginImpl;
import com.sonyericsson.hudson.plugins.gerrit.trigger.config.IGerritHudsonTriggerConfig;
import hudson.model.AutoCompletionCandidates;
import jakarta.servlet.http.HttpSession;
import jenkins.model.Jenkins;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kohsuke.stapler.StaplerRequest2;
import org.mockito.MockedStatic;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * Tests {@link ManualTriggerAction#doAutoCompleteQuery(String, String, StaplerRequest2)}
 * and {@link ManualTriggerAction#getSearchHelpUrl(String)}.
 */
class ManualTriggerActionAutoCompleteTest {

    private MockedStatic<Jenkins> jenkinsStatic;
    private Jenkins jenkins;

    /**
     * Sets up a mocked Jenkins instance so the tests run without JenkinsRule.
     */
    @BeforeEach
    void setUp() {
        jenkins = mock(Jenkins.class);
        jenkinsStatic = mockStatic(Jenkins.class);
        jenkinsStatic.when(Jenkins::get).thenReturn(jenkins);
    }

    /**
     * Closes the static Jenkins mock.
     */
    @AfterEach
    void tearDown() {
        jenkinsStatic.close();
    }

    /**
     * Creates a mocked Gerrit server.
     *
     * @param name the server name.
     * @param enabled whether manual trigger is enabled.
     * @param projects the cached project list.
     * @return the mocked server.
     */
    private static GerritServer mockServer(String name, boolean enabled, List<String> projects) {
        GerritServer server = mock(GerritServer.class);
        IGerritHudsonTriggerConfig config = mock(IGerritHudsonTriggerConfig.class);
        when(config.isEnableManualTrigger()).thenReturn(enabled);
        when(server.getConfig()).thenReturn(config);
        when(server.getName()).thenReturn(name);
        when(server.getGerritProjects()).thenReturn(projects);
        return server;
    }

    /**
     * Tests status suggestions for the selected server.
     */
    @Test
    void testStatusSuggestion() {
        GerritServer server = mockServer("testServer", true, List.of());
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(server));
            plugin.when(() -> PluginImpl.getServer_("testServer")).thenReturn(server);

            AutoCompletionCandidates candidates =
                    new ManualTriggerAction().doAutoCompleteQuery("status:op", "testServer", null);

            assertEquals(List.of("status:open"), candidates.getValues());
        }
    }

    /**
     * Tests project suggestions using the selected server's cached project list.
     */
    @Test
    void testProjectSuggestion() {
        GerritServer server = mockServer("testServer", true, List.of("axelera/bsp", "other"));
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(server));
            plugin.when(() -> PluginImpl.getServer_("testServer")).thenReturn(server);

            AutoCompletionCandidates candidates =
                    new ManualTriggerAction().doAutoCompleteQuery("project:ax", "testServer", null);

            assertEquals(List.of("project:axelera/bsp"), candidates.getValues());
        }
    }

    /**
     * Tests that an explicitly selected disabled server produces no suggestions.
     */
    @Test
    void testDisabledServerReturnsNoSuggestions() {
        GerritServer server = mockServer("disabled", false, List.of("axelera/bsp"));
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(server));
            plugin.when(() -> PluginImpl.getServer_("disabled")).thenReturn(server);

            AutoCompletionCandidates candidates =
                    new ManualTriggerAction().doAutoCompleteQuery("project:ax", "disabled", null);

            assertTrue(candidates.getValues().isEmpty());
        }
    }

    /**
     * Tests that an unknown server produces no suggestions.
     */
    @Test
    void testUnknownServerReturnsNoSuggestions() {
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of());

            AutoCompletionCandidates candidates =
                    new ManualTriggerAction().doAutoCompleteQuery("status:", "missing", null);

            assertTrue(candidates.getValues().isEmpty());
        }
    }

    /**
     * Tests fallback to the server stored in the session when none is passed explicitly.
     */
    @Test
    void testSessionSelectedServerFallback() {
        GerritServer server = mockServer("sessionServer", true, List.of());
        StaplerRequest2 request = mock(StaplerRequest2.class);
        HttpSession session = mock(HttpSession.class);
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute("selectedServer")).thenReturn("sessionServer");
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(server));
            plugin.when(() -> PluginImpl.getServer_("sessionServer")).thenReturn(server);

            AutoCompletionCandidates candidates =
                    new ManualTriggerAction().doAutoCompleteQuery("is:sub", null, request);

            assertEquals(List.of("is:submittable"), candidates.getValues());
        }
    }

    /**
     * Tests fallback to the first enabled server when neither server nor session provides one.
     */
    @Test
    void testFirstEnabledServerFallback() {
        GerritServer disabled = mockServer("disabled", false, List.of());
        GerritServer enabled = mockServer("enabled", true, List.of("team/project"));
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(disabled, enabled));
            plugin.when(() -> PluginImpl.getServer_("enabled")).thenReturn(enabled);

            AutoCompletionCandidates candidates =
                    new ManualTriggerAction().doAutoCompleteQuery("project:team", null, null);

            assertEquals(List.of("project:team/project"), candidates.getValues());
        }
    }

    /**
     * Tests that no suggestions are returned when there are no enabled servers.
     */
    @Test
    void testNoEnabledServersReturnsNoSuggestions() {
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of());

            AutoCompletionCandidates candidates =
                    new ManualTriggerAction().doAutoCompleteQuery("status:", null, null);

            assertTrue(candidates.getValues().isEmpty());
        }
    }

    /**
     * Tests that the Jelly helper methods enforce the manual trigger permission.
     */
    @Test
    void testHelpersCheckPermission() {
        doThrow(new AccessDeniedException("denied"))
                .when(jenkins).checkPermission(PluginImpl.MANUAL_TRIGGER);
        ManualTriggerAction action = new ManualTriggerAction();

        assertThrows(AccessDeniedException.class, () -> action.getSearchHelpUrl("testServer"));
        assertThrows(AccessDeniedException.class, () -> action.getSelectedServer(null));
    }

    /**
     * Tests the fallback search documentation URL when no front end URL is available.
     */
    @Test
    void testSearchHelpUrlFallback() {
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of());

            assertEquals("https://gerrit-review.googlesource.com/Documentation/user-search.html",
                    new ManualTriggerAction().getSearchHelpUrl(null));
        }
    }

    /**
     * Tests that the search documentation URL is derived from the server's front end URL.
     */
    @Test
    void testSearchHelpUrlFromServer() {
        GerritServer server = mockServer("testServer", true, List.of());
        when(server.getConfig().getGerritFrontEndUrl()).thenReturn("https://gerrit.example.com/");
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("testServer")).thenReturn(server);

            assertEquals("https://gerrit.example.com/Documentation/user-search.html",
                    new ManualTriggerAction().getSearchHelpUrl("testServer"));
        }
    }
}
