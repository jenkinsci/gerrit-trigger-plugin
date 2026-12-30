package com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.actions;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import com.sonyericsson.hudson.plugins.gerrit.trigger.mock.DuplicatesUtil;
import hudson.model.FreeStyleProject;
import hudson.model.User;
import java.util.Map;
import jenkins.model.experimentalflags.UserExperimentalFlagsProperty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

/**
 * A problem with the dynamic trigger configuration is an annotation of the new job page,
 * and an error of the classic job page.
 */
@WithJenkins
class TriggerConfigurationAnnotationTest {

    private static final String ERROR = "IOException when fetching dynamic trigger url: unreachable";

    private JenkinsRule j;

    @BeforeEach
    void setUp(JenkinsRule rule) throws Exception {
        j = rule;
        j.jenkins.setSecurityRealm(j.createDummySecurityRealm());
        User.getById("classic", true)
                .addProperty(new UserExperimentalFlagsProperty(Map.of("new-job-page.flag", "false")));
        User.getById("alice", true);
    }

    @Test
    void newJobPageShowsProblemAsAnnotation() throws Exception {
        User.getById("alice", false)
                .addProperty(new UserExperimentalFlagsProperty(Map.of("new-job-page.flag", "true")));
        FreeStyleProject p = projectWithProblem();

        String page = jobPage(p, "alice");
        assertThat(page, containsString("app-annotations"));
        assertThat(page, containsString("Problem with Gerrit dynamic trigger configuration"));
        assertThat(page, containsString(ERROR));
        assertThat(page, not(containsString(">Legacy<")));
        assertThat(page, not(containsString("<div class=\"error\">")));
    }

    @Test
    void classicJobPageShowsProblemAsError() throws Exception {
        FreeStyleProject p = projectWithProblem();

        String page = jobPage(p, "classic");
        assertThat(page, containsString(ERROR));
        assertThat(page, not(containsString("app-annotations")));
    }

    @Test
    void noAnnotationWithoutProblem() throws Exception {
        User.getById("alice", false)
                .addProperty(new UserExperimentalFlagsProperty(Map.of("new-job-page.flag", "true")));
        FreeStyleProject p = DuplicatesUtil.createGerritTriggeredJob(j, "ok");

        assertThat(jobPage(p, "alice"), not(containsString("app-annotations")));
    }

    private FreeStyleProject projectWithProblem() throws Exception {
        FreeStyleProject p = DuplicatesUtil.createGerritTriggeredJob(j, "p");
        p.getAction(GerritTriggerInformationAction.class).setErrorMessage(ERROR);
        return p;
    }

    private String jobPage(FreeStyleProject p, String user) throws Exception {
        try (JenkinsRule.WebClient wc = j.createWebClient().withJavaScriptEnabled(false).login(user)) {
            return wc.goTo(p.getUrl()).getWebResponse().getContentAsString();
        }
    }
}
