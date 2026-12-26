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

import com.sonymobile.tools.gerrit.gerritevents.GerritQueryException;
import com.sonymobile.tools.gerrit.gerritevents.GerritRestQueryHandler;
import com.sonymobile.tools.gerrit.gerritevents.helpers.HttpClientFactory;
import com.sonyericsson.hudson.plugins.gerrit.trigger.config.IGerritHudsonTriggerConfig;
import net.sf.json.JSON;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import net.sf.json.JSONSerializer;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Gerrit REST query handler that enriches search results with all per-account label approvals.
 * The stock REST handler requests {@code LABELS}, whose {@code all} array contains every
 * reviewer's vote, but its conversion only copies the first entry in that array. When the
 * first entry belongs to a reviewer with a zero or missing vote, Verified and Code-Review
 * are rendered empty in the manual trigger page. This handler fetches the raw labels and
 * converts every non-zero vote.
 */
public class DetailedGerritRestQueryHandler extends GerritRestQueryHandler {

    private static final Logger logger = LoggerFactory.getLogger(DetailedGerritRestQueryHandler.class);
    private static final int DEFAULT_MAX_RESULTS = 500;
    private static final int HTTP_OK = 200;
    private static final int XSSI_PREFIX_LENGTH = 4;
    private static final String XSSI_PREFIX = ")]}'";

    private final IGerritHudsonTriggerConfig config;
    private HttpClient httpClient;

    /**
     * Creates the handler for the given Gerrit server configuration.
     *
     * @param config the Gerrit server configuration.
     */
    public DetailedGerritRestQueryHandler(IGerritHudsonTriggerConfig config) {
        super(config);
        this.config = config;
    }

    @Override
    public List<JSONObject> queryJava(String query, boolean allPatchSets, boolean currentPatchSet,
            boolean commitMessage, boolean approvals, boolean messages)
            throws IOException, GerritQueryException {
        List<JSONObject> changes = super.queryJava(query, allPatchSets, currentPatchSet,
                commitMessage, approvals, messages);
        if (changes == null || changes.isEmpty()) {
            return changes;
        }
        try {
            JSONArray rawChanges = fetchDetailedChanges(query);
            if (rawChanges != null) {
                applyDetailedApprovals(rawChanges, changes);
            }
        } catch (Exception ex) {
            logger.warn("Could not load detailed approvals for Gerrit REST query [{}]", query, ex);
        }
        return changes;
    }

    /**
     * Fetches the raw changes for the query so all per-account votes can be converted.
     *
     * @param query the Gerrit query.
     * @return the raw REST changes, or null when unavailable.
     * @throws IOException if the request fails.
     */
    private JSONArray fetchDetailedChanges(String query) throws IOException {
        String baseUrl = config.getGerritFrontEndUrl();
        if (baseUrl == null || baseUrl.isEmpty()) {
            return null;
        }
        StringBuilder url = new StringBuilder(baseUrl);
        if (!baseUrl.endsWith("/")) {
            url.append('/');
        }
        url.append("a/changes/?q=")
                .append(URLEncoder.encode(query, StandardCharsets.UTF_8))
                .append("&n=").append(DEFAULT_MAX_RESULTS)
                .append("&o=DETAILED_ACCOUNTS&o=LABELS");
        HttpResponse response = getHttpClient().execute(new HttpGet(url.toString()));
        if (response.getStatusLine().getStatusCode() != HTTP_OK) {
            logger.warn("Detailed REST query failed with status {}",
                    response.getStatusLine().getStatusCode());
            return null;
        }
        String body = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8).trim();
        if (body.startsWith(XSSI_PREFIX)) {
            body = body.substring(XSSI_PREFIX_LENGTH).trim();
        }
        JSON parsed = JSONSerializer.toJSON(body);
        if (parsed instanceof JSONArray) {
            return (JSONArray)parsed;
        }
        return null;
    }

    /**
     * Returns the lazy HTTP client used for the detailed query.
     *
     * @return the HTTP client.
     */
    private HttpClient getHttpClient() {
        if (httpClient == null) {
            httpClient = HttpClientFactory.createClient(config.getHttpCredentials(), config.getGerritProxy());
        }
        return httpClient;
    }

    /**
     * Copies detailed approvals from raw REST changes to the converted search results.
     *
     * @param rawChanges the raw REST changes returned with detailed labels.
     * @param changes the converted changes returned by the standard REST handler.
     */
    static void applyDetailedApprovals(JSONArray rawChanges, List<JSONObject> changes) {
        Map<String, JSONObject> byNumber = new HashMap<>();
        Map<String, JSONObject> byId = new HashMap<>();
        for (int i = 0; i < rawChanges.size(); i++) {
            Object item = rawChanges.get(i);
            if (!(item instanceof JSONObject)) {
                continue;
            }
            JSONObject raw = (JSONObject)item;
            if (raw.has("_number")) {
                byNumber.put(raw.optString("_number"), raw);
            }
            if (raw.has("id")) {
                byId.put(raw.getString("id"), raw);
            }
            if (raw.has("change_id")) {
                byId.put(raw.getString("change_id"), raw);
            }
        }
        for (JSONObject change : changes) {
            if (change == null || change.has("type") || !change.has("currentPatchSet")) {
                continue;
            }
            JSONObject raw = null;
            if (change.has("number")) {
                raw = byNumber.get(change.optString("number"));
            }
            if (raw == null && change.has("id")) {
                raw = byId.get(change.optString("id"));
            }
            if (raw == null) {
                continue;
            }
            JSONObject labels = raw.optJSONObject("labels");
            if (labels == null) {
                continue;
            }
            change.getJSONObject("currentPatchSet").put("approvals", convertLabelsToApprovals(labels));
        }
    }

    /**
     * Converts Gerrit REST detailed labels into the approval structure used by the plugin.
     *
     * @param labels the REST labels object.
     * @return the approvals array, containing only non-zero votes.
     */
    static JSONArray convertLabelsToApprovals(JSONObject labels) {
        JSONArray approvals = new JSONArray();
        for (Object key : labels.keySet()) {
            if (!(key instanceof String)) {
                continue;
            }
            String type = (String)key;
            JSONObject label = labels.optJSONObject(type);
            if (label == null) {
                continue;
            }
            JSONArray all = label.optJSONArray("all");
            if (all != null && all.size() > 0) {
                for (int i = 0; i < all.size(); i++) {
                    Object entry = all.get(i);
                    if (entry instanceof JSONObject) {
                        addApproval(approvals, type, ((JSONObject)entry).optString("value", null));
                    }
                }
            } else {
                addApproval(approvals, type, label.optString("value", null));
            }
        }
        return approvals;
    }

    /**
     * Adds a non-zero approval to the result array.
     *
     * @param approvals the approvals array.
     * @param type the label type.
     * @param value the vote value as a string.
     */
    private static void addApproval(JSONArray approvals, String type, String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        try {
            if (Integer.parseInt(value) == 0) {
                return;
            }
        } catch (NumberFormatException ex) {
            return;
        }
        JSONObject approval = new JSONObject();
        approval.put("type", type);
        approval.put("value", value);
        approvals.add(approval);
    }
}
