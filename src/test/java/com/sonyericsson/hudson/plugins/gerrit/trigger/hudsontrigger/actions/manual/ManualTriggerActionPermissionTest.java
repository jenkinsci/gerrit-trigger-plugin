/*
 *  The MIT License
 *
 *  Copyright (c) 2011 Sony Mobile Communications Inc. All rights reserved.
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

import org.htmlunit.FailingHttpStatusCodeException;
import org.htmlunit.HttpMethod;
import org.htmlunit.Page;
import org.htmlunit.WebRequest;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlInput;
import org.htmlunit.html.HtmlPage;
import org.htmlunit.html.HtmlSelect;
import org.htmlunit.util.NameValuePair;
import com.sonyericsson.hudson.plugins.gerrit.trigger.GerritServer;
import com.sonyericsson.hudson.plugins.gerrit.trigger.Messages;
import com.sonyericsson.hudson.plugins.gerrit.trigger.PluginImpl;
import hudson.model.Hudson;
import hudson.model.Item;
import hudson.model.Run;
import hudson.model.View;
import hudson.scm.SCM;
import hudson.security.ACL;
import hudson.security.ACLContext;
import jenkins.model.Jenkins;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.jvnet.hudson.test.Actions;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.MockAuthorizationStrategy;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.springframework.security.access.AccessDeniedException;

import java.net.URL;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

//CS IGNORE MagicNumber FOR NEXT 200 LINES. REASON: Test-data.

/**
 * Tests {@link ManualTriggerAction} with regards to security concerns.
 *
 * @author Robert Sandell &lt;robert.sandell@sonyericsson.com&gt;
 */
@WithJenkins
class ManualTriggerActionPermissionTest {

    /**
     * HTTP status code for forbidden requests.
     */
    private static final int HTTP_FORBIDDEN = 403;

    /**
     * Running test in Jenkins.
     */
    private JenkinsRule j;

    @BeforeEach
    void setUp(JenkinsRule rule) {
        j = rule;
        j.jenkins.setSecurityRealm(j.createDummySecurityRealm());
        j.jenkins.setAuthorizationStrategy(
                new MockAuthorizationStrategy()
                        .grant(View.DELETE,
                                Item.BUILD,
                                Run.UPDATE,
                                Hudson.READ,
                                Item.CONFIGURE,
                                Item.DELETE,
                                SCM.TAG,
                                Run.DELETE,
                                Item.READ,
                                Item.CREATE,
                                PluginImpl.MANUAL_TRIGGER,
                                Item.WORKSPACE,
                                View.CREATE,
                                View.CONFIGURE)
                        .everywhere().to("bobby")
                        .grant(Hudson.READ).everywhere().toEveryone()
                        .grant(Hudson.ADMINISTER).everywhere().to("admin")
        );
    }

    /**
     * Tests if the html-link to {@link ManualTriggerAction#getUrlName()} is visible from the main-page.
     * It should be hidden from an Anonymous user as configured in the test-configuration.
     *
     * @throws Exception if so.
     */
    @Test
    void testGetGetUrlNameNotPermitted() throws Exception {
        //add a server so that the manual trigger action URL can be accessed by users with proper access rights.
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        JenkinsRule.WebClient wc = j.createWebClient();
        HtmlPage page = wc.goTo("");

        assertFalse(Actions.hasAction(page, Messages.ManualGerritTrigger()),
                "Anonymous should not see the RootAction");
    }

    /**
     * Tests if the html-link to {@link ManualTriggerAction#getUrlName()} is visible from the main-page.
     * It should be visible to Administrators as configured in the test-configuration.
     *
     * @throws Exception if so.
     */
    @Test
    void testGetUrlName() throws Exception {
        //add a server so that the manual trigger action URL can be accessed by users with proper access rights.
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        JenkinsRule.WebClient wc = j.createWebClient().login("admin", "admin");
        HtmlPage page = wc.goTo("");
        assertTrue(Actions.hasAction(page, Messages.ManualGerritTrigger()), "Admin should see the RootAction");
    }

