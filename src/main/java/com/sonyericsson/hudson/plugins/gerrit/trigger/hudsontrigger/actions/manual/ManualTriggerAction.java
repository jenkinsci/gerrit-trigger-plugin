/*
 *  The MIT License
 *
 *  Copyright 2010 Sony Ericsson Mobile Communications. All rights reserved.
 *
 *  Permission is hereby granted, free of charge, to any person obtaining a copy
 *  of this software and associated documentation files (the "Software"), to deal
 *  in the Software without restriction, including without limitation the rights
 *  to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 *  copies of the Software, and to permit persons to whom the Software is
 *  furnished to do so, subject to the following conditions:
 *
 *  The above copyright notice and this permission notice shall be included in
 *  all copies or substantial portions of the Software.
 *
 *  THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 *  IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 *  FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 *  AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 *  LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 *  OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 *  THE SOFTWARE.
 */
package com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.actions.manual;

import com.sonyericsson.hudson.plugins.gerrit.trigger.GerritServer;
import com.sonyericsson.hudson.plugins.gerrit.trigger.Messages;
import com.sonyericsson.hudson.plugins.gerrit.trigger.PluginImpl;
import com.sonyericsson.hudson.plugins.gerrit.trigger.config.IGerritHudsonTriggerConfig;
import com.sonyericsson.hudson.plugins.gerrit.trigger.events.ManualPatchsetCreated;
import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.EventListener;
import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.GerritTrigger;
import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.GerritTriggerParameters;
import com.sonyericsson.hudson.plugins.gerrit.trigger.utils.StringUtil;
import com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues;
import com.sonymobile.tools.gerrit.gerritevents.GerritEventListener;
import com.sonymobile.tools.gerrit.gerritevents.GerritHandler;
import com.sonymobile.tools.gerrit.gerritevents.GerritQueryException;
import com.sonymobile.tools.gerrit.gerritevents.GerritQueryHandler;
import com.sonymobile.tools.gerrit.gerritevents.dto.attr.Change;
import com.sonymobile.tools.gerrit.gerritevents.dto.attr.PatchSet;
import com.sonymobile.tools.gerrit.gerritevents.dto.attr.Provider;
import com.sonymobile.tools.gerrit.gerritevents.dto.events.PatchsetCreated;
import hudson.Extension;
import hudson.model.AutoCompletionCandidates;
import hudson.model.Job;
import hudson.model.ParameterValue;
import hudson.model.RootAction;
import hudson.security.Permission;
import jenkins.model.Jenkins;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.kohsuke.accmod.Restricted;
import org.kohsuke.accmod.restrictions.NoExternalUse;
import org.kohsuke.stapler.QueryParameter;
import org.kohsuke.stapler.StaplerRequest2;
import org.kohsuke.stapler.StaplerResponse2;
import org.kohsuke.stapler.verb.POST;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.Set;


/**
 * RootAction for manually triggering a "Gerrit-build".
 *
 * @author Robert Sandell &lt;robert.sandell@sonyericsson.com&gt;
 */
@Extension
public class ManualTriggerAction implements RootAction {

    /**
     * The expected number of parts separated by _ in a generated id.
     * Each part is actually another id.
     *
     * @see #generateTheId(net.sf.json.JSONObject, net.sf.json.JSONObject)
     */
    public static final int EXPECTED_NR_OF_PARTS_IN_A_GENERATED_ID = 3;

    private static final String SESSION_RESULT = "result";
    private static final String SESSION_RESULT_SERVER = "result_server";
    private static final String SESSION_SEARCH_ERROR = "error_search";
    private static final String SESSION_BUILD_ERROR = "error_build";
    private static final String SESSION_SERVER_ERROR = "error_server";
    private static final String SESSION_TRIGGER_MONITOR = "trigger_monitor";
    private static final String SESSION_SELECTED_SERVER = "selectedServer";
    private static final String SESSION_QUERY_STRING = "queryString";
    private static final String SESSION_ALL_PATCH_SETS = "allPatchSets";
    private static final Logger logger = LoggerFactory.getLogger(ManualTriggerAction.class);
    /**
     * The char that separates the different id components in a search-result-row.
     */
    public static final String ID_SEPARATOR = ":";
    /**
     * The maximum length of a change subject to display.
     */
    private static final int MAX_SUBJECT_STR_LENGTH = 65;

    /**
     * If the manual trigger should be offered to the current user,
     * i.e. at least one server has it enabled and the user has the manual trigger permission.
     *
     * @return true if the link to this action should be shown.
     * @see #hasEnabledServers()
     */
    public boolean isAvailable() {
        return hasEnabledServers() && Jenkins.get().hasPermission(PluginImpl.MANUAL_TRIGGER);
    }

    @Override
    public String getIconFileName() {
        if (isAvailable()) {
            return "symbol-gerrit plugin-gerrit-trigger";
        } else {
            return null;
        }
    }

    @Override
    public String getDisplayName() {
        if (isAvailable()) {
            return Messages.ManualGerritTrigger();
        } else {
        return null;
        }
    }

