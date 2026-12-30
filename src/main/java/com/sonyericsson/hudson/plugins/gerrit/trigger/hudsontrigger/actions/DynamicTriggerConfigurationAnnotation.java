package com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.actions;

import com.sonyericsson.hudson.plugins.gerrit.trigger.Messages;
import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.GerritTrigger;
import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.Extension;
import hudson.model.Job;
import java.util.List;
import jenkins.management.Badge;
import jenkins.model.annotations.Annotation;
import jenkins.model.annotations.AnnotationFactory;
import org.kohsuke.accmod.Restricted;
import org.kohsuke.accmod.restrictions.NoExternalUse;

/**
 * Shows a problem with the dynamic trigger configuration of a job in the annotations of the new job page.
 * The classic job page shows it in the {@code floatingBox.jelly} of {@link GerritTriggerInformationAction}.
 */
@Restricted(NoExternalUse.class)
public class DynamicTriggerConfigurationAnnotation extends Annotation {

    private final GerritTriggerInformationAction action;

    /**
     * Constructor.
     *
     * @param job the job with the problem.
     * @param action the action holding the problem.
     */
    DynamicTriggerConfigurationAnnotation(@NonNull Job<?, ?> job, @NonNull GerritTriggerInformationAction action) {
        super(job);
        this.action = action;
    }

    /**
     * The problem, for the description.
     *
     * @return the error message.
     */
    public String getErrorMessage() {
        return action.getErrorMessage();
    }

    @NonNull
    @Override
    public String getDisplayName() {
        return Messages.DynamicTriggerConfigurationAnnotation_DisplayName();
    }

    @NonNull
    @Override
    public Badge.Severity getSeverity() {
        return Badge.Severity.DANGER;
    }

    /**
     * Creates the annotation for jobs whose dynamic trigger configuration has a problem.
     */
    @Extension
    public static final class Factory extends AnnotationFactory<Job> {
        @Override
        public Class<Job> type() {
            return Job.class;
        }

        @NonNull
        @Override
        public List<? extends Annotation> createFor(@NonNull Job target) {
            GerritTrigger trigger = GerritTrigger.getTrigger(target);
            if (trigger == null) {
                return List.of();
            }
            return trigger.getProjectActions().stream()
                    .filter(GerritTriggerInformationAction.class::isInstance)
                    .map(GerritTriggerInformationAction.class::cast)
                    .filter(GerritTriggerInformationAction::hasErrorMessage)
                    .map(action -> new DynamicTriggerConfigurationAnnotation(target, action))
                    .toList();
        }
    }
}
