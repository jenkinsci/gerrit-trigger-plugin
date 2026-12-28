/*
 * The MIT License
 *
 * Copyright 2015 Jiri Engelthaler. All rights reserved.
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

import org.htmlunit.HttpMethod;
import org.htmlunit.WebRequest;
import org.htmlunit.html.DomElement;
import org.htmlunit.html.DomNode;
import org.htmlunit.html.HtmlButton;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlInput;
import org.htmlunit.html.HtmlPage;
import org.htmlunit.html.HtmlSpan;
import org.htmlunit.html.HtmlTable;
import org.htmlunit.html.HtmlTableCell;
import org.htmlunit.util.NameValuePair;
import com.sonyericsson.hudson.plugins.gerrit.trigger.GerritServer;
import com.sonyericsson.hudson.plugins.gerrit.trigger.PluginImpl;
import com.sonyericsson.hudson.plugins.gerrit.trigger.config.Config;
import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.data.Branch;
import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.data.CompareType;
import com.sonyericsson.hudson.plugins.gerrit.trigger.mock.TestUtils;
import com.sonymobile.tools.gerrit.gerritevents.mock.SshdServerMock;
import org.apache.sshd.server.SshServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.MatcherAssert.assertThat;

/**
 * @author Jiri Engelthaler &lt;EngyCZ@gmail.com&gt;
 */
@WithJenkins
class ManualTriggerActionApprovalTest {

    private static final int VERIFIED_COLUMN = 10;
    private static final int CODE_REVIEW_COLUMN = 11;
    private static final int COLUMN_COUNT = 12;
    private static final int FIRST_RESULT_ROW = 1;
    private static final int SECOND_RESULT_ROW = 3;
    private static final int EXPECTED_RESULT_ROWS = 3;
    /**
     * An instance of Jenkins Rule.
     */
    private JenkinsRule j;

    private final String gerritServerName = "testServer";
    private final String projectName = "testProject";

    private SshdServerMock server;
    private SshServer sshd;

    /**
     * Runs before test method.
     *
     * @param rule the jenkins rule
     *
     * @throws Exception throw if so.
     */
    @BeforeEach
    void setUp(JenkinsRule rule) throws Exception {
        j = rule;
        final SshdServerMock.KeyPairFiles sshKey = SshdServerMock.generateKeyPair();

        server = new SshdServerMock();
        sshd = SshdServerMock.startServer(server);
        server.returnCommandFor("gerrit ls-projects", SshdServerMock.EofCommandMock.class);
        server.returnCommandFor("gerrit version", SshdServerMock.EofCommandMock.class);
        server.returnCommandFor("gerrit query --format=JSON --current-patch-set --commit-message \"status:open\"",
                SshdServerMock.SendQueryLastPatchSet.class);
        server.returnCommandFor("gerrit query --format=JSON --patch-sets --current-patch-set "
                                + "--commit-message \"status:open\"",
                SshdServerMock.SendQueryAllPatchSets.class);

        GerritServer gerritServer = new GerritServer(gerritServerName);
        SshdServerMock.configureFor(sshd, gerritServer);
        PluginImpl.getInstance().addServer(gerritServer);
        Config config = (Config)gerritServer.getConfig();
        config.setGerritAuthKeyFile(sshKey.getPrivateKey());
        gerritServer.start();
        gerritServer.startConnection();
    }

    /**
     * Runs after test method.
     *
     * @throws Exception throw if so.
     */
    @AfterEach
    void tearDown() throws Exception {
        server.stopServer(sshd);
        sshd = null;
    }

    /**
     * Creates a Jenkins job with a GerritTrigger listening for the first mock project.
     *
     * @throws Exception if so.
     */
    private void createMatchingJob() throws Exception {
        new TestUtils.JobBuilder(j)
                .name("matching-job")
                .serverName(gerritServerName)
                .project(CompareType.PLAIN, "project", new Branch(CompareType.PLAIN, "branch"))
                .build();
    }