    @Override
    public String getUrlName() {
        return "gerrit_manual_trigger";
    }

    /**
     * If this page/link is enabled or not, depending on whether at least one server is enabled.
     *
     * @return true if at least one server is enabled, false otherwise.
     * @see com.sonyericsson.hudson.plugins.gerrit.trigger.config.IGerritHudsonTriggerConfig#isEnableManualTrigger()
     */
    public boolean hasEnabledServers() {
        for (GerritServer s : PluginImpl.getServers_()) {
            if (s.getConfig().isEnableManualTrigger()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Get the server config.
     *
     * @param serverName the name of the server.
     * @return the config of the server or null if config not found.
     */
    private IGerritHudsonTriggerConfig getServerConfig(String serverName) {
        if (serverName == null) {
            return null;
        }
        GerritServer server = PluginImpl.getServer_(serverName);
        if (server != null) {
            IGerritHudsonTriggerConfig config = server.getConfig();
            if (config != null) {
                return config;
            } else {
                logger.error("Could not find the config of server: {}", serverName);
            }
        } else {
            logger.error("Could not find server {}", serverName);
        }
        return null;
    }

    /**
     * Get the server config for the given server name, falling back to
     * the first enabled server when the named server is not found.
     *
     * @param serverName the name of the server, or null.
     * @return the config, or null if no server could be found.
     */
    private IGerritHudsonTriggerConfig getServerConfigOrFirst(String serverName) {
        IGerritHudsonTriggerConfig config = getServerConfig(serverName);
        if (config == null) {
            ArrayList<String> enabledServers = getEnabledServers();
            if (!enabledServers.isEmpty()) {
                config = getServerConfig(enabledServers.get(0));
            }
        }
        return config;
    }

    /**
     * Return the front end url of selected server, or first enabled server if
     * selected doesn't exists (happens when serverName is null also). First
     *
     * @param serverName the name of the GerritServer or null.
     * @return url to the frontend
     */
    @SuppressWarnings("unused")
    //called from jelly
    public String getFrontEndUrl(String serverName) {
        IGerritHudsonTriggerConfig serverConfig = getServerConfigOrFirst(serverName);
        if (serverConfig != null) {
            return serverConfig.getGerritFrontEndUrl();
        }
        return null;
    }

    /**
     * Returns the URL to the Gerrit search documentation for the selected server,
     * falling back to the general Gerrit documentation when no front end URL is configured.
     *
     * @param serverName the name of the GerritServer or null.
     * @return the documentation URL
     */
    @SuppressWarnings("unused")
    //called from jelly
    public String getSearchHelpUrl(String serverName) {
        Jenkins.get().checkPermission(PluginImpl.MANUAL_TRIGGER);
        String frontEndUrl = getFrontEndUrl(serverName);
        if (frontEndUrl == null || frontEndUrl.isEmpty()) {
            return "https://gerrit-review.googlesource.com/Documentation/user-search.html";
        }
        return frontEndUrl + "Documentation/user-search.html";
    }

    /**
     * Checks if a server exists and has manual trigger enabled without logging errors
     * for unknown or disabled servers.
     *
     * @param serverName the name of the server.
     * @return true if the server exists and has manual trigger enabled.
     */
    private boolean isServerEnabledQuiet(String serverName) {
        if (serverName == null) {
            return false;
        }
        GerritServer server = PluginImpl.getServer_(serverName);
        if (server == null) {
            return false;
        }
        IGerritHudsonTriggerConfig config = server.getConfig();
        return config != null && config.isEnableManualTrigger();
    }

    /**
     * Resolves the effective selected server for a session: the stored server if it is
     * still enabled, otherwise the first enabled server.
     *
     * @param session the HTTP session, or null.
     * @return the resolved server name, or null if no enabled server exists.
     */
    private String resolveSelectedServer(HttpSession session) {
        if (session != null) {
            Object sessionServer = session.getAttribute(SESSION_SELECTED_SERVER);
            if (sessionServer instanceof String name && isServerEnabledQuiet(name)) {
                return name;
            }
        }
        ArrayList<String> enabledServers = getEnabledServers();
        if (!enabledServers.isEmpty()) {
            return enabledServers.get(0);
        }
        return null;
    }

    /**
     * Returns the effective Gerrit server for the current page.
     * Used by index.jelly and help-Search.jelly.
     *
     * @param request the current request, or null.
     * @return the resolved server name, or null if no enabled server exists.
     */
    @SuppressWarnings("unused")
    //called from jelly
    @POST
    public String getSelectedServer(StaplerRequest2 request) {
        Jenkins.get().checkPermission(PluginImpl.MANUAL_TRIGGER);
        HttpSession session = request == null ? null : request.getSession(false);
        return resolveSelectedServer(session);
    }

    /**
     * Resolves the Gerrit server to use for query auto-completion.
     * Uses the explicitly requested server when enabled, otherwise falls back to the
     * session's selected server and finally the first enabled server.
     *
     * @param selectedServer the server requested by the client, or null.
     * @param request the current request, or null.
     * @return the resolved server name, or null if none is available.
     */
    private String resolveAutoCompleteServer(String selectedServer, StaplerRequest2 request) {
        if (selectedServer != null && !selectedServer.isEmpty()) {
            return isServerEnabledQuiet(selectedServer) ? selectedServer : null;
        }
        HttpSession session = request == null ? null : request.getSession(false);
        return resolveSelectedServer(session);
    }


    /**
     * Returns the list of servers allowed to be queried and manually triggered.
     *
     * @return the enabled server names
     *
     */
    public ArrayList<String> getEnabledServers() {
        ArrayList<String> enabledServers = new ArrayList<>();
        for (GerritServer s : PluginImpl.getServers_()) {
            if (s.getConfig().isEnableManualTrigger()) {
                enabledServers.add(s.getName());
            }
        }
        if (enabledServers.isEmpty()) {
            logger.trace("No enabled server for manual triggering found.");
        }
        return enabledServers;
    }

    /**
     * Serves the permission required to perform this action.
     * Used by index.jelly
     *
     * @return the permission.
     */
    @SuppressWarnings("unused")
    public Permission getRequiredPermission() {
        return PluginImpl.MANUAL_TRIGGER;
    }

    /**
     * Gets the full path to the provided javascript file.
     * For use by jelly files to give to the client browser.
     *
     * @param jsName the javascript filename.
     * @return the full path from the web-context root.
     */
    @SuppressWarnings("unused")
    //called from jelly
    public String getJsUrl(String jsName) {
        return StringUtil.getPluginJsUrl(jsName);
    }

    /**
     * Finds the highest and lowest code review vote for the provided patch set.
     *
     * @param res the patch set.
     * @return the highest and lowest code review vote for the patch set.
     */
    @Deprecated
    public HighLow getCodeReview(JSONObject res) {
        return getCodeReview(res, 0);
    }

    /**
     * Finds the highest and lowest code review vote for the provided patch set.
     *
     * @param res the patch set.
     * @param patchSetNumber the patch set number.
     * @return the highest and lowest code review vote for the patch set.
     */
    public HighLow getCodeReview(JSONObject res, int patchSetNumber) {
        return Approval.CODE_REVIEW.getApprovals(res, patchSetNumber);
    }

    /**
     * Finds the lowest and highest verified vote for the provided patch set.
     *
     * @param res the patch-set.
     * @return the highest and lowest verified vote.
     */
    @Deprecated
    public HighLow getVerified(JSONObject res) {
        return getVerified(res, 0);
    }

    /**
     * Finds the lowest and highest verified vote for the provided patch set.
     *
     * @param res the patch-set.
     * @param patchSetNumber the patch set number.
     * @return the highest and lowest verified vote.
     */
    public HighLow getVerified(JSONObject res, int patchSetNumber) {
        return Approval.VERIFIED.getApprovals(res, patchSetNumber);
    }

    /**
     * Cuts the string to a max length of {@link #MAX_SUBJECT_STR_LENGTH}.
     *
     * @param subject the string to fix if needed.
     * @return the fixed string.
     */
    @SuppressWarnings("unused")
    //Called from jelly
    public String toReadableHtml(String subject) {
        if (subject != null && subject.length() > MAX_SUBJECT_STR_LENGTH) {
            subject = subject.substring(0, MAX_SUBJECT_STR_LENGTH);
        }
        return Objects.requireNonNullElse(subject, "");
    }

    /**
     * Does a search.
     *
     * @param queryString the query to send to Gerrit.
     * @param request     the request.
     * @param selectedServer the selected Gerrit server.
     * @param allPatchSets if the result includes all patchsets in a change.
     * @param response    the response.
     * @throws IOException if the query fails.
     */
    @SuppressWarnings("unused")
    //Called from jelly
    @POST
    public void doGerritSearch(@QueryParameter("queryString") final String queryString,
        @QueryParameter("selectedServer") final String selectedServer,
        @QueryParameter("allPatchSets") final boolean allPatchSets, StaplerRequest2 request,
                               StaplerResponse2 response) throws IOException {
        Jenkins.get().checkPermission(PluginImpl.MANUAL_TRIGGER);
        HttpSession session = request.getSession(true);
        String serverName = resolveSearchServer(selectedServer, session);
        if (serverName == null) {
            if (selectedServer != null && !selectedServer.isEmpty()) {
                session.setAttribute(SESSION_SERVER_ERROR, Messages.ErrorServerNotEnabled());
            }
            response.sendRedirect2(".");
            return;
        }
        clearSessionData(session);
        session.setAttribute(SESSION_SELECTED_SERVER, serverName);
        session.setAttribute(SESSION_QUERY_STRING, queryString);
        session.setAttribute(SESSION_ALL_PATCH_SETS, allPatchSets);
        runSearch(serverName, queryString, allPatchSets, session);
        response.sendRedirect2(".");
    }

    /**
     * Resolves the Gerrit server for a search request.
     * Uses the explicitly requested server when enabled, otherwise falls back to the
     * session's selected server (or first enabled server).
     *
     * @param requestedServer the server requested by the form, or null.
     * @param session the HTTP session.
     * @return the resolved server name, or null if the requested server is invalid or none is enabled.
     */
    private String resolveSearchServer(String requestedServer, HttpSession session) {
        if (requestedServer != null && !requestedServer.isEmpty()) {
            return isServerEnabledQuiet(requestedServer) ? requestedServer : null;
        }
        return resolveSelectedServer(session);
    }

    /**
     * Runs a Gerrit query and stores the result or search error in the session.
     * The caller must have prepared the target server and cleared stale state.
     *
     * @param serverName the Gerrit server to query.
     * @param queryString the query to send to Gerrit.
     * @param allPatchSets if the result includes all patch-sets in a change.
     * @param session the HTTP session.
     */
    private void runSearch(String serverName, String queryString, boolean allPatchSets, HttpSession session) {
        GerritServer server = PluginImpl.getServer_(serverName);
        if (server == null || server.getConfig() == null) {
            logger.error("Could not find config for the server {}", serverName);
            session.setAttribute(SESSION_SEARCH_ERROR, Messages.ErrorServerNotEnabled());
            return;
        }
        GerritQueryHandler handler = server.getDetailedQueryHandler();
        if (handler == null) {
            logger.error("Could not get query handler for the server {}", serverName);
            session.setAttribute(SESSION_SEARCH_ERROR, Messages.ErrorServerNotEnabled());
            return;
        }
        try {
            List<JSONObject> json = handler.queryJava(queryString, allPatchSets, true, false, true);
            if (!allPatchSets) {
                for (JSONObject j : json) {
                    if (j.containsKey("id")) {
                        JSONArray jsonArray = new JSONArray();
                        jsonArray.add(j.getJSONObject("currentPatchSet"));
                        j.put("patchSets", jsonArray);
                    }
                }
            }
            session.setAttribute(SESSION_RESULT, json);
            session.setAttribute(SESSION_RESULT_SERVER, serverName);
            //TODO Implement some smart default selection.
            //That can notice that a specific revision is searched or that there is only one result etc.
        } catch (GerritQueryException gqe) {
            logger.debug("Bad query {}", gqe);
            session.setAttribute(SESSION_SEARCH_ERROR, gqe);
        } catch (Exception ex) {
            logger.warn("Could not query Gerrit for [" + queryString + "]", ex);
            session.setAttribute(SESSION_SEARCH_ERROR, ex);
        }
    }

    /**
     * Switches the selected Gerrit server for this session.
     * Switching to another enabled server clears stale search state and, when a query was
     * previously submitted, re-runs it against the newly selected server.
     * Invalid or disabled servers leave the session unchanged and record a server error.
     *
     * @param selectedServer the server selected in the switch form.
     * @param request the request.
     * @param response the response.
     * @throws IOException if the redirect fails.
     */
    @SuppressWarnings("unused")
    //Called from jelly
    @POST
    public void doSelectServer(@QueryParameter("selectedServer") final String selectedServer,
                               StaplerRequest2 request, StaplerResponse2 response) throws IOException {
        Jenkins.get().checkPermission(PluginImpl.MANUAL_TRIGGER);
        HttpSession session = request.getSession(true);
        if (!isServerEnabledQuiet(selectedServer)) {
            session.setAttribute(SESSION_SERVER_ERROR, Messages.ErrorServerNotEnabled());
            response.sendRedirect2(".");
            return;
        }
        String currentServer = resolveSelectedServer(session);
        if (selectedServer.equals(currentServer)) {
            session.setAttribute(SESSION_SELECTED_SERVER, selectedServer);
            session.removeAttribute(SESSION_SERVER_ERROR);
            response.sendRedirect2(".");
            return;
        }
        Object storedQuery = session.getAttribute(SESSION_QUERY_STRING);
        boolean allPatchSets = Boolean.TRUE.equals(session.getAttribute(SESSION_ALL_PATCH_SETS));
        clearSessionData(session);
        session.setAttribute(SESSION_SELECTED_SERVER, selectedServer);
        if (storedQuery instanceof String queryString) {
            session.setAttribute(SESSION_QUERY_STRING, queryString);
            session.setAttribute(SESSION_ALL_PATCH_SETS, allPatchSets);
            runSearch(selectedServer, queryString, allPatchSets, session);
        }
        response.sendRedirect2(".");
    }

    /**
     * Returns auto-completion suggestions for the Gerrit search query field.
     *
     * @param value the current content of the query field.
     * @param selectedServer the Gerrit server selected in the form, or null.
     * @param request the request, used to fall back to the session's selected server.
     * @return the auto-completion candidates.
     */
    @POST
    public AutoCompletionCandidates doAutoCompleteQuery(
            @QueryParameter("value") final String value,
            @QueryParameter("selectedServer") final String selectedServer,
            StaplerRequest2 request) {
        Jenkins.get().checkPermission(PluginImpl.MANUAL_TRIGGER);
        AutoCompletionCandidates candidates = new AutoCompletionCandidates();
        String serverName = resolveAutoCompleteServer(selectedServer, request);
        if (serverName == null) {
            return candidates;
        }
        GerritServer server = PluginImpl.getServer_(serverName);
        List<String> projects = server == null ? null : server.getGerritProjects();
        for (String suggestion : GerritQuerySuggester.suggest(value, projects)) {
            candidates.add(suggestion);
        }
        return candidates;
    }

    /**
     * Builds the selected patch-set(s).
     *
     * @param selectedIds the selected rows in the form's search-result separated by "[]",
     *                    or a single row id from a per-row trigger button.
     * @param request     the request.
     * @param response    the response.
     * @throws IOException if the query fails.
     */
    @SuppressWarnings("unused")
    //Called from jelly
    @POST
    public void doBuild(@QueryParameter("selectedIds") String selectedIds, StaplerRequest2 request,
                        StaplerResponse2 response) throws IOException {
        Jenkins.get().checkPermission(PluginImpl.MANUAL_TRIGGER);
        HttpSession session = request.getSession(false);
        if (session == null) {
            logger.debug("Session already closed.");
            session = request.getSession(true);
            session.setAttribute(SESSION_BUILD_ERROR, Messages.ErrorSessionAlreadyClosed());
            response.sendRedirect2(".");
            return;
        }

        String selectedServer = resolveSelectedServer(session);
        if (selectedServer == null) {
            response.sendRedirect2(".");
            return;
        }
        @SuppressWarnings("unchecked")
        List<JSONObject> result = (List<JSONObject>)session.getAttribute(SESSION_RESULT);
        Object resultServer = session.getAttribute(SESSION_RESULT_SERVER);
        if (result == null || !selectedServer.equals(resultServer)) {
            logger.debug("Search results are outdated for server {}", selectedServer);
            session.setAttribute(SESSION_BUILD_ERROR, Messages.ErrorSearchResultsOutdated());
            response.sendRedirect2(".");
            return;
        }

        session.removeAttribute(SESSION_BUILD_ERROR);
        String[] selectedRows = resolveSelectedRows(selectedIds, request);
        if (selectedRows.length == 0) {
            logger.debug("No builds selected.");
            session.setAttribute(SESSION_BUILD_ERROR, Messages.ErrorSelectSomethingToBuild());
            response.sendRedirect2(".");
        } else {
            logger.debug("Something to build.");
            logger.trace("Calling to index the search result.");
            HashMap<String, JSONObject> indexed = indexResult(result);
            logger.debug("Creating and checking events.");
            List<ManualPatchsetCreated> events = new ArrayList<>();
            for (String rowId : selectedRows) {
                ManualPatchsetCreated event = findAndCreatePatchSetEvent(rowId, indexed);
                logger.debug("Created event: {}", event);
                if (event != null) {
                    if (event.getProvider() == null || event.getProvider().getName() == null) {
                        event.setProvider(createProviderFromGerritServer(selectedServer));
                    }
                    if (!hasEventListenerFor(event)) {
                        logger.debug("No Jenkins job listens for event: {}", event);
                        session.setAttribute(SESSION_BUILD_ERROR, Messages.ErrorNoListenerForPatchSet());
                        response.sendRedirect2(".");
                        return;
                    }
                    events.add(event);
                }
            }
            TriggerMonitor monitor = new TriggerMonitor();
            logger.trace("Putting monitor into session.");
            session.setAttribute(SESSION_TRIGGER_MONITOR, monitor);
            for (ManualPatchsetCreated event : events) {
                monitor.add(event);
                logger.trace("Triggering event: {}", event);
                triggerEvent(event);
            }
            logger.debug("Sending redirect.");
            response.sendRedirect2(".");
        }
    }

    /**
     * Resolves selected result rows from the request.
     * A non-empty selectedIds parameter (per-row button or legacy delimited list) takes precedence
     * over the selectedRow checkbox values submitted by the bulk form.
     *
     * @param selectedIds the selectedIds parameter, or null.
     * @param request the request.
     * @return the unique, non-empty row ids.
     */
    private static String[] resolveSelectedRows(String selectedIds, StaplerRequest2 request) {
        Set<String> rows = new LinkedHashSet<>();
        if (selectedIds != null && !selectedIds.trim().isEmpty()) {
            for (String rowId : selectedIds.split("\\[\\]")) {
                addRowId(rows, rowId);
            }
        } else {
            String[] checkedRows = request.getParameterValues("selectedRow");
            if (checkedRows != null) {
                for (String rowId : checkedRows) {
                    addRowId(rows, rowId);
                }
            }
        }
        return rows.toArray(new String[0]);
    }

    /**
     * Adds a non-blank row id to the selection set.
     *
     * @param rows the selected row ids.
     * @param rowId the row id to add.
     */
    private static void addRowId(Set<String> rows, String rowId) {
        if (rowId != null) {
            String trimmed = rowId.trim();
            if (!trimmed.isEmpty()) {
                rows.add(trimmed);
            }
        }
    }

    /**
     * Clears the HTTP session from search and manual-trigger related data.
     *
     * @param session the HTTP session.
     */
    private void clearSessionData(HttpSession session) {
        session.removeAttribute(SESSION_SEARCH_ERROR);
        session.removeAttribute(SESSION_BUILD_ERROR);
        session.removeAttribute(SESSION_SERVER_ERROR);
        session.removeAttribute(SESSION_RESULT);
        session.removeAttribute(SESSION_RESULT_SERVER);
        session.removeAttribute(SESSION_TRIGGER_MONITOR);
    }

    /**
     * Generates a "unique" id for the change and/or patch.
     * So it can be identified as a single row in the search result.
     *
     * @param change the change.
     * @param patch  the patch-set in the change.
     * @return the generated id.
     */
    public String generateTheId(JSONObject change, JSONObject patch) {
        StringBuilder theId = new StringBuilder(change.getString("id"));
        if (patch != null) {
            theId.append(ID_SEPARATOR);
            theId.append(patch.getString("revision"));
        }
        theId.append(ID_SEPARATOR);
        theId.append(change.getString("number"));
        if (patch != null) {
            theId.append(ID_SEPARATOR);
            theId.append(patch.getString("number"));
        }
        return theId.toString();
    }

    /**
     * Indexes the search result based on each change and patchset's rowId.
     *
     * @param result the search result.
     * @return an indexed map where the rowId is the key.
     * @see #generateTheId(net.sf.json.JSONObject, net.sf.json.JSONObject)
     */
    @Restricted(NoExternalUse.class)
    HashMap<String, JSONObject> indexResult(List<JSONObject> result) {
        HashMap<String, JSONObject> map = new HashMap<>();
        for (JSONObject res : result) {
            if (!res.has("type")) {
                String changeId = generateTheId(res, null);
                map.put(changeId, res);
                JSONArray arr = res.getJSONArray("patchSets");
                for (Object obj : arr) {
                    if (obj instanceof JSONObject patch) {
                        String theId = generateTheId(res, patch);
                        map.put(theId, patch);
                    }
                }
            }
        }
        return map;
    }

    /**
     * Create event Provider from GerritServer.
     *
     * @param serverName the name of the GerritServer
     * @return the Provider with info from the GerritServer, or an empty provider if server not found
     */
    @Restricted(NoExternalUse.class)
    public static Provider createProviderFromGerritServer(String serverName) {
        GerritServer server = PluginImpl.getServer_(serverName);
        if (server == null) {
            logger.warn("Could not find GerritServer: {}", serverName);
        }
        return createProvider(server);
    }

    /**
     * Create event Provider from GerritServer.
     *
     * @param server the GerritServer to create the provider for
     * @return the Provider with info from the GerritServer, or an empty provider if server is null
     */
    @Restricted(NoExternalUse.class)
    public static Provider createProvider(GerritServer server) {
        if (server != null) {
            return new Provider(
                    server.getName(),
                    server.getConfig().getGerritHostName(),
                    String.valueOf(server.getConfig().getGerritSshPort()),
                    GerritDefaultValues.DEFAULT_GERRIT_SCHEME,
                    server.getConfig().getGerritFrontEndUrl(),
                    server.getGerritVersion()
            );
        } else {
            return new Provider();
        }
    }

    /**
     * Returns the row IDs in the search result that have at least one registered Jenkins job
     * listener whose GerritTrigger would accept a manual PatchsetCreated event.
     * Used by index.jelly to show trigger controls only for rows that can trigger something.
     *
     * @param result the current search result.
     * @param serverName the selected Gerrit server.
     * @return the triggerable row IDs.
     */
    @SuppressWarnings("unused") //called from jelly
    public Set<String> getTriggerableRowIds(List<JSONObject> result, String serverName) {
        Jenkins.get().checkPermission(PluginImpl.MANUAL_TRIGGER);
        Set<String> triggerable = new LinkedHashSet<>();
        if (result == null || serverName == null) {
            return triggerable;
        }
        List<EventListener> listeners = getJobEventListeners();
        if (listeners.isEmpty()) {
            return triggerable;
        }
        Provider provider = createProviderFromGerritServer(serverName);
        String userName = Jenkins.getAuthentication2().getName();
        for (JSONObject res : result) {
            if (res == null || res.has("type")) {
                continue;
            }
            JSONArray patchSets = res.optJSONArray("patchSets");
            if (patchSets == null) {
                continue;
            }
            for (Object obj : patchSets) {
                if (!(obj instanceof JSONObject patch)) {
                    continue;
                }
                ManualPatchsetCreated event = new ManualPatchsetCreated(res, patch, userName);
                event.setProvider(provider);
                if (hasEventListenerFor(event, listeners)) {
                    triggerable.add(generateTheId(res, patch));
                }
            }
        }
        return triggerable;
    }

    /**
     * Checks whether at least one registered job event listener would trigger on the event.
     *
     * @param event the manual patch-set event.
     * @return true if at least one listener matches.
     */
    @Restricted(NoExternalUse.class)
    boolean hasEventListenerFor(ManualPatchsetCreated event) {
        return hasEventListenerFor(event, getJobEventListeners());
    }

    /**
     * Checks whether at least one of the provided listeners has a GerritTrigger that accepts the event.
     *
     * @param event the manual patch-set event.
     * @param listeners the job event listeners.
     * @return true if at least one listener matches.
     */
    private static boolean hasEventListenerFor(ManualPatchsetCreated event, List<EventListener> listeners) {
        for (EventListener listener : listeners) {
            Job<?, ?> job = Jenkins.get().getItemByFullName(listener.getJob(), Job.class);
            if (job == null || !job.isBuildable()) {
                continue;
            }
            GerritTrigger trigger = GerritTrigger.getTrigger(job);
            if (trigger != null && trigger.isInteresting(event)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the registered job-specific Gerrit event listeners from the active Gerrit handler.
     *
     * @return the job event listeners.
     */
    private static List<EventListener> getJobEventListeners() {
        GerritHandler handler;
        try {
            handler = PluginImpl.getHandler_();
        } catch (IllegalStateException ex) {
            return new ArrayList<>();
        }
        if (handler == null) {
            return new ArrayList<>();
        }
        List<EventListener> listeners = new ArrayList<>();
        for (GerritEventListener listener : handler.getGerritEventListenersView()) {
            if (listener instanceof EventListener jobListener) {
                listeners.add(jobListener);
            }
        }
        return listeners;
    }

    /**
     * Creates a list of the parameters as they would be in a scheduled build.
     * Without escaped quotes.
     *
     * @param jsonChange   the JSON data for the change.
     * @param jsonPatchSet the JSON data for the patch-set.
     * @param serverName the name of the GerritServer from the current session.
     * @return a list of the parameters.
     */
    @SuppressWarnings("unused") //called from jelly.
    public List<ParameterValue> getParametersForPatchSet(
            JSONObject jsonChange,
            JSONObject jsonPatchSet,
            String serverName) {
        List<ParameterValue> parameters = new LinkedList<>();
        Change change = new Change(jsonChange);
        PatchSet patchSet = new PatchSet(jsonPatchSet);
        PatchsetCreated event = new PatchsetCreated();
        Provider provider = createProviderFromGerritServer(serverName);
        event.setChange(change);
        event.setPatchset(patchSet);
        event.setProvider(provider);
        GerritTriggerParameters.setOrCreateParameters(event, parameters);
        return parameters;
    }

    /**
     * Returns {@link ParameterValue} for parameter with name {@link GerritTriggerParameters#GERRIT_CHANGE_URL}
     * or <code>null</code> if such parameter is not present.
     *
     * @param jsonChange   the JSON data for the change.
     * @param jsonPatchSet the JSON data for the patch-set.
     * @param serverName the name of the GerritServer from the current session.
     * @return ParameterValue or <code>null</code>
     */
    @SuppressWarnings("unused") //called from jelly.
    public ParameterValue getChangeUrlParamForPatchSet(
            JSONObject jsonChange,
            JSONObject jsonPatchSet,
            String serverName) {
        List<ParameterValue> parameters = getParametersForPatchSet(jsonChange, jsonPatchSet, serverName);
        for (ParameterValue parameterValue : parameters) {
            if (hasUrl(parameterValue)) {
                return parameterValue;
            }
        }
        return null;
    }

    /**
     * Tells if the given parameter should have a URL or not.
     * i.e. if the parameter represents {@link GerritTriggerParameters#GERRIT_CHANGE_URL}.
     *
     * @param parameterValue the parameter.
     * @return true if so.
     */
    @SuppressWarnings("unused") //called from jelly.
    public boolean hasUrl(ParameterValue parameterValue) {
        return GerritTriggerParameters.GERRIT_CHANGE_URL.name().equals(parameterValue.getName());
    }

    /**
     * Generates the URL to the provided change in Gerrit
     * If the change already has a URL provided, that URL will be used.
     *
     * @param change the change to link to.
     * @param serverName the name of the selected Gerrit server.
     * @return the URL to the change.
     */
    public String getGerritUrl(JSONObject change, String serverName) {
        String url = change.optString("url", null);
        if (url != null && !url.isEmpty()) {
            return url;
        } else if (!change.optString("number", "").isEmpty()) {
            IGerritHudsonTriggerConfig config = getServerConfigOrFirst(serverName);
            if (config != null) {
                return config.getGerritFrontEndUrlFor(
                    change.getString("number"), "1");
            } else {
                logger.error("Could not get config for the server: {}", serverName);
            }
        } else {
            return "";
        }
        return " ";
    }

    /**
     * Finds the patch-set in the indexed search result and creates a {@link ManualPatchsetCreated} from its data.
     *
     * @param rowId   the generated rowId in the search result.
     * @param indexed the indexed search result.
     * @return the event, or null if there is no patch-set in the search result.
     */
    private ManualPatchsetCreated findAndCreatePatchSetEvent(String rowId,
                                                             HashMap<String, JSONObject> indexed) {
        logger.trace("Searching for {}", rowId);
        String[] ids = rowId.split(ID_SEPARATOR);
        if (ids.length >= EXPECTED_NR_OF_PARTS_IN_A_GENERATED_ID) {
            logger.debug("Correct nr of ids: {}", ids.length);
            JSONObject patch = indexed.get(rowId);
            if (patch != null) {
                logger.debug("Found the patch: {}", patch);
                String changeId = ids[0] + ID_SEPARATOR + ids[2];
                logger.debug("ChangeId calculated to: {}", changeId);
                JSONObject change = indexed.get(changeId);
                if (change != null) {
                    logger.debug("Found the change: {}", change);
                    return new ManualPatchsetCreated(change, patch, Jenkins.getAuthentication2().getName());
                } else {
                    logger.trace("No change found with id {}", changeId);
                    return null;
                }
            } else {
                logger.trace("No patch found for id {}", rowId);
                return null;
            }
        } else {
            logger.trace("Bad nr of ids.");
            return null;
        }
    }

    /**
     * Triggers the event by putting it into the event queue.
     *
     * @param event the event to trigger.
     * @see GerritServer#triggerEvent(com.sonymobile.tools.gerrit.gerritevents.dto.GerritEvent)
     */
    private void triggerEvent(ManualPatchsetCreated event) {
        logger.trace("Going to trigger event: {}", event);
        String serverName = event.getProvider().getName(); //null handled by caller method doBuild
        GerritServer server = PluginImpl.getServer_(serverName);
        if (server != null) {
            server.triggerEvent(event);
        } else {
            logger.error("Could not find Gerrit server {}", serverName);
        }

    }

    /**
     * A tuple of a high and a low number.
     */
    public static class HighLow {

        private final int high;
        private final int low;

        /**
         * Standard constructor.
         *
         * @param high the highest number.
         * @param low  the lowest number.
         */
        public HighLow(int high, int low) {
            this.high = high;
            this.low = low;
        }

        /**
         * Get the High number.
         *
         * @return the high number.
         */
        public int getHigh() {
            return high;
        }

        /**
         * Get the Low number.
         *
         * @return the low number.
         */
        public int getLow() {
            return low;
        }

        @Override
        public String toString() {
            return "HighLow(" + high + "," + low + ")";
        }
    }

    /**
     * Represents a "vote"-type or Approval of a change in the JSON structure.
     */
    public enum Approval {
        /**
         * A Code Review Approval type <i>Code-Review</i>.
         */
        CODE_REVIEW("Code-Review"),
        /**
         * A Verified Approval type <i>Verified</i>.
         */
        VERIFIED("Verified");
        private final String type;

        /**
         * Standard constructor.
         *
         * @param type the approval type.
         */
        Approval(String type) {
            this.type = type;
        }

        /**
         * Finds the highest and lowest approval value of the approval's type for the specified change.
         *
         * @param res the change.
         * @return the highest and lowest value. Or 0,0 if there are no values.
         */
        @Deprecated
        public HighLow getApprovals(JSONObject res) {
            return getApprovals(res, 0);
        }

        /**
         * Finds the highest and lowest approval value of the approval's type for the specified change.
         *
         * @param res the change.
         * @param patchSetNumber the patch set number.
         * @return the highest and lowest value. Or 0,0 if there are no values.
         */
        public HighLow getApprovals(JSONObject res, int patchSetNumber) {
            logger.trace("Get Approval: {} {}", type, res);
            int highValue = Integer.MIN_VALUE;
            int lowValue = Integer.MAX_VALUE;
            if (res.has("currentPatchSet")) {
                logger.trace("Has currentPatchSet");
                JSONObject patchSet = res.getJSONObject("currentPatchSet");
                if (patchSet.has("number") && patchSet.has("approvals")) {
                    if (patchSet.getInt("number") == patchSetNumber) {
                        JSONArray approvals = patchSet.getJSONArray("approvals");
                        logger.trace("Approvals: {}", approvals);
                        for (Object o : approvals) {
                            JSONObject ap = (JSONObject)o;
                            if (type.equalsIgnoreCase(ap.optString("type"))) {
                                logger.trace("A {}", type);
                                try {
                                    int approval = Integer.parseInt(ap.getString("value"));
                                    highValue = Math.max(highValue, approval);
                                    lowValue = Math.min(lowValue, approval);
                                } catch (NumberFormatException nfe) {
                                    logger.warn("Gerrit is bad at giving me Approval-numbers! {}", nfe);
                                }
                            }
                        }
                    }
                }
            }
            if (highValue == Integer.MIN_VALUE && lowValue == Integer.MAX_VALUE) {
                logger.debug("Returning all 0");
                return new HighLow(0, 0);
            } else {
                HighLow r = new HighLow(highValue, lowValue);
                logger.debug("Returning something {}", r);
                return r;
            }
        }
    }
}
