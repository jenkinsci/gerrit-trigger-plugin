package com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.events;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.sonyericsson.hudson.plugins.gerrit.trigger.mock.Setup;
import com.sonymobile.tools.gerrit.gerritevents.dto.events.CommentAdded;
import com.sonymobile.tools.gerrit.gerritevents.dto.events.PatchsetCreated;

/**
 * Tests for {@link PluginCommentAddedContainsEvent}.
 */
class PluginCommentAddedContainsEventTest {

    /**
     * A comment that contains the configured text triggers.
     */
    @Test
    void matchesCommentContainingTheText() {
        CommentAdded event = Setup.createCommentAdded();
        event.setComment("Patch Set 1:\n\nrecheck please");

        assertTrue(new PluginCommentAddedContainsEvent("recheck").match(event));
    }

    /**
     * A comment that does not contain the configured text does not trigger.
     */
    @Test
    void doesNotMatchOtherComments() {
        CommentAdded event = Setup.createCommentAdded();
        event.setComment("Patch Set 1: Code-Review+1");

        assertFalse(new PluginCommentAddedContainsEvent("recheck").match(event));
    }

    /**
     * A comment-added event without a comment (for example a vote only) must not throw
     * a NullPointerException from the regular expression matcher.
     */
    @Test
    void doesNotMatchEventWithoutComment() {
        CommentAdded event = Setup.createCommentAdded();
        event.setComment(null);

        assertFalse(new PluginCommentAddedContainsEvent("recheck").match(event));
    }

    /**
     * Other event types never match.
     */
    @Test
    void doesNotMatchOtherEventTypes() {
        PatchsetCreated event = Setup.createPatchsetCreated();

        assertFalse(new PluginCommentAddedContainsEvent("recheck").match(event));
    }
}
