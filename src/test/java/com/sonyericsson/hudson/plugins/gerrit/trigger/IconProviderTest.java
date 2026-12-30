package com.sonyericsson.hudson.plugins.gerrit.trigger;

import com.sonyericsson.hudson.plugins.gerrit.trigger.config.IGerritHudsonTriggerConfig;
import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.actions.RetriggerAction;
import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.actions.RetriggerAllAction;
import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.actions.manual.ManualTriggerAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.mockito.MockedStatic;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * Tests that actions and management links expose Jenkins symbol icons instead of legacy image URLs.
 */
@WithJenkins
class IconProviderTest {

    private static final String GERRIT_SYMBOL = "symbol-gerrit plugin-gerrit-trigger";
    private static final String RETRIGGER_SYMBOL = "symbol-gerrit-retrigger plugin-gerrit-trigger";

    private JenkinsRule j;

    /**
     * Sets up the Jenkins rule.
     *
     * @param rule the Jenkins rule.
     */
    @BeforeEach
    void setUp(JenkinsRule rule) {
        j = rule;
    }

    /**
     * Tests that the management link uses the Gerrit symbol.
     */
    @Test
    void testGerritManagementIcon() {
        assertEquals(GERRIT_SYMBOL, new GerritManagement().getIconFileName());
    }

    /**
     * Tests that the Gerrit server action uses the Gerrit symbol.
     */
    @Test
    void testGerritServerIcon() {
        GerritServer server = new GerritServer("testServer");
        assertEquals(GERRIT_SYMBOL, server.getIconFileName());
    }

    /**
     * Tests that the retrigger actions use the retrigger symbol.
     */
    @Test
    void testRetriggerActionIcons() {
        RetriggerAction retrigger = new RetriggerAction();
        assertEquals(RETRIGGER_SYMBOL, retrigger.getIconFileName());

        RetriggerAllAction retriggerAll = new RetriggerAllAction();
        assertEquals(RETRIGGER_SYMBOL, retriggerAll.getIconFileName());
    }

    /**
     * Tests that the manual trigger action icon is only shown when manual triggering is available.
     */
    @Test
    void testManualTriggerActionIcon() {
        ManualTriggerAction action = new ManualTriggerAction();
        try (MockedStatic<PluginImpl> plugin = mockStatic(PluginImpl.class)) {
            plugin.when(PluginImpl::getServers_).thenReturn(Collections.emptyList());
            assertFalse(action.isAvailable());
            assertNull(action.getIconFileName());

            GerritServer server = mock(GerritServer.class);
            IGerritHudsonTriggerConfig config = mock(IGerritHudsonTriggerConfig.class);
            when(config.isEnableManualTrigger()).thenReturn(true);
            when(server.getConfig()).thenReturn(config);
            plugin.when(PluginImpl::getServers_).thenReturn(Collections.singletonList(server));

            assertTrue(action.isAvailable());
            assertEquals(GERRIT_SYMBOL, action.getIconFileName());
        }
    }
}