    /**
     * Tests {@link ManualTriggerAction.Approval#getApprovals(net.sf.json.JSONObject, int)}.
     * With an last patchset
     *
     * @throws Exception if so.
     */
    @Test
    void testDoGerritSearchLastPatchSet() throws Exception {
        JenkinsRule.WebClient client = j.createWebClient();
        HtmlPage page = client.goTo("gerrit_manual_trigger");
        HtmlForm theSearch = page.getFormByName("theSearch");
        page = j.submit(theSearch);
        HtmlTable table = page.getElementByName("searchResultTable");
        HtmlTableCell verifiedCell = table.getCellAt(FIRST_RESULT_ROW, VERIFIED_COLUMN);
        DomNode child = verifiedCell.getFirstChild();
        assertThat(child, instanceOf(HtmlSpan.class));
        assertEquals("-1", child.getTextContent());

        HtmlTableCell codeReviewCell = table.getCellAt(FIRST_RESULT_ROW, CODE_REVIEW_COLUMN);
        child = codeReviewCell.getFirstChild();
        assertThat(child, instanceOf(HtmlSpan.class));
        assertEquals("+2", child.getTextContent());
    }

    /**
     * Tests {@link ManualTriggerAction.Approval#getApprovals(net.sf.json.JSONObject, int)}.
     * With an all patchsets
     *
     * @throws Exception if so.
     */
    @Test
    void testDoGerritSearchAllPatchSets() throws Exception {
        JenkinsRule.WebClient client = j.createWebClient();
        HtmlPage page = client.goTo("gerrit_manual_trigger");
        HtmlForm theSearch = page.getFormByName("theSearch");
        page = theSearch.getInputByName("allPatchSets").click();
        theSearch = page.getFormByName("theSearch");
        page = j.submit(theSearch);
        HtmlTable table = page.getElementByName("searchResultTable");
        HtmlTableCell verifiedCell = table.getCellAt(SECOND_RESULT_ROW, VERIFIED_COLUMN);
        DomNode child = verifiedCell.getFirstChild();
        assertThat(child, instanceOf(HtmlSpan.class));
        assertEquals("-1", child.getTextContent());

        HtmlTableCell codeReviewCell = table.getCellAt(SECOND_RESULT_ROW, CODE_REVIEW_COLUMN);
        child = codeReviewCell.getFirstChild();
        assertThat(child, instanceOf(HtmlSpan.class));
        assertEquals("+2", child.getTextContent());
    }