    /**
     * Tests if the html-link to {@link ManualTriggerAction#getUrlName()} is visible from the main-page.
     * It should be visible to Privileged Users as configured in the test-configuration.
     *
     * @throws Exception if so.
     */
    @Test
    void testGetUrlNamePrivileged() throws Exception {
        //add a server so that the manual trigger action URL can be accessed by users with proper access rights.
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        JenkinsRule.WebClient wc = j.createWebClient().login("bobby", "bobby");
        HtmlPage page = wc.goTo("");
        assertTrue(Actions.hasAction(page, Messages.ManualGerritTrigger()), "Bobby should see the RootAction");
    }

    /**
     * Tests that the link on the main-page leads to the {@link ManualTriggerAction} root url,
     * regardless of which view it is shown in.
     *
     * @throws Exception if so.
     */
    @Test
    void testViewLinkTarget() throws Exception {
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        JenkinsRule.WebClient wc = j.createWebClient().login("bobby", "bobby");
        HtmlPage page = wc.goTo("");
        Page target = Actions.clickAction(page, Messages.ManualGerritTrigger());
        assertEquals(j.getURL() + "gerrit_manual_trigger/", target.getUrl().toString().replaceFirst("(?<!/)$", "/"),
                "The link should lead to the root action");
        assertEquals(200, target.getWebResponse().getStatusCode());
    }

    /**
     * Tests that the link is hidden when no server has the manual trigger enabled, even for an Administrator.
     *
     * @throws Exception if so.
     */
    @Test
    void testViewLinkHiddenWithoutServers() throws Exception {
        JenkinsRule.WebClient wc = j.createWebClient().login("admin", "admin");
        HtmlPage page = wc.goTo("");
        assertFalse(Actions.hasAction(page, Messages.ManualGerritTrigger()),
                "The link should be hidden without any enabled server");
    }

    /**
     * Tests that the {@link ManualTriggerViewLink} always points at the root url of the action.
     */
    @Test
    void testViewLinkUrlName() {
        ManualTriggerAction action = getManualTriggerAction();
        assertEquals("/" + action.getUrlName(), new ManualTriggerViewLink(action).getUrlName());
    }

    /**
     * A simple check so that the action's config.jelly gets the correct Permission to check.
     *
     */
    @Test
    void testGetRequiredPermission() {
        ManualTriggerAction action = getManualTriggerAction();
        assertSame(PluginImpl.MANUAL_TRIGGER, action.getRequiredPermission());
    }

    //CS IGNORE LineLength FOR NEXT 4 LINES. REASON: Javadoc link.

    /**
     * Tests that a privileged user can perform a search via
     * {@link ManualTriggerAction#doGerritSearch(String, String, boolean, org.kohsuke.stapler.StaplerRequest2, org.kohsuke.stapler.StaplerResponse2)}.
     *
     * @throws Exception if so.
     */
    @Test
    void testDoGerritSearch() throws Exception {
        //add a server so that the manual trigger action URL can be accessed by users with proper access rights.
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        ManualTriggerAction action = getManualTriggerAction();
        JenkinsRule.WebClient wc = j.createWebClient().login("bobby", "bobby");

        HtmlPage page = wc.goTo(action.getUrlName());
        HtmlForm form = page.getFormByName("theSearch");
        form.getInputByName("queryString").setValue("2000");
        Page result = assertDoesNotThrow(() -> j.submit(form),
                "Bobby should have been able to access the search page");
        j.assertGoodStatus(result);
    }

    //CS IGNORE LineLength FOR NEXT 4 LINES. REASON: Javadoc link.

    /**
     * Tests that an anonymous user can not perform a search via
     * {@link ManualTriggerAction#doGerritSearch(String, String, boolean, org.kohsuke.stapler.StaplerRequest2, org.kohsuke.stapler.StaplerResponse2)}.
     *
     */
    @Test
    void testDoGerritSearchNotPermitted() {
        //add a server so that the manual trigger action URL can be accessed by users with proper access rights.
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        ManualTriggerAction action = getManualTriggerAction();
        JenkinsRule.WebClient wc = j.createWebClient();

        FailingHttpStatusCodeException e = assertThrows(FailingHttpStatusCodeException.class, () -> {
                    HtmlPage page = wc.goTo(action.getUrlName());
                    HtmlForm form = page.getFormByName("theSearch");
                    form.getInputByName("queryString").setValue("2000");
                    j.submit(form);
                }, "Anonymous should not have been able to access the search page");
        assertEquals(403, e.getStatusCode());
    }

