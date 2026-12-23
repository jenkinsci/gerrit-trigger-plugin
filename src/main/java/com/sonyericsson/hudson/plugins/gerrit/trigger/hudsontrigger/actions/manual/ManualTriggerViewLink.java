/*
 *  The MIT License
 *
 *  Copyright 2026 Robert Sandell. All rights reserved.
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

import hudson.Extension;
import hudson.ExtensionList;
import hudson.model.Action;
import hudson.model.TransientViewActionFactory;
import hudson.model.View;

import java.util.Collections;
import java.util.List;

/**
 * Shows the link to the {@link ManualTriggerAction} in the side panel of the dashboard views.
 * <p>
 * Since Jenkins 2.507 a {@link hudson.model.RootAction} is no longer rendered on the dashboard,
 * only the actions contributed by a {@link TransientViewActionFactory} are.
 * The link is a plain delegate, visibility and permission checks are done by the {@link ManualTriggerAction}.
 */
public class ManualTriggerViewLink implements Action {

    private final ManualTriggerAction delegate;

    /**
     * Standard constructor.
     *
     * @param delegate the action to link to.
     */
    public ManualTriggerViewLink(ManualTriggerAction delegate) {
        this.delegate = delegate;
    }

    @Override
    public String getIconFileName() {
        return delegate.getIconFileName();
    }

    @Override
    public String getDisplayName() {
        return delegate.getDisplayName();
    }

    /**
     * The absolute (from context root) url of the {@link ManualTriggerAction}, regardless of the current view.
     *
     * @return the url.
     */
    @Override
    public String getUrlName() {
        return "/" + delegate.getUrlName();
    }

    /**
     * Adds the {@link ManualTriggerViewLink} to all views.
     */
    @Extension
    public static class Factory extends TransientViewActionFactory {
        @Override
        public List<Action> createFor(View v) {
            ManualTriggerAction action = ExtensionList.lookupSingleton(ManualTriggerAction.class);
            if (!action.isAvailable()) {
                return Collections.emptyList();
            }
            return Collections.singletonList(new ManualTriggerViewLink(action));
        }
    }
}