    /**
     * Tests the result table build form and trigger controls markup.
     *
     * @throws Exception if so.
     */
    @Test
    void testSearchResultBuildFormMarkup() throws Exception {
        createMatchingJob();
        JenkinsRule.WebClient client = j.createWebClient();
        client.getOptions().setJavaScriptEnabled(false);
        WebRequest request = new WebRequest(
                new URL(j.getURL(), "gerrit_manual_trigger/gerritSearch"), HttpMethod.POST);
        request.setRequestParameters(List.of(
                new NameValuePair("queryString", "status:open"),
                new NameValuePair("selectedServer", gerritServerName),
                new NameValuePair("allPatchSets", "false")));
        HtmlPage page = (HtmlPage)client.getPage(client.addCrumb(request));

        HtmlForm buildForm = page.getFormByName("theBuild");
        assertTrue(buildForm.getActionAttribute().endsWith("build"));
        HtmlTable resultTable = page.getElementByName("searchResultTable");
        assertEquals(COLUMN_COUNT, resultTable.getByXPath("./colgroup/col").size());
        assertEquals(COLUMN_COUNT, resultTable.getByXPath("./thead/tr[1]/th").size());
        assertFalse(resultTable.getAttribute("data-resize-label").isEmpty());
        DomElement projectHeader = page.getFirstByXPath(
                "//table[@name='searchResultTable']/thead/tr[1]/th[button[@data-sort-column='project']]");
        assertNotNull(projectHeader);
        assertEquals("none", projectHeader.getAttribute("aria-sort"));
        List<DomElement> projectRows = resultTable.getByXPath(
                "./tbody/tr[not(contains(@class,'gDetails'))]");
        assertFalse(projectRows.isEmpty());
        for (DomElement row : projectRows) {
            assertFalse(row.getAttribute("data-project").isEmpty());
        }
        List<HtmlButton> rowButtons = buildForm.getByXPath(".//button[@name='selectedIds']");
        List<HtmlInput> rowCheckboxes = buildForm.getByXPath(".//input[@name='selectedRow']");
        assertFalse(rowButtons.isEmpty());
        assertEquals(rowButtons.size(), rowCheckboxes.size());
        for (int i = 0; i < rowButtons.size(); i++) {
            HtmlButton rowButton = rowButtons.get(i);
            assertEquals(rowCheckboxes.get(i).getValueAttribute(), rowButton.getValueAttribute());
            assertTrue(rowButton.getAttribute("class").contains("gt-search__trigger"));
            assertFalse(rowButton.getAttribute("title").isEmpty());
            assertFalse(rowButton.getAttribute("aria-label").isEmpty());
        }
        HtmlButton bulkButton = (HtmlButton)page.getElementById("gt-trigger-selected");
        assertNotNull(bulkButton);
        assertEquals("submit", bulkButton.getType());
        assertFalse(bulkButton.hasAttribute("name"));

        HtmlButton detailsToggle = page.getFirstByXPath(
                ".//button[contains(@class,'gt-search__details')]");
        assertNotNull(detailsToggle);
        assertEquals("button", detailsToggle.getTypeAttribute());
        assertEquals("false", detailsToggle.getAttribute("aria-expanded"));
        assertTrue(detailsToggle.getAttribute("aria-controls").startsWith("rowDetails"));
        assertTrue(page.getByXPath("//a[contains(@class,'gt-search__details')]").isEmpty());
        assertTrue(page.getByXPath("//tr[contains(@class,'gDetails')]//input[@type='hidden']").isEmpty());
        assertNull(page.getElementById("selectedIds"));

        DomElement selectAllLabel = page.getElementById("gt-select-all-label");
        assertNotNull(selectAllLabel);
        assertTrue(selectAllLabel.hasAttribute("hidden"));
        DomElement clearButton = page.getElementById("gt-clear-selection");
        assertNotNull(clearButton);
        assertTrue(clearButton.hasAttribute("hidden"));
        DomElement selectedCount = page.getElementById("gt-selected-count-label");
        assertNotNull(selectedCount);
        assertTrue(selectedCount.hasAttribute("hidden"));
        assertNull(page.getElementById("side-panel"));
        assertNull(page.getElementById("gt-side-panel-resizer"));
        assertNotNull(page.getFirstByXPath("//div[contains(@class,'gt-manual-trigger')]"));
        assertNotNull(page.getFirstByXPath("//h1[contains(@class,'gt-page-title')]"));
        assertNull(page.getFirstByXPath("//div[contains(@class,'gt-top-area')]//h1"));
        assertNotNull(page.getFirstByXPath(
                "//div[contains(@class,'gt-top-area')]//form[@name='theSearch' and contains(@class,'gt-search-form')]"));
        assertNotNull(page.getFirstByXPath(
                "//div[contains(@class,'gt-search-row')]//input[@name='queryString']"));
        assertNotNull(page.getFirstByXPath(
                "//div[contains(@class,'gt-search-row')]//input[@name='allPatchSets']"));
        assertNotNull(page.getFirstByXPath(
                "//div[contains(@class,'gt-search-row')]//a[contains(@class,'gt-search-help')]"));
        assertNotNull(page.getFirstByXPath("//p[contains(@class,'gt-server-static')]"));
        assertNotNull(page.getFirstByXPath("//div[contains(@class,'gt-results-area')]//form[@name='theBuild']"));
        DomElement monitor = page.getElementById("triggerMonitor");
        assertNotNull(monitor);
        assertTrue(monitor.getTextContent().contains("No triggered builds yet"));
        assertTrue(monitor.getAttribute("class").contains("gt-trigger-monitor--empty"));
        assertNull(page.getFirstByXPath(
                "//table[@name='searchResultTable']/thead//th[normalize-space(.)='Trigger']"));
    }

    /**
     * Tests that the trigger monitor appears in the top area above search without a side panel.
     *
     * @throws Exception if so.
     */
    @Test
    void testTriggerMonitorAboveSearch() throws Exception {
        createMatchingJob();
        JenkinsRule.WebClient client = j.createWebClient();
        WebRequest search = new WebRequest(
                new URL(j.getURL(), "gerrit_manual_trigger/gerritSearch"), HttpMethod.POST);
        search.setRequestParameters(List.of(
                new NameValuePair("queryString", "status:open"),
                new NameValuePair("selectedServer", gerritServerName),
                new NameValuePair("allPatchSets", "false")));
        HtmlPage page = (HtmlPage)client.getPage(client.addCrumb(search));
        assertNull(page.getElementById("side-panel"));
        DomElement emptyMonitor = page.getElementById("triggerMonitor");
        assertNotNull(emptyMonitor);
        assertTrue(emptyMonitor.getTextContent().contains("No triggered builds yet"));
        assertTrue(emptyMonitor.getAttribute("class").contains("gt-trigger-monitor--empty"));

        HtmlButton rowButton = page.getFirstByXPath(
                "//form[@name='theBuild']//button[@name='selectedIds']");
        assertNotNull(rowButton);
        WebRequest build = new WebRequest(
                new URL(j.getURL(), "gerrit_manual_trigger/build"), HttpMethod.POST);
        build.setRequestParameters(List.of(
                new NameValuePair("selectedIds", rowButton.getValueAttribute())));
        HtmlPage triggered = (HtmlPage)client.getPage(client.addCrumb(build));

        assertNull(triggered.getElementById("side-panel"));
        assertNull(triggered.getElementById("gt-side-panel-resizer"));
        DomElement monitor = triggered.getElementById("triggerMonitor");
        assertNotNull(monitor);
        assertFalse(monitor.getAttribute("class").contains("gt-trigger-monitor--empty"));
        assertNotNull(triggered.getFirstByXPath(
                "//section[@id='triggerMonitor']//ul[contains(@class,'gt-trigger-monitor__events')]"));
        assertTrue(triggered.getByXPath(
                "//div[contains(@class,'gt-top-area')]//*[@id='triggerMonitor']"
                        + "/following::form[@name='theSearch']").size() > 0);
    }