    /**
     * Tests that the query field is wired to the auto-complete endpoint and help link is not outdated.
     *
     * @throws Exception if so.
     */
    @Test
    void testSearchQueryAutoCompleteAttributes() throws Exception {
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        ManualTriggerAction action = getManualTriggerAction();
        JenkinsRule.WebClient wc = j.createWebClient().login("bobby", "bobby");

        HtmlPage page = wc.goTo(action.getUrlName());
        HtmlForm form = page.getFormByName("theSearch");
        HtmlInput query = form.getInputByName("queryString");

        String outerHtml = query.asXml();
        assertTrue(query.getAttribute("class").contains("auto-complete"), outerHtml);
        assertTrue(query.getAttribute("autocompleteurl")
                .endsWith("/gerrit_manual_trigger/autoCompleteQuery"), outerHtml);
        assertEquals(" ", query.getAttribute("autocompletedelimchar"), outerHtml);
        assertEquals("selectedServer", query.getAttribute("filldependson"), outerHtml);
        assertEquals("status:open project:my/project", query.getAttribute("placeholder"), outerHtml);
        assertEquals("testServer", form.getInputByName("selectedServer").getValueAttribute());
        assertFalse(page.asXml().contains("Documentation/2.15"));
    }

    /**
     * Tests that the top-level server switch moves the session to the selected server.
     *
     * @throws Exception if so.
     */
    @Test
    void testSelectServerSwitchesServer() throws Exception {
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        PluginImpl.getInstance().addServer(new GerritServer("otherServer"));
        ManualTriggerAction action = getManualTriggerAction();
        JenkinsRule.WebClient wc = j.createWebClient().login("bobby", "bobby");

        HtmlPage page = wc.goTo(action.getUrlName());
        HtmlForm serverForm = page.getFormByName("theServer");
        HtmlSelect serverSelect = serverForm.getSelectByName("selectedServer");
        assertEquals("testServer", serverSelect.getSelectedOptions().get(0).getTextContent().trim());
        assertTrue(serverSelect.getAttribute("class").contains("gt-server-switch"));
        HtmlForm searchForm = page.getFormByName("theSearch");
        assertEquals("testServer", searchForm.getInputByName("selectedServer").getValueAttribute());

        HtmlPage switched = postSelectServer(wc, action, "otherServer");
        HtmlForm switchedServerForm = switched.getFormByName("theServer");
        assertEquals("otherServer", switchedServerForm.getSelectByName("selectedServer")
                .getSelectedOptions().get(0).getTextContent().trim());
        HtmlForm switchedSearchForm = switched.getFormByName("theSearch");
        assertEquals("otherServer", switchedSearchForm.getInputByName("selectedServer").getValueAttribute());
    }

    /**
     * Tests that an invalid server switch shows an error and keeps the current server.
     *
     * @throws Exception if so.
     */
    @Test
    void testSelectServerRejectsUnknownServer() throws Exception {
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        PluginImpl.getInstance().addServer(new GerritServer("otherServer"));
        ManualTriggerAction action = getManualTriggerAction();
        JenkinsRule.WebClient wc = j.createWebClient().login("bobby", "bobby");

        wc.goTo(action.getUrlName());
        HtmlPage rejected = postSelectServer(wc, action, "missingServer");

        assertTrue(rejected.asXml().contains(Messages.ErrorServerNotEnabled()));
        HtmlForm searchForm = rejected.getFormByName("theSearch");
        assertEquals("testServer", searchForm.getInputByName("selectedServer").getValueAttribute());
        HtmlForm serverForm = rejected.getFormByName("theServer");
        assertEquals("testServer", serverForm.getSelectByName("selectedServer")
                .getSelectedOptions().get(0).getTextContent().trim());
    }

