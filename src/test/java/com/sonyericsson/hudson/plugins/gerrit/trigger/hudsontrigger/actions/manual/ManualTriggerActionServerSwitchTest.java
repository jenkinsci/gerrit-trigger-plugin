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
import com.sonyericsson.hudson.plugins.gerrit.trigger.Messages;
import com.sonyericsson.hudson.plugins.gerrit.trigger.PluginImpl;
import com.sonyericsson.hudson.plugins.gerrit.trigger.config.IGerritHudsonTriggerConfig;
import com.sonyericsson.hudson.plugins.gerrit.trigger.events.ManualPatchsetCreated;
import com.sonyericsson.hudson.plugins.gerrit.trigger.mock.Setup;
import com.sonymobile.tools.gerrit.gerritevents.GerritQueryHandler;
import jakarta.servlet.http.HttpSession;
import jenkins.model.Jenkins;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kohsuke.stapler.StaplerRequest2;
import org.kohsuke.stapler.StaplerResponse2;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.security.core.Authentication;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests server selection state, search result ownership and build guards in {@link ManualTriggerAction}.
 */
class ManualTriggerActionServerSwitchTest {

    private MockedStatic<Jenkins> jenkinsStatic;

    /**
     * Sets up a mocked Jenkins instance so the tests run without JenkinsRule.
     */
    @BeforeEach
    void setUp() {
        Jenkins jenkins = mock(Jenkins.class);
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("testUser");
        jenkinsStatic = mockStatic(Jenkins.class);
        jenkinsStatic.when(Jenkins::get).thenReturn(jenkins);
        jenkinsStatic.when(Jenkins::getAuthentication2).thenReturn(authentication);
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
     * @return the mocked server.
     */
    private static GerritServer mockServer(String name, boolean enabled) {
        GerritServer server = mock(GerritServer.class);
        IGerritHudsonTriggerConfig config = mock(IGerritHudsonTriggerConfig.class);
        when(config.isEnableManualTrigger()).thenReturn(enabled);
        when(server.getConfig()).thenReturn(config);
        when(server.getName()).thenReturn(name);
        return server;
    }

    /**
     * Creates a mocked HTTP session backed by the given attribute map.
     *
     * @param attributes the session attribute map.
     * @return the mocked session.
     */
    private static HttpSession mockSession(Map<String, Object> attributes) {
        HttpSession session = mock(HttpSession.class);
        when(session.getAttribute(anyString()))
                .thenAnswer(invocation -> attributes.get(invocation.getArgument(0)));
        doAnswer(invocation -> {
            attributes.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(session).setAttribute(anyString(), any());
        doAnswer(invocation -> {
            attributes.remove(invocation.getArgument(0));
            return null;
        }).when(session).removeAttribute(anyString());
        return session;
    }

    /**
     * Creates a mocked stapler request bound to the given session.
     *
     * @param session the session.
     * @return the mocked request.
     */
    private static StaplerRequest2 mockRequest(HttpSession session) {
        StaplerRequest2 request = mock(StaplerRequest2.class);
        when(request.getSession()).thenReturn(session);
        when(request.getSession(true)).thenReturn(session);
        when(request.getSession(false)).thenReturn(session);
        return request;
    }

    /**
     * Creates a search result list containing one JSON object.
     *
     * @return the result list.
     */
    private static List<JSONObject> singleResult() {
        List<JSONObject> result = new ArrayList<>();
        result.add(new JSONObject());
        return result;
    }

    /**
     * Creates a change JSON with one patch set, as returned from a search result.
     *
     * @param changeId the change id.
     * @param changeNumber the change number.
     * @param patchNumber the patch number.
     * @param revision the patch revision.
     * @return the change JSON.
     */
    private static JSONObject changeWithPatch(String changeId, String changeNumber,
                                              String patchNumber, String revision) {
        JSONObject event = Setup.createPatchsetCreatedJson();
        JSONObject change = event.getJSONObject("change");
        JSONObject patch = event.getJSONObject("patchSet");
        change.put("id", changeId);
        change.put("number", changeNumber);
        patch.put("number", patchNumber);
        patch.put("revision", revision);
        JSONArray patchSets = new JSONArray();
        patchSets.add(patch);
        change.put("patchSets", patchSets);
        return change;
    }

    /**
     * Creates a search result with two changes and one patch set each.
     *
     * @return the result list.
     */
    private static List<JSONObject> twoRowResult() {
        List<JSONObject> result = new ArrayList<>();
        result.add(changeWithPatch("Ichange1", "1000", "1", "1111111111111111"));
        result.add(changeWithPatch("Ichange2", "2000", "2", "2222222222222222"));
        return result;
    }

    /**
     * Creates the row id for the first patch set of a change.
     *
     * @param change the change JSON.
     * @return the row id.
     */
    private static String rowId(JSONObject change) {
        return new ManualTriggerAction().generateTheId(
                change, change.getJSONArray("patchSets").getJSONObject(0));
    }

    /**
     * Creates an action with a matching event listener stubbed for build selection tests.
     *
     * @return the action.
     */
    private static ManualTriggerAction actionWithListener() {
        ManualTriggerAction action = spy(new ManualTriggerAction());
        doReturn(true).when(action).hasEventListenerFor(any(ManualPatchsetCreated.class));
        return action;
    }

    /**
     * Prepares session attributes for a build test with the given result.
     *
     * @param attributes the session attribute map.
     * @param result the search result.
     */
    private static void prepareBuildSession(Map<String, Object> attributes, List<JSONObject> result) {
        attributes.put("selectedServer", "serverA");
        attributes.put("result", result);
        attributes.put("result_server", "serverA");
    }

    /**
     * Tests that the selected server falls back to the first enabled server when the stored one is disabled.
     */
    @Test
    void testGetSelectedServerResolvesStoredOrFirstEnabled() {
        GerritServer disabled = mockServer("disabledServer", false);
        GerritServer enabled = mockServer("enabledServer", true);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("selectedServer", "disabledServer");
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(disabled, enabled));
            plugin.when(() -> PluginImpl.getServer_("disabledServer")).thenReturn(disabled);
            plugin.when(() -> PluginImpl.getServer_("enabledServer")).thenReturn(enabled);
            ManualTriggerAction action = new ManualTriggerAction();

            assertEquals("enabledServer", action.getSelectedServer(request));

            attributes.put("selectedServer", "enabledServer");
            assertEquals("enabledServer", action.getSelectedServer(request));
        }
    }

    /**
     * Tests that switching server clears stale state when no query was submitted yet.
     */
    @Test
    void testSelectServerClearsStateWithoutPreviousSearch() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        GerritServer serverB = mockServer("serverB", true);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("selectedServer", "serverA");
        attributes.put("result", singleResult());
        attributes.put("result_server", "serverA");
        attributes.put("trigger_monitor", new Object());
        attributes.put("error_search", new RuntimeException("old"));
        attributes.put("error_build", "old build error");
        attributes.put("error_server", "old server error");
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(serverA, serverB));
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);
            plugin.when(() -> PluginImpl.getServer_("serverB")).thenReturn(serverB);

            new ManualTriggerAction().doSelectServer("serverB", request, response);
        }

        assertEquals("serverB", attributes.get("selectedServer"));
        assertNull(attributes.get("result"));
        assertNull(attributes.get("result_server"));
        assertNull(attributes.get("trigger_monitor"));
        assertNull(attributes.get("error_search"));
        assertNull(attributes.get("error_build"));
        assertNull(attributes.get("error_server"));
        assertNull(attributes.get("queryString"));
        verify(serverB, never()).getQueryHandler();
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that switching server auto re-runs the last submitted query on the new server.
     */
    @Test
    void testSelectServerAutoRerunsLastQuery() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        GerritServer serverB = mockServer("serverB", true);
        GerritQueryHandler handlerB = mock(GerritQueryHandler.class);
        List<JSONObject> newResult = singleResult();
        when(handlerB.queryJava(eq("status:open project:axelera/bsp"), eq(true), eq(true), eq(false), eq(true)))
                .thenReturn(newResult);
        when(serverB.getQueryHandler()).thenReturn(handlerB);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("selectedServer", "serverA");
        attributes.put("queryString", "status:open project:axelera/bsp");
        attributes.put("allPatchSets", true);
        attributes.put("result", singleResult());
        attributes.put("result_server", "serverA");
        attributes.put("trigger_monitor", new Object());
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(serverA, serverB));
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);
            plugin.when(() -> PluginImpl.getServer_("serverB")).thenReturn(serverB);

            new ManualTriggerAction().doSelectServer("serverB", request, response);
        }

        assertEquals("serverB", attributes.get("selectedServer"));
        assertEquals("status:open project:axelera/bsp", attributes.get("queryString"));
        assertEquals(Boolean.TRUE, attributes.get("allPatchSets"));
        assertSame(newResult, attributes.get("result"));
        assertEquals("serverB", attributes.get("result_server"));
        assertNull(attributes.get("trigger_monitor"));
        assertNull(attributes.get("error_search"));
        verify(handlerB).queryJava("status:open project:axelera/bsp", true, true, false, true);
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that auto re-run failure records a search error for the new server.
     */
    @Test
    void testSelectServerAutoRerunFailureRecordsSearchError() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        GerritServer serverB = mockServer("serverB", true);
        GerritQueryHandler handlerB = mock(GerritQueryHandler.class);
        when(handlerB.queryJava(eq("status:open"), eq(false), eq(true), eq(false), eq(true)))
                .thenThrow(new RuntimeException("query failed"));
        when(serverB.getQueryHandler()).thenReturn(handlerB);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("selectedServer", "serverA");
        attributes.put("queryString", "status:open");
        attributes.put("allPatchSets", false);
        attributes.put("result", singleResult());
        attributes.put("result_server", "serverA");
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(serverA, serverB));
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);
            plugin.when(() -> PluginImpl.getServer_("serverB")).thenReturn(serverB);

            new ManualTriggerAction().doSelectServer("serverB", request, response);
        }

        assertEquals("serverB", attributes.get("selectedServer"));
        assertEquals("status:open", attributes.get("queryString"));
        assertEquals(Boolean.FALSE, attributes.get("allPatchSets"));
        assertNull(attributes.get("result"));
        assertNull(attributes.get("result_server"));
        assertNotNull(attributes.get("error_search"));
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that selecting the current server keeps results and clears only the server error.
     */
    @Test
    void testSelectSameServerKeepsState() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        Map<String, Object> attributes = new HashMap<>();
        List<JSONObject> result = singleResult();
        Object monitor = new Object();
        attributes.put("selectedServer", "serverA");
        attributes.put("result", result);
        attributes.put("result_server", "serverA");
        attributes.put("trigger_monitor", monitor);
        attributes.put("error_server", "old error");
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(serverA));
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            new ManualTriggerAction().doSelectServer("serverA", request, response);
        }

        assertEquals("serverA", attributes.get("selectedServer"));
        assertSame(result, attributes.get("result"));
        assertEquals("serverA", attributes.get("result_server"));
        assertSame(monitor, attributes.get("trigger_monitor"));
        assertNull(attributes.get("error_server"));
        verify(serverA, never()).getQueryHandler();
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that a disabled server is rejected without touching the current state.
     */
    @Test
    void testSelectDisabledServerShowsErrorAndKeepsState() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        GerritServer disabled = mockServer("disabledServer", false);
        Map<String, Object> attributes = new HashMap<>();
        List<JSONObject> result = singleResult();
        Object monitor = new Object();
        attributes.put("selectedServer", "serverA");
        attributes.put("result", result);
        attributes.put("result_server", "serverA");
        attributes.put("trigger_monitor", monitor);
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(List.of(serverA, disabled));
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);
            plugin.when(() -> PluginImpl.getServer_("disabledServer")).thenReturn(disabled);

            new ManualTriggerAction().doSelectServer("disabledServer", request, response);
        }

        assertEquals("serverA", attributes.get("selectedServer"));
        assertSame(result, attributes.get("result"));
        assertEquals("serverA", attributes.get("result_server"));
        assertSame(monitor, attributes.get("trigger_monitor"));
        assertEquals(Messages.ErrorServerNotEnabled(), attributes.get("error_server"));
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that an invalid explicit server does not overwrite valid session state during a search.
     */
    @Test
    void testDoGerritSearchRejectsInvalidServerWithoutStateChange() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        Map<String, Object> attributes = new HashMap<>();
        List<JSONObject> oldResult = singleResult();
        attributes.put("selectedServer", "serverA");
        attributes.put("result", oldResult);
        attributes.put("result_server", "serverA");
        attributes.put("queryString", "old query");
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);
            plugin.when(() -> PluginImpl.getServer_("missing")).thenReturn(null);

            new ManualTriggerAction().doGerritSearch("status:open", "missing", false, request, response);
        }

        assertEquals("serverA", attributes.get("selectedServer"));
        assertSame(oldResult, attributes.get("result"));
        assertEquals("serverA", attributes.get("result_server"));
        assertEquals("old query", attributes.get("queryString"));
        assertEquals(Messages.ErrorServerNotEnabled(), attributes.get("error_server"));
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that a successful search stores the server that produced the result.
     */
    @Test
    void testDoGerritSearchTagsResultWithServer() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        GerritQueryHandler handler = mock(GerritQueryHandler.class);
        List<JSONObject> expected = singleResult();
        when(handler.queryJava(eq("status:op"), eq(false), eq(true), eq(false), eq(true)))
                .thenReturn(expected);
        when(serverA.getQueryHandler()).thenReturn(handler);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("selectedServer", "serverA");
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            new ManualTriggerAction().doGerritSearch("status:op", null, false, request, response);
        }

        assertEquals("serverA", attributes.get("selectedServer"));
        assertEquals("status:op", attributes.get("queryString"));
        assertEquals(Boolean.FALSE, attributes.get("allPatchSets"));
        assertSame(expected, attributes.get("result"));
        assertEquals("serverA", attributes.get("result_server"));
        assertNull(attributes.get("error_search"));
        verify(response).sendRedirect2(".");
        verify(handler).queryJava("status:op", false, true, false, true);
    }

    /**
     * Tests that a missing query handler records a search error instead of throwing.
     *
     * @throws Exception if so.
     */
    @Test
    void testDoGerritSearchStoresErrorWhenHandlerMissing() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        when(serverA.getQueryHandler()).thenReturn(null);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("selectedServer", "serverA");
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            new ManualTriggerAction().doGerritSearch("status:open", null, false, request, response);
        }

        assertEquals(Messages.ErrorServerNotEnabled(), attributes.get("error_search"));
        assertNull(attributes.get("result"));
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that build rejects results that belong to a different server.
     */
    @Test
    void testDoBuildRejectsOutdatedResults() throws Exception {
        GerritServer serverB = mockServer("serverB", true);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("selectedServer", "serverB");
        attributes.put("result", singleResult());
        attributes.put("result_server", "serverA");
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverB")).thenReturn(serverB);

            actionWithListener().doBuild("someId[]", request, response);
        }

        assertEquals(Messages.ErrorSearchResultsOutdated(), attributes.get("error_build"));
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that build rejects a missing result instead of failing with a null result.
     */
    @Test
    void testDoBuildRejectsMissingResults() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("selectedServer", "serverA");
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            actionWithListener().doBuild("someId[]", request, response);
        }

        assertEquals(Messages.ErrorSearchResultsOutdated(), attributes.get("error_build"));
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that bulk build uses the selectedRow checkbox values.
     */
    @Test
    void testDoBuildUsesSelectedRowCheckboxes() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        List<JSONObject> result = twoRowResult();
        String firstRow = rowId(result.get(0));
        String secondRow = rowId(result.get(1));
        Map<String, Object> attributes = new HashMap<>();
        prepareBuildSession(attributes, result);
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        when(request.getParameterValues("selectedRow")).thenReturn(new String[] {firstRow, secondRow});
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            actionWithListener().doBuild(null, request, response);
        }

        ArgumentCaptor<ManualPatchsetCreated> captor = ArgumentCaptor.forClass(ManualPatchsetCreated.class);
        verify(serverA, times(2)).triggerEvent(captor.capture());
        List<ManualPatchsetCreated> events = captor.getAllValues();
        assertEquals("1000", events.get(0).getChange().getNumber());
        assertEquals("2000", events.get(1).getChange().getNumber());
        TriggerMonitor monitor = (TriggerMonitor)attributes.get("trigger_monitor");
        assertNotNull(monitor);
        assertEquals(2, monitor.getEvents().size());
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that a per-row selectedIds button takes precedence over checked rows.
     */
    @Test
    void testDoBuildRowButtonTakesPrecedenceOverCheckedRows() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        List<JSONObject> result = twoRowResult();
        String firstRow = rowId(result.get(0));
        String secondRow = rowId(result.get(1));
        Map<String, Object> attributes = new HashMap<>();
        prepareBuildSession(attributes, result);
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        when(request.getParameterValues("selectedRow")).thenReturn(new String[] {secondRow});
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            actionWithListener().doBuild(firstRow, request, response);
        }

        ArgumentCaptor<ManualPatchsetCreated> captor = ArgumentCaptor.forClass(ManualPatchsetCreated.class);
        verify(serverA).triggerEvent(captor.capture());
        assertEquals("1000", captor.getValue().getChange().getNumber());
        TriggerMonitor monitor = (TriggerMonitor)attributes.get("trigger_monitor");
        assertNotNull(monitor);
        assertEquals(1, monitor.getEvents().size());
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that legacy []-delimited selectedIds values are still supported.
     */
    @Test
    void testDoBuildSupportsLegacySelectedIds() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        List<JSONObject> result = twoRowResult();
        String firstRow = rowId(result.get(0));
        String secondRow = rowId(result.get(1));
        Map<String, Object> attributes = new HashMap<>();
        prepareBuildSession(attributes, result);
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            actionWithListener().doBuild(firstRow + "[]" + secondRow, request, response);
        }

        verify(serverA, times(2)).triggerEvent(any(ManualPatchsetCreated.class));
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that duplicate and blank selectedRow values are normalized.
     */
    @Test
    void testDoBuildDeduplicatesAndIgnoresBlankRows() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        List<JSONObject> result = twoRowResult();
        String firstRow = rowId(result.get(0));
        Map<String, Object> attributes = new HashMap<>();
        prepareBuildSession(attributes, result);
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        when(request.getParameterValues("selectedRow"))
                .thenReturn(new String[] {firstRow, firstRow, "  ", ""});
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            actionWithListener().doBuild(null, request, response);
        }

        verify(serverA).triggerEvent(any(ManualPatchsetCreated.class));
        TriggerMonitor monitor = (TriggerMonitor)attributes.get("trigger_monitor");
        assertNotNull(monitor);
        assertEquals(1, monitor.getEvents().size());
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that build rejects a row with no registered job event listener.
     *
     * @throws Exception if so.
     */
    @Test
    void testDoBuildRejectsRowWithoutListener() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        List<JSONObject> result = twoRowResult();
        String firstRow = rowId(result.get(0));
        Map<String, Object> attributes = new HashMap<>();
        prepareBuildSession(attributes, result);
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            new ManualTriggerAction().doBuild(firstRow, request, response);
        }

        assertEquals(Messages.ErrorNoListenerForPatchSet(), attributes.get("error_build"));
        verify(serverA, never()).triggerEvent(any(ManualPatchsetCreated.class));
        verify(response).sendRedirect2(".");
    }

    /**
     * Tests that a selection containing only blank values reports an error without triggering anything.
     */
    @Test
    void testDoBuildRejectsBlankSelection() throws Exception {
        GerritServer serverA = mockServer("serverA", true);
        Map<String, Object> attributes = new HashMap<>();
        prepareBuildSession(attributes, twoRowResult());
        HttpSession session = mockSession(attributes);
        StaplerRequest2 request = mockRequest(session);
        when(request.getParameterValues("selectedRow")).thenReturn(new String[] {"", "   "});
        StaplerResponse2 response = mock(StaplerResponse2.class);
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(() -> PluginImpl.getServer_("serverA")).thenReturn(serverA);

            actionWithListener().doBuild(null, request, response);
        }

        assertEquals(Messages.ErrorSelectSomethingToBuild(), attributes.get("error_build"));
        verify(serverA, never()).triggerEvent(any());
        verify(response).sendRedirect2(".");
    }
}