    /**
     * Tests that rows without a matching GerritTrigger listener hide trigger and selection controls.
     *
     * @throws Exception if so.
     */
    @Test
    void testRowsWithoutListenerHideTriggerAndSelectionControls() throws Exception {
        createMatchingJob();
        JenkinsRule.WebClient client = j.createWebClient();
        client.getOptions().setJavaScriptEnabled(false);
        WebRequest request = new WebRequest(
                new URL(j.getURL(), "gerrit_manual_trigger/gerritSearch"), HttpMethod.POST);
        request.setRequestParameters(List.of(
                new NameValuePair("queryString", "status:open"),
                new NameValuePair("selectedServer", gerritServerName),
                new NameValuePair("allPatchSets", "false")));
        HtmlPage page = (HtmlPage)client.getPage(client.addCrumb(request));

        List<DomElement> rows = page.getByXPath(
                "//table[@name='searchResultTable']/tbody/tr[not(contains(@class,'gDetails'))]");
        assertEquals(EXPECTED_RESULT_ROWS, rows.size());
        for (DomElement row : rows) {
            List<DomElement> triggers = row.getByXPath(".//button[@name='selectedIds']");
            List<DomElement> checkboxes = row.getByXPath(".//input[@name='selectedRow']");
            List<DomElement> noTrigger = row.getByXPath(
                    ".//span[contains(@class,'gt-search__no-trigger')]");
            if ("project".equals(row.getAttribute("data-project"))) {
                assertEquals(1, triggers.size());
                assertEquals(1, checkboxes.size());
                assertTrue(noTrigger.isEmpty());
            } else {
                assertTrue(triggers.isEmpty());
                assertTrue(checkboxes.isEmpty());
                assertEquals(1, noTrigger.size());
                assertFalse(noTrigger.get(0).getAttribute("title").isEmpty());
                assertTrue(noTrigger.get(0).asXml().contains("icon-sm"));
            }
        }
    }

    /**
     * Tests selection toolbar and details toggle behavior with JavaScript enabled.
     *
     * @throws Exception if so.
     */
    @Test
    void testSelectionToolbarBehavior() throws Exception {
        createMatchingJob();
        JenkinsRule.WebClient client = j.createWebClient();
        HtmlPage page = client.goTo("gerrit_manual_trigger");
        page = j.submit(page.getFormByName("theSearch"));

        DomElement container = page.querySelector(".gt-manual-trigger");
        assertTrue(container.getAttribute("class").contains("gt-top-area-ready"));
        DomElement selectAllLabel = page.getElementById("gt-select-all-label");
        assertFalse(selectAllLabel.hasAttribute("hidden"));
        HtmlButton bulkButton = (HtmlButton)page.getElementById("gt-trigger-selected");
        assertTrue(bulkButton.isDisabled());

        HtmlInput checkbox = page.getFirstByXPath(".//input[@name='selectedRow']");
        assertNotNull(checkbox);
        HtmlInput selectAll = (HtmlInput)page.getElementById("gt-select-all");
        selectAll.click();
        assertTrue(checkbox.isChecked());
        assertFalse(bulkButton.isDisabled());

        HtmlButton clearButton = (HtmlButton)page.getElementById("gt-clear-selection");
        clearButton.click();
        assertFalse(checkbox.isChecked());
        assertEquals("0", page.getElementById("gt-selected-count").getTextContent().trim());
        assertTrue(bulkButton.isDisabled());

        checkbox.click();
        assertEquals("1", page.getElementById("gt-selected-count").getTextContent().trim());
        assertFalse(bulkButton.isDisabled());

        HtmlButton detailsButton = page.getFirstByXPath(
                ".//button[contains(@class,'gt-search__details')]");
        assertNotNull(detailsButton);
        detailsButton.click();
        assertEquals("true", detailsButton.getAttribute("aria-expanded"));
        DomElement details = page.getElementById(detailsButton.getAttribute("aria-controls"));
        assertNotNull(details);
        assertFalse(details.getAttribute("class").contains("jenkins-hidden"));

        List<DomElement> resizers = page.getByXPath(
                "//table[@name='searchResultTable']/thead/tr[1]/th/span[contains(@class,'gt-col-resizer')]");
        assertEquals(COLUMN_COUNT, resizers.size());
        assertEquals("separator", resizers.get(0).getAttribute("role"));
        assertEquals("vertical", resizers.get(0).getAttribute("aria-orientation"));
        assertEquals("0", resizers.get(0).getAttribute("tabindex"));
    }