    /**
     * Tests that an anonymous user can not use the server switch endpoint.
     *
     * @throws Exception if so.
     */
    @Test
    void testDoSelectServerNotPermitted() throws Exception {
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        ManualTriggerAction action = getManualTriggerAction();
        JenkinsRule.WebClient wc = j.createWebClient();
        WebRequest request = new WebRequest(
                new URL(j.getURL(), action.getUrlName() + "/selectServer"),
                HttpMethod.POST);
        request.setRequestParameters(List.of(new NameValuePair("selectedServer", "testServer")));

        FailingHttpStatusCodeException e = assertThrows(FailingHttpStatusCodeException.class,
                () -> wc.getPage(wc.addCrumb(request)));
        assertEquals(HTTP_FORBIDDEN, e.getStatusCode());
    }

    /**
     * Tests that the selected-server and search-help helpers deny access without the manual trigger permission.
     */
    @Test
    void testSelectedServerHelpersNotPermitted() {
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        ManualTriggerAction action = getManualTriggerAction();
        try (ACLContext ignored = ACL.as2(Jenkins.ANONYMOUS2)) {
            assertThrows(AccessDeniedException.class, () -> action.getSelectedServer(null));
            assertThrows(AccessDeniedException.class, () -> action.getSearchHelpUrl("testServer"));
        }
    }

    /**
     * Tests that a privileged user can use the query auto-complete endpoint.
     *
     * @throws Exception if so.
     */
    @Test
    void testDoAutoCompleteQuery() throws Exception {
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        ManualTriggerAction action = getManualTriggerAction();
        JenkinsRule.WebClient wc = j.createWebClient().login("bobby", "bobby");
        WebRequest request = new WebRequest(
                new URL(j.getURL(), action.getUrlName() + "/autoCompleteQuery"),
                HttpMethod.POST);
        request.setRequestParameters(List.of(
                new NameValuePair("value", "status:op"),
                new NameValuePair("selectedServer", "testServer")));

        Page result = wc.getPage(wc.addCrumb(request));

        j.assertGoodStatus(result);
        String body = result.getWebResponse().getContentAsString();
        assertTrue(body.contains("status:open"), "Expected status:open suggestion in " + body);
    }

    /**
     * Tests that an anonymous user can not use the query auto-complete endpoint.
     *
     * @throws Exception if so.
     */
    @Test
    void testDoAutoCompleteQueryNotPermitted() throws Exception {
        PluginImpl.getInstance().addServer(new GerritServer("testServer"));
        ManualTriggerAction action = getManualTriggerAction();
        JenkinsRule.WebClient wc = j.createWebClient();
        WebRequest request = new WebRequest(
                new URL(j.getURL(), action.getUrlName() + "/autoCompleteQuery"),
                HttpMethod.POST);
        request.setRequestParameters(List.of(new NameValuePair("value", "status:op")));

        FailingHttpStatusCodeException e = assertThrows(FailingHttpStatusCodeException.class,
                () -> wc.getPage(wc.addCrumb(request)));
        assertEquals(HTTP_FORBIDDEN, e.getStatusCode());
    }

    /**
     * Posts a server switch request and returns the redirected page.
     *
     * @param wc the web client.
     * @param action the manual trigger action.
     * @param serverName the server to select.
     * @return the page after redirect.
     * @throws Exception if so.
     */
    private HtmlPage postSelectServer(JenkinsRule.WebClient wc, ManualTriggerAction action,
                                      String serverName) throws Exception {
        WebRequest request = new WebRequest(
                new URL(j.getURL(), action.getUrlName() + "/selectServer"),
                HttpMethod.POST);
        request.setRequestParameters(List.of(new NameValuePair("selectedServer", serverName)));
        Page page = wc.getPage(wc.addCrumb(request));
        j.assertGoodStatus(page);
        return (HtmlPage)page;
    }

    /**
     * Utility method.
     * Finds and returns the Action from the Extension register.
     *
     * @return the Action
     */
    private ManualTriggerAction getManualTriggerAction() {
        return j.jenkins.getExtensionList(ManualTriggerAction.class).get(0);
    }
}
