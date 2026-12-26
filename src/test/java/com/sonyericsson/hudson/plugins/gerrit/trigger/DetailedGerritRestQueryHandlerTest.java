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
package com.sonyericsson.hudson.plugins.gerrit.trigger;

import com.sonyericsson.hudson.plugins.gerrit.trigger.config.IGerritHudsonTriggerConfig;
import com.sun.net.httpserver.HttpServer;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

//CS IGNORE MagicNumber FOR NEXT 250 LINES. REASON: Test-data.

/**
 * Tests {@link DetailedGerritRestQueryHandler}.
 */
class DetailedGerritRestQueryHandlerTest {

    private static final String PLAIN_CHANGE = """
            {
              "_number": 48643,
              "change_id": "I1234567890",
              "project": "amarula-app/travel-smart",
              "branch": "master",
              "subject": "Add design tokens",
              "status": "NEW",
              "owner": {"name": "Ronnie Otieno"},
              "updated": "2026-12-26 14:01:00.000000000",
              "current_revision": "5e897e70abcdef",
              "revisions": {
                "5e897e70abcdef": {
                  "_number": 5,
                  "ref": "refs/changes/43/48643/5",
                  "created": "2026-12-26 14:01:00.000000000",
                  "uploader": {"name": "Ronnie Otieno"}
                }
              }
            }""";

    private static final String DETAILED_CHANGE = """
            {
              "_number": 48643,
              "change_id": "I1234567890",
              "project": "amarula-app/travel-smart",
              "branch": "master",
              "subject": "Add design tokens",
              "status": "NEW",
              "owner": {"name": "Ronnie Otieno"},
              "updated": "2026-12-26 14:01:00.000000000",
              "labels": {
                "Code-Review": {"all": [{"value": 0}, {"value": 2}]},
                "Verified": {"all": [{"value": 0}, {"value": 1}]}
              },
              "current_revision": "5e897e70abcdef",
              "revisions": {
                "5e897e70abcdef": {
                  "_number": 5,
                  "ref": "refs/changes/43/48643/5",
                  "created": "2026-12-26 14:01:00.000000000",
                  "uploader": {"name": "Ronnie Otieno"}
                }
              }
            }""";

    /**
     * Tests conversion of detailed REST labels into approvals, skipping zero votes.
     */
    @Test
    void testConvertLabelsToApprovals() {
        JSONObject labels = JSONObject.fromObject("""
                {
                  "Code-Review": {"all": [{"value": 2}, {"value": 0}, {"value": -1}]},
                  "Verified": {"all": [{"value": 1}]}
                }""");

        JSONArray approvals = DetailedGerritRestQueryHandler.convertLabelsToApprovals(labels);

        Map<String, String> values = new HashMap<>();
        for (int i = 0; i < approvals.size(); i++) {
            JSONObject approval = approvals.getJSONObject(i);
            values.put(approval.getString("type"), approval.getString("value"));
        }
        assertEquals(3, approvals.size());
        assertEquals("-1", values.get("Code-Review"));
        assertEquals("1", values.get("Verified"));
    }

    /**
     * Tests conversion when only a single label value is present.
     */
    @Test
    void testConvertSingleLabelValue() {
        JSONObject labels = JSONObject.fromObject("{\"Verified\": {\"value\": \"-1\"}}");

        JSONArray approvals = DetailedGerritRestQueryHandler.convertLabelsToApprovals(labels);

        assertEquals(1, approvals.size());
        assertEquals("Verified", approvals.getJSONObject(0).getString("type"));
        assertEquals("-1", approvals.getJSONObject(0).getString("value"));
    }

    /**
     * Tests that detailed approvals are merged into the converted change's current patch set.
     */
    @Test
    void testApplyDetailedApprovals() {
        JSONArray rawChanges = JSONArray.fromObject("[" + DETAILED_CHANGE + "]");
        JSONObject converted = JSONObject.fromObject(PLAIN_CHANGE);
        converted.put("number", "48643");
        JSONObject currentPatchSet = new JSONObject();
        currentPatchSet.put("number", "5");
        converted.put("currentPatchSet", currentPatchSet);
        List<JSONObject> changes = new ArrayList<>();
        changes.add(converted);

        DetailedGerritRestQueryHandler.applyDetailedApprovals(rawChanges, changes);

        JSONArray approvals = converted.getJSONObject("currentPatchSet").getJSONArray("approvals");
        assertNotNull(approvals);
        assertEquals(2, approvals.size());
    }

    /**
     * Tests that a REST query is enriched with all non-zero votes from the LABELS response.
     *
     * @throws Exception if so.
     */
    @Test
    void testQueryJavaEnrichesApprovals() throws Exception {
        HttpServer server = HttpServer.create(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        List<String> requestedUris = new ArrayList<>();
        server.createContext("/a/changes/", exchange -> {
            String uri = exchange.getRequestURI().toString();
            requestedUris.add(uri);
            String body = ")]}'\n[" + DETAILED_CHANGE + "]";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            IGerritHudsonTriggerConfig config = mock(IGerritHudsonTriggerConfig.class);
            when(config.getGerritFrontEndUrl()).thenReturn("http://127.0.0.1:" + port + "/");
            when(config.getGerritProxy()).thenReturn(null);
            when(config.getHttpCredentials())
                    .thenReturn(new UsernamePasswordCredentials("user", "password"));
            when(config.getGerritHostName()).thenReturn("127.0.0.1");
            when(config.getGerritSshPort()).thenReturn(29418);

            DetailedGerritRestQueryHandler handler = new DetailedGerritRestQueryHandler(config);
            List<JSONObject> result = handler.queryJava("status:open", false, true, false, true);

            assertFalse(result.isEmpty());
            JSONArray approvals = result.get(0).getJSONObject("currentPatchSet")
                    .getJSONArray("approvals");
            assertNotNull(approvals);
            assertEquals(2, approvals.size());
            Map<String, String> values = new HashMap<>();
            for (int i = 0; i < approvals.size(); i++) {
                JSONObject approval = approvals.getJSONObject(i);
                values.put(approval.getString("type"), approval.getString("value"));
            }
            assertEquals("2", values.get("Code-Review"));
            assertEquals("1", values.get("Verified"));
            assertTrue(requestedUris.stream().anyMatch(uri -> uri.contains("o=LABELS")));
        } finally {
            server.stop(0);
        }
    }
}