    /**
     * Tests sorting result rows by project with JavaScript enabled.
     *
     * @throws Exception if so.
     */
    @Test
    void testProjectColumnSorting() throws Exception {
        createMatchingJob();
        JenkinsRule.WebClient client = j.createWebClient();
        HtmlPage page = client.goTo("gerrit_manual_trigger");
        page = j.submit(page.getFormByName("theSearch"));

        DomElement projectHeader = page.getFirstByXPath(
                "//table[@name='searchResultTable']/thead/tr[1]/th[button[@data-sort-column='project']]");
        assertNotNull(projectHeader);
        assertEquals("none", projectHeader.getAttribute("aria-sort"));
        HtmlButton sortButton = projectHeader.getFirstByXPath(
                ".//button[@data-sort-column='project']");
        assertNotNull(sortButton);

        assertEquals(List.of("project", "zeta/project", "alpha/project"), orderedProjects(page));
        assertRowGroupsPaired(page);

        HtmlInput checkbox = page.getFirstByXPath(".//input[@name='selectedRow']");
        assertNotNull(checkbox);
        String selectedValue = checkbox.getValueAttribute();
        checkbox.click();
        assertEquals("1", page.getElementById("gt-selected-count").getTextContent().trim());

        sortButton.click();
        assertEquals("ascending", projectHeader.getAttribute("aria-sort"));
        assertEquals(List.of("alpha/project", "project", "zeta/project"), orderedProjects(page));
        assertRowGroupsPaired(page);
        assertTrue(checkbox.isChecked());
        assertEquals(selectedValue, checkbox.getValueAttribute());
        assertEquals("1", page.getElementById("gt-selected-count").getTextContent().trim());

        sortButton.click();
        assertEquals("descending", projectHeader.getAttribute("aria-sort"));
        assertEquals(List.of("zeta/project", "project", "alpha/project"), orderedProjects(page));
        assertRowGroupsPaired(page);
        assertTrue(checkbox.isChecked());

        sortButton.click();
        assertEquals("none", projectHeader.getAttribute("aria-sort"));
        assertEquals(List.of("project", "zeta/project", "alpha/project"), orderedProjects(page));
        assertRowGroupsPaired(page);
        assertTrue(checkbox.isChecked());
    }

    /**
     * Returns the project attribute of result rows in current DOM order.
     *
     * @param page the page.
     * @return the ordered project names.
     */
    private List<String> orderedProjects(HtmlPage page) {
        List<DomElement> rows = page.getByXPath(
                "//table[@name='searchResultTable']/tbody/tr[not(contains(@class,'gDetails'))]");
        List<String> projects = new ArrayList<>();
        for (DomElement row : rows) {
            projects.add(row.getAttribute("data-project"));
        }
        return projects;
    }

    /**
     * Verifies that every result row is immediately followed by its details row.
     *
     * @param page the page.
     */
    private void assertRowGroupsPaired(HtmlPage page) {
        List<DomElement> rows = page.getByXPath(
                "//table[@name='searchResultTable']/tbody/tr[not(contains(@class,'gDetails'))]");
        for (DomElement row : rows) {
            List<DomElement> siblings = row.getByXPath("following-sibling::*[1]");
            assertEquals(1, siblings.size(), "details row must follow " + row.getId());
            DomElement details = siblings.get(0);
            assertTrue(details.getAttribute("class").contains("gDetails"));
            assertEquals("rowDetails" + row.getId(), details.getId());
        }
    }
}
