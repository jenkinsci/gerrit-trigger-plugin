/*
 *  The MIT License
 *
 *  Copyright 2010 Sony Mobile Communications Inc. All rights reserved.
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
package com.sonyericsson.hudson.plugins.gerrit.trigger.config;

import com.sonyericsson.hudson.plugins.gerrit.trigger.hudsontrigger.data.BuildCancellationPolicy;
import com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues;
import com.sonymobile.tools.gerrit.gerritevents.dto.attr.Provider;
import com.sonymobile.tools.gerrit.gerritevents.dto.events.ChangeBasedEvent;
import com.sonymobile.tools.gerrit.gerritevents.dto.events.GerritTriggeredEvent;
import com.sonymobile.tools.gerrit.gerritevents.dto.rest.Notify;
import com.cloudbees.jenkins.plugins.sshcredentials.SSHUserPrivateKey;
import com.sonymobile.tools.gerrit.gerritevents.ssh.Authentication;
import com.sonymobile.tools.gerrit.gerritevents.watchdog.WatchTimeExceptionData;
import com.sonymobile.tools.gerrit.gerritevents.watchdog.WatchTimeExceptionData.Time;
import com.sonymobile.tools.gerrit.gerritevents.watchdog.WatchTimeExceptionData.TimeSpan;
import com.sonyericsson.hudson.plugins.gerrit.trigger.VerdictCategory;

import hudson.Util;
import hudson.util.Secret;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

import org.apache.http.auth.Credentials;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.kohsuke.stapler.DataBoundConstructor;
import org.kohsuke.stapler.StaplerRequest2;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.Calendar;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.TimeUnit;

//CS IGNORE LineLength FOR NEXT 11 LINES. REASON: static import.
import static com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_BUILD_SCHEDULE_DELAY;
import static com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_GERRIT_AUTH_KEY_FILE;
import static com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_GERRIT_AUTH_KEY_FILE_PASSWORD;
import static com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_GERRIT_HOSTNAME;
import static com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_GERRIT_SSH_PORT;
import static com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_GERRIT_PROXY;
import static com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_GERRIT_USERNAME;
import static com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_NR_OF_RECEIVING_WORKER_THREADS;
import static com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_NR_OF_SENDING_WORKER_THREADS;

/**
 * Configuration bean for the global configuration.
 *
 * @author Robert Sandell &lt;robert.sandell@sonyericsson.com&gt;
 */
public class Config implements IGerritHudsonTriggerConfig {

    /**
     * Default verified vote to Gerrit when a build is started.
     */
    public static final int DEFAULT_GERRIT_BUILD_STARTED_VERIFIED_VALUE = 0;
    /**
     * Default verified vote to Gerrit when a build is unstable.
     */
    public static final int DEFAULT_GERRIT_BUILD_UNSTABLE_VERIFIED_VALUE = 0;
    /**
     * Default verified vote to Gerrit when a build is failed.
     */
    public static final int DEFAULT_GERRIT_BUILD_FAILURE_VERIFIED_VALUE = -1;
    /**
     * Default verified vote to Gerrit when a build is successful.
     */
    public static final int DEFAULT_GERRIT_BUILD_SUCCESSFUL_VERIFIED_VALUE = 1;
    /**
     * Default verified vote to Gerrit when a build is not built.
     */
    public static final int DEFAULT_GERRIT_BUILD_NOT_BUILT_VERIFIED_VALUE = 0;
    /**
     * Default verified vote to Gerrit when a build is aborted.
     */
    public static final int DEFAULT_GERRIT_BUILD_ABORTED_VERIFIED_VALUE = 0;
   /**
-     * Default code review vote to Gerrit when a build is started.
     */
    public static final int DEFAULT_GERRIT_BUILD_STARTED_CODE_REVIEW_VALUE = 0;
   /**
     * Default code review vote to Gerrit when a build is unstable.
     */
    public static final int DEFAULT_GERRIT_BUILD_UNSTABLE_CODE_REVIEW_VALUE = -1;
   /**
     * Default code review vote to Gerrit when a build is failed.
     */
    public static final int DEFAULT_GERRIT_BUILD_FAILURE_CODE_REVIEW_VALUE = 0;
    /**
     * Default code review vote to Gerrit when a build is successful.
     */
    public static final int DEFAULT_GERRIT_BUILD_SUCCESSFUL_CODE_REVIEW_VALUE = 0;
    /**
     * Default code review vote to Gerrit when a build is not built.
     */
    public static final int DEFAULT_GERRIT_BUILD_NOT_BUILT_CODE_REVIEW_VALUE = 0;
    /**
     * Default code review vote to Gerrit when a build is aborted.
     */
    public static final int DEFAULT_GERRIT_BUILD_ABORTED_CODE_REVIEW_VALUE = 0;
    /**
     * Default value indicating if the Gerrit server should be used to fetch project names.
     */
    public static final boolean DEFAULT_ENABLE_PROJECT_AUTO_COMPLETION = true;
    /**
     * Default value for the dynamic config refresh interval.
     */
    public static final int DEFAULT_DYNAMIC_CONFIG_REFRESH_INTERVAL = 30;

    /**
     * Default value showing how many seconds between startup and initial project list fetch.
     */
    public static final int DEFAULT_PROJECT_LIST_FETCH_DELAY = 0;
    /**
     * Default value showing how many seconds between project list fetches.
     * <p>Only used for Gerrit servers with version &lt; 2.12</p>
     */
    public static final int DEFAULT_PROJECT_LIST_REFRESH_INTERVAL = 3600;
    /**
     * Default timeout value in minutes for the connection watchdog.
     */
    public static final int DEFAULT_GERRIT_WATCHDOG_TIMEOUT_MINUTES = 0;
    /**
     * Default manual trigger enabled.
     */
    public static final boolean DEFAULT_ENABLE_MANUAL_TRIGGER = true;
    /**
     * Default plug-in messages enabled.
     */
    public static final boolean DEFAULT_ENABLE_PLUGIN_MESSAGES = true;
    /**
     * Default topic association enabled.
     */
    public static final boolean DEFAULT_ENABLE_TOPIC_ASSOCIATION = false;
    /**
     * Default value for the option to allow triggering on messages for any user.
     */
    public static final boolean DEFAULT_TRIGGER_ON_ALL_COMMENTS = false;
    /**
     * Default value for {@link #isGerritBuildCurrentPatchesOnly()}.
     */
    public static final boolean DEFAULT_BUILD_CURRENT_PATCHES_ONLY = false;
    /**
     * Global default for notification level.
     */
    public static final Notify DEFAULT_NOTIFICATION_LEVEL = Notify.ALL;
    /**
     * Default value for {@link #isUseHttpsPoller()}.
     */
    public static final boolean DEFAULT_USE_HTTPS_POLLER =
        com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_USE_HTTPS_POLLER;
    /**
     * Default value for {@link #getHttpsPollInterval()}.
     */
    public static final int DEFAULT_HTTPS_POLL_INTERVAL =
        com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_HTTPS_POLL_INTERVAL;
    /**
     * Default value for {@link #getHttpsPollMaxChanges()}.
     */
    public static final int DEFAULT_HTTPS_POLL_MAX_CHANGES =
        com.sonymobile.tools.gerrit.gerritevents.GerritDefaultValues.DEFAULT_HTTPS_POLL_MAX_CHANGES;

    /**
     * Value of the "gerritAuthMethod" radio button on the configuration page that selects SSH credentials.
     */
    public static final String AUTH_METHOD_CREDENTIALS = "credentials";

    /**
     * Value of the "gerritAuthMethod" radio button on the configuration page that selects the key file.
     */
    public static final String AUTH_METHOD_KEY_FILE = "keyFile";

    private static final Logger logger = LoggerFactory.getLogger(Config.class);

    private String gerritHostName;
    private int gerritSshPort;
    private String gerritProxy;
    private String gerritUserName;
    private String gerritEMail;
    private File gerritAuthKeyFile;
    private Secret gerritAuthKeyFilePassword;
    /**
     * Id of an SSH private key credential; when set it is used instead of {@link #gerritAuthKeyFile}.
     */
    private String gerritCredentialsId;
    private boolean useRestApi;
    private String gerritHttpUserName;
    private Secret gerritHttpPassword;
    private boolean restCodeReview;
    private boolean restVerified;
    private boolean useHttpsPoller;
    private int httpsPollInterval;
    private int httpsPollMaxChanges;
    @Deprecated
    private transient boolean gerritBuildCurrentPatchesOnly;
    @Deprecated
    private transient int numberOfWorkerThreads;
    @Deprecated
    private transient String gerritVerifiedCmdBuildSuccessful;
    @Deprecated
    private transient String gerritVerifiedCmdBuildUnstable;
    @Deprecated
    private transient String gerritVerifiedCmdBuildFailed;
    @Deprecated
    private transient String gerritVerifiedCmdBuildStarted;
    @Deprecated
    private transient String gerritVerifiedCmdBuildNotBuilt;
    @Deprecated
    private transient String gerritVerifiedCmdBuildAborted;
    private String gerritFrontEndUrl;
    @Deprecated
    private transient Integer gerritBuildStartedVerifiedValue;
    @Deprecated
    private transient Integer gerritBuildSuccessfulVerifiedValue;
    @Deprecated
    private transient Integer gerritBuildFailedVerifiedValue;
    @Deprecated
    private transient Integer gerritBuildUnstableVerifiedValue;
    @Deprecated
    private transient Integer gerritBuildNotBuiltVerifiedValue;
    @Deprecated
    private transient Integer gerritBuildAbortedVerifiedValue;
    @Deprecated
    private transient Integer gerritBuildStartedCodeReviewValue;
    @Deprecated
    private transient Integer gerritBuildSuccessfulCodeReviewValue;
    @Deprecated
    private transient Integer gerritBuildFailedCodeReviewValue;
    @Deprecated
    private transient Integer gerritBuildUnstableCodeReviewValue;
    @Deprecated
    private transient Integer gerritBuildNotBuiltCodeReviewValue;
    @Deprecated
    private transient Integer gerritBuildAbortedCodeReviewValue;
    private boolean enableManualTrigger;
    private boolean enablePluginMessages;
    private boolean triggerOnAllComments;
    @Deprecated
    private transient int numberOfSendingWorkerThreads;
    private int buildScheduleDelay;
    private int dynamicConfigRefreshInterval;
    private boolean enableProjectAutoCompletion;
    private int projectListRefreshInterval;
    @Deprecated
    private transient boolean loadProjectListOnStartup;
    private int projectListFetchDelay;
    private List<VerdictCategory> categories;
    private ReplicationConfig replicationConfig;
    private int watchdogTimeoutMinutes;
    private WatchTimeExceptionData watchTimeExceptionData;
    private Notify notificationLevel;
    private BuildCancellationPolicy buildCurrentPatchesOnly;
    private boolean voteSameTopic;
    private GerritVoteValues voteValues;
    private GerritCommandTemplates commandTemplates;

    /**
     * Constructor.
     *
     * @param formData the data.
     */
    public Config(JSONObject formData) {
        setValues(formData);
    }

    /**
     * Copy constructor.
     *
     * @param config the Config object to be copied.
     */
    public Config(IGerritHudsonTriggerConfig config) {
        gerritHostName = config.getGerritHostName();
        gerritSshPort = config.getGerritSshPort();
        gerritProxy = config.getGerritProxy();
        gerritUserName = config.getGerritUserName();
        gerritEMail = config.getGerritEMail();
        notificationLevel = config.getNotificationLevel();
        gerritAuthKeyFile = new File(config.getGerritAuthKeyFile().getPath());
        gerritAuthKeyFilePassword = Secret.fromString(config.getGerritAuthKeyFilePassword());
        gerritCredentialsId = config.getGerritCredentialsId();
        useRestApi = config.isUseRestApi();
        gerritHttpUserName = config.getGerritHttpUserName();
        gerritHttpPassword = Secret.fromString(config.getGerritHttpPassword());
        restCodeReview = config.isRestCodeReview();
        restVerified = config.isRestVerified();
        useHttpsPoller = config.isUseHttpsPoller();
        httpsPollInterval = config.getHttpsPollInterval();
        httpsPollMaxChanges = config.getHttpsPollMaxChanges();
        gerritBuildCurrentPatchesOnly = config.isGerritBuildCurrentPatchesOnly();
        numberOfWorkerThreads = config.getNumberOfReceivingWorkerThreads();
        numberOfSendingWorkerThreads = config.getNumberOfSendingWorkerThreads();
        voteValues = GerritVoteValues.fromConfig(config);
        commandTemplates = GerritCommandTemplates.fromConfig(config);
        gerritFrontEndUrl = config.getGerritFrontEndUrl();
        enableManualTrigger = config.isEnableManualTrigger();
        enablePluginMessages = config.isEnablePluginMessages();
        triggerOnAllComments = config.isTriggerOnAllComments();
        buildScheduleDelay = config.getBuildScheduleDelay();
        dynamicConfigRefreshInterval = config.getDynamicConfigRefreshInterval();
        enableProjectAutoCompletion = config.isEnableProjectAutoCompletion();
        projectListFetchDelay = config.getProjectListFetchDelay();
        projectListRefreshInterval = config.getProjectListRefreshInterval();
        if (config.getCategories() != null) {
            categories = new LinkedList<>();
            for (VerdictCategory cat : config.getCategories()) {
                categories.add(new VerdictCategory(cat.getVerdictValue(), cat.getVerdictDescription()));
            }
        }
        if (config.getReplicationConfig() != null) {
            replicationConfig = new ReplicationConfig(config.getReplicationConfig());
        }
        watchdogTimeoutMinutes = config.getWatchdogTimeoutMinutes();
        watchTimeExceptionData = addWatchTimeExceptionData(config.getExceptionData());
    }

    /**
     * Sets the key file and its password from form data.
     *
     * @param formData the form data holding gerritAuthKeyFile and gerritAuthKeyFilePassword.
     */
    private void setAuthKeyFileValues(JSONObject formData) {
        String file = formData.optString("gerritAuthKeyFile", null);
        if (file != null) {
            gerritAuthKeyFile = new File(file);
        } else {
            gerritAuthKeyFile = DEFAULT_GERRIT_AUTH_KEY_FILE;
        }
        gerritAuthKeyFilePassword = Secret.fromString(formData.optString(
                "gerritAuthKeyFilePassword",
                DEFAULT_GERRIT_AUTH_KEY_FILE_PASSWORD));
    }

    @Override
    public void setValues(JSONObject formData) {
        gerritHostName = formData.optString("gerritHostName", DEFAULT_GERRIT_HOSTNAME);
        gerritSshPort = formData.optInt("gerritSshPort", DEFAULT_GERRIT_SSH_PORT);
        gerritProxy = formData.optString("gerritProxy", DEFAULT_GERRIT_PROXY);
        gerritEMail = formData.optString("gerritEMail", "");
        notificationLevel = Notify.valueOf(formData.optString("notificationLevel",
                Config.DEFAULT_NOTIFICATION_LEVEL.toString()));
        JSONObject authMethod = formData.optJSONObject("gerritAuthMethod");
        if (authMethod == null) {
            gerritUserName = formData.optString("gerritUserName", DEFAULT_GERRIT_USERNAME);
            setAuthKeyFileValues(formData);
            gerritCredentialsId = Util.fixEmptyAndTrim(formData.optString("gerritCredentialsId", null));
        } else if (AUTH_METHOD_CREDENTIALS.equals(authMethod.optString("value"))) {
            // The user name and key file fields are not submitted, keep them as they are.
            gerritCredentialsId = Util.fixEmptyAndTrim(authMethod.optString("gerritCredentialsId", null));
        } else {
            gerritUserName = authMethod.optString("gerritUserName", DEFAULT_GERRIT_USERNAME);
            setAuthKeyFileValues(authMethod);
            gerritCredentialsId = null;
        }

        if (formData.has("buildCurrentPatchesOnly")) {
            JSONObject currentPatchesOnly = formData.getJSONObject("buildCurrentPatchesOnly");
            buildCurrentPatchesOnly = BuildCancellationPolicy.createPolicyFromJSON(currentPatchesOnly);
        } else {
            buildCurrentPatchesOnly = new BuildCancellationPolicy();
        }

        voteSameTopic = formData.optBoolean("voteSameTopic", false);

        numberOfWorkerThreads = formData.optInt(
                "numberOfReceivingWorkerThreads",
                DEFAULT_NR_OF_RECEIVING_WORKER_THREADS);
        if (numberOfWorkerThreads <= 0) {
            numberOfWorkerThreads = DEFAULT_NR_OF_RECEIVING_WORKER_THREADS;
        }
        numberOfSendingWorkerThreads = formData.optInt(
                "numberOfSendingWorkerThreads",
                DEFAULT_NR_OF_SENDING_WORKER_THREADS);
        if (numberOfSendingWorkerThreads <= 0) {
            numberOfSendingWorkerThreads = DEFAULT_NR_OF_SENDING_WORKER_THREADS;
        }

        voteValues = new GerritVoteValues(formData);
        commandTemplates = new GerritCommandTemplates(formData);
        gerritFrontEndUrl = formData.optString(
                "gerritFrontEndUrl",
                DEFAULT_GERRIT_HOSTNAME);
        enableManualTrigger = formData.optBoolean(
                "enableManualTrigger",
                DEFAULT_ENABLE_MANUAL_TRIGGER);
        enablePluginMessages = formData.optBoolean(
                "enablePluginMessages",
                DEFAULT_ENABLE_PLUGIN_MESSAGES);
        triggerOnAllComments = formData.optBoolean(
                "triggerOnAllComments",
                DEFAULT_TRIGGER_ON_ALL_COMMENTS);
        buildScheduleDelay = formData.optInt(
                "buildScheduleDelay",
                DEFAULT_BUILD_SCHEDULE_DELAY);
        if (buildScheduleDelay < 0) {
            buildScheduleDelay = 0;
        }
        dynamicConfigRefreshInterval = formData.optInt(
                "dynamicConfigRefreshInterval",
                DEFAULT_DYNAMIC_CONFIG_REFRESH_INTERVAL);

        projectListFetchDelay = formData.optInt(
                "projectListFetchDelay",
                DEFAULT_PROJECT_LIST_FETCH_DELAY);

        projectListRefreshInterval = formData.optInt(
                "projectListRefreshInterval",
                DEFAULT_PROJECT_LIST_REFRESH_INTERVAL);
        enableProjectAutoCompletion = formData.optBoolean(
                "enableProjectAutoCompletion",
                DEFAULT_ENABLE_PROJECT_AUTO_COMPLETION);

        categories = new LinkedList<>();
        if (formData.has("verdictCategories")) {
            Object cat = formData.get("verdictCategories");
            if (cat instanceof JSONArray) {
                for (Object jsonObject : (JSONArray)cat) {
                    categories.add(VerdictCategory.createVerdictCategoryFromJSON((JSONObject)jsonObject));
                }
            } else if (cat instanceof JSONObject) {
                categories.add(VerdictCategory.createVerdictCategoryFromJSON((JSONObject)cat));
            }
        }
        watchdogTimeoutMinutes = formData.optInt("watchdogTimeoutMinutes", DEFAULT_GERRIT_WATCHDOG_TIMEOUT_MINUTES);
        watchTimeExceptionData = addWatchTimeExceptionData(formData);

        if (formData.has("useRestApi")) {
            useRestApi = true;
            JSONObject restApi = formData.getJSONObject("useRestApi");
            gerritHttpUserName = restApi.optString("gerritHttpUserName", "");
            gerritHttpPassword = Secret.fromString(restApi.optString("gerritHttpPassword", ""));
            restCodeReview = restApi.optBoolean("restCodeReview", true);
            restVerified = restApi.optBoolean("restVerified", true);
        } else {
            useRestApi = false;
        }

        if (formData.has("useHttpsPoller")) {
            useHttpsPoller = true;
            JSONObject httpsPoller = formData.getJSONObject("useHttpsPoller");
            httpsPollInterval = httpsPoller.optInt("httpsPollInterval", DEFAULT_HTTPS_POLL_INTERVAL);
            httpsPollMaxChanges = httpsPoller.optInt("httpsPollMaxChanges", DEFAULT_HTTPS_POLL_MAX_CHANGES);
        } else {
            useHttpsPoller = false;
            httpsPollInterval = DEFAULT_HTTPS_POLL_INTERVAL;
            httpsPollMaxChanges = DEFAULT_HTTPS_POLL_MAX_CHANGES;
        }

        replicationConfig = ReplicationConfig.createReplicationConfigFromJSON(formData);
    }

    /**
     * Adds the WatchTimeExceptionData from the form.
     *
     * @param formData the form.
     * @return the WatchTimeExceptionData
     */
    private WatchTimeExceptionData addWatchTimeExceptionData(JSONObject formData) {
        List<Integer> days = new LinkedList<>();
        List<TimeSpan> exceptionTimes = new LinkedList<>();
        int[] daysAsInt = new int[]{};
        if (formData.has("watchdogExceptions")) {
            JSONObject jsonObject = formData.getJSONObject(("watchdogExceptions"));
            if (jsonObject.getBoolean(String.valueOf(Calendar.MONDAY))) {
                days.add(Calendar.MONDAY);
            }
            if (jsonObject.getBoolean(String.valueOf(Calendar.TUESDAY))) {
                days.add(Calendar.TUESDAY);
            }
            if (jsonObject.getBoolean(String.valueOf(Calendar.WEDNESDAY))) {
                days.add(Calendar.WEDNESDAY);
            }
            if (jsonObject.getBoolean(String.valueOf(Calendar.THURSDAY))) {
                days.add(Calendar.THURSDAY);
            }
            if (jsonObject.getBoolean(String.valueOf(Calendar.FRIDAY))) {
                days.add(Calendar.FRIDAY);
            }
            if (jsonObject.getBoolean(String.valueOf(Calendar.SATURDAY))) {
                days.add(Calendar.SATURDAY);
            }
            if (jsonObject.getBoolean(String.valueOf(Calendar.SUNDAY))) {
                days.add(Calendar.SUNDAY);
            }
            daysAsInt = days.stream().mapToInt(Integer::intValue).toArray();
            if (jsonObject.has("watchdogExceptionTimes")) {
                Object obj = jsonObject.get("watchdogExceptionTimes");
                if (obj instanceof JSONArray) {
                    for (Object json : (JSONArray)obj) {
                        exceptionTimes.add(TimeSpan.createTimeSpanFromJSONObject((JSONObject)json));
                    }
                } else if (obj instanceof JSONObject) {
                    exceptionTimes.add(TimeSpan.createTimeSpanFromJSONObject((JSONObject)obj));
                }
            }
        }
        return new WatchTimeExceptionData(daysAsInt, exceptionTimes);
    }

    /**
     * Copy method for WatchTimeExceptionData.
     *
     * @param data the data to be copied from
     * @return the new WatchTimeExceptionData
     */
    private WatchTimeExceptionData addWatchTimeExceptionData(WatchTimeExceptionData data) {
        if (data != null) {
            int[] daysAsInt = data.getDaysOfWeek();
            List<TimeSpan> exceptionTimes = new LinkedList<>();
            for (TimeSpan s : data.getTimesOfDay()) {
                Time newFromTime = new Time(s.getFrom().getHour(), s.getFrom().getMinute());
                Time newToTime = new Time(s.getTo().getHour(), s.getTo().getMinute());
                exceptionTimes.add(new TimeSpan(newFromTime, newToTime));
            }
            return new WatchTimeExceptionData(daysAsInt, exceptionTimes);
        } else {
            return null;
        }
    }


    /**
     * Constructs a config with default data.
     */
    @DataBoundConstructor
    public Config() {
        this(new JSONObject(false));
    }

    /**
     * Unused Constructor?
     *
     * @param formData the data
     * @param req      a path.
     */
    public Config(JSONObject formData, StaplerRequest2 req) {
        this(formData);
    }

    @Override
    public File getGerritAuthKeyFile() {
        return gerritAuthKeyFile;
    }

    /**
     * GerritAuthKeyFile.
     *
     * @param gerritAuthKeyFile the file
     * @see #getGerritAuthKeyFile()
     */
    public void setGerritAuthKeyFile(File gerritAuthKeyFile) {
        this.gerritAuthKeyFile = gerritAuthKeyFile;
    }

    @Override
    public String getGerritAuthKeyFilePassword() {
        return Secret.toString(gerritAuthKeyFilePassword);
    }

    /**
     * GerritAuthKeyFilePassword.
     *
     * @param gerritAuthKeyFilePassword the password
     * @see #getGerritAuthKeyFilePassword()
     */
    public void setGerritAuthKeyFilePassword(String gerritAuthKeyFilePassword) {
        this.gerritAuthKeyFilePassword = Secret.fromString(gerritAuthKeyFilePassword);
    }

    @Override
    public Secret getGerritAuthKeyFileSecretPassword() {
        return gerritAuthKeyFilePassword;
    }

    @Override
    public String getGerritCredentialsId() {
        return gerritCredentialsId;
    }

    /**
     * The id of an SSH private key credential used to connect to Gerrit.
     * When set, it takes precedence over the key file.
     *
     * @param gerritCredentialsId the credentials id, or null/empty to use the key file.
     * @see #getGerritCredentialsId()
     */
    public void setGerritCredentialsId(String gerritCredentialsId) {
        this.gerritCredentialsId = Util.fixEmptyAndTrim(gerritCredentialsId);
    }

    @Override
    public String getGerritFrontEndUrl() {
        String url = gerritFrontEndUrl;
        if (url != null && !url.isEmpty() && !url.endsWith("/")) {
            url += '/';
        }
        return url;
    }

    /**
     * GerritFrontEndURL.
     *
     * @param gerritFrontEndURL the URL
     * @see #getGerritFrontEndUrl()
     */
    public void setGerritFrontEndURL(String gerritFrontEndURL) {
        this.gerritFrontEndUrl = gerritFrontEndURL;
    }

    /**
     * This method is needed for configuration as code to discover this property.
     *
     * It would be ignored otherwise because of the "URL" vs. "Url" naming mismatch in old getter/setter.
     *
     * @param gerritFrontEndURL the Url
     */
    public void setGerritFrontEndUrl(String gerritFrontEndURL) {
        setGerritFrontEndURL(gerritFrontEndURL);
    }

    @Override
    public String getGerritHostName() {
        return gerritHostName;
    }

    /**
     * GerritHostName.
     *
     * @param gerritHostName the hostname
     * @see #getGerritHostName()
     */
    public void setGerritHostName(String gerritHostName) {
        this.gerritHostName = gerritHostName;
    }

    @Override
    public int getGerritSshPort() {
        return gerritSshPort;
    }

    /**
     * GerritSshPort.
     *
     * @param gerritSshPort the port
     * @see #getGerritSshPort()
     */
    public void setGerritSshPort(int gerritSshPort) {
        this.gerritSshPort = gerritSshPort;
    }

    @Override
    public String getGerritProxy() {
        return gerritProxy;
    }

    /**
     * GerritProxy.
     *
     * @param gerritProxy the proxy url
     * @see #getGerritProxy()
     */
    public void setGerritProxy(String gerritProxy) {
        this.gerritProxy = gerritProxy;
    }


    @Override
    public int getBuildScheduleDelay() {
        return buildScheduleDelay;
    }

    /**
     * Setting buildScheduleDelay.
     *
     * @param buildScheduleDelay the delay time
     * @see #getBuildScheduleDelay()
     */
    public void setBuildScheduleDelay(int buildScheduleDelay) {
        this.buildScheduleDelay = buildScheduleDelay;
    }

    @Override
    public int getDynamicConfigRefreshInterval() {
        if (dynamicConfigRefreshInterval == 0) {
            dynamicConfigRefreshInterval = DEFAULT_DYNAMIC_CONFIG_REFRESH_INTERVAL;
        } else if (dynamicConfigRefreshInterval < GerritDefaultValues.MINIMUM_DYNAMIC_CONFIG_REFRESH_INTERVAL) {
            dynamicConfigRefreshInterval = GerritDefaultValues.MINIMUM_DYNAMIC_CONFIG_REFRESH_INTERVAL;
        }
        return dynamicConfigRefreshInterval;
    }

    @Override
    public int getProjectListFetchDelay() {
        return projectListFetchDelay;
    }

    /**
     * Sets the delay from Jenkins startup before the project list should be fetched.
     * @param projectListFetchDelay the delay
     * @see #getProjectListFetchDelay()
     * @see #isEnableProjectAutoCompletion()
     */
    public void setProjectListFetchDelay(int projectListFetchDelay) {
        this.projectListFetchDelay = projectListFetchDelay;
    }

    @Override
    public int getProjectListRefreshInterval() {
        if (projectListRefreshInterval == 0) {
            projectListRefreshInterval = DEFAULT_PROJECT_LIST_REFRESH_INTERVAL;
        }
        return projectListRefreshInterval;
    }

    /**
     * The interval between recurrent fetches of the project list.
     * @param projectListRefreshInterval the interval
     * @see #getProjectListRefreshInterval()
     * @see #isEnableProjectAutoCompletion()
     */
    public void setProjectListRefreshInterval(int projectListRefreshInterval) {
        this.projectListRefreshInterval = projectListRefreshInterval;
    }

    @Override
    public boolean isEnableProjectAutoCompletion() {
        return enableProjectAutoCompletion;
    }

    /**
     * If the project list should be fetched from the gerrit server or not.
     *
     * @param enableProjectAutoCompletion true if so
     * @see #isEnableProjectAutoCompletion()
     * @see #getProjectListRefreshInterval()
     * @see #getProjectListFetchDelay()
     */
    public void setEnableProjectAutoCompletion(boolean enableProjectAutoCompletion) {
        this.enableProjectAutoCompletion = enableProjectAutoCompletion;
    }

    /**
     * Setting dynamicConfigRefreshInterval.
     *
     * @param dynamicConfigRefreshInterval the interval between the fetches.
     * @see #getDynamicConfigRefreshInterval()
     */
    public void setDynamicConfigRefreshInterval(int dynamicConfigRefreshInterval) {
        this.dynamicConfigRefreshInterval = dynamicConfigRefreshInterval;
    }

    @Override
    public String getGerritUserName() {
        return gerritUserName;
    }

    /**
     * GerritUserName.
     *
     * @param gerritUserName the username
     * @see #getGerritUserName()
     */
    public void setGerritUserName(String gerritUserName) {
        this.gerritUserName = gerritUserName;
    }

    /**
     * {@inheritDoc}
     *
     * With an SSH credential this is the credential's user name, null if it has none. If the configured
     * credential cannot be found, the connection falls back to the key file
     * (see {@link #getGerritAuthentication()}), and so does this user name.
     */
    @Override
    public String getGerritEffectiveUserName() {
        if (gerritCredentialsId != null) {
            SSHUserPrivateKey credential = SshCredentialsHelper.lookup(gerritCredentialsId);
            if (credential != null) {
                return SshCredentialsHelper.getUserName(credential);
            }
        }
        return gerritUserName;
    }

    @Override
    public String getGerritEMail() {
        return gerritEMail;
    }

    @Override
    public Notify getNotificationLevel() {
        return notificationLevel;
    }

    /**
     * The e-mail address for the user in gerrit.
     * Comments added from this e-mail address will be ignored.
     * @param gerritEMail the e-mail address.
     * @see #getGerritEMail()
     */
    public void setGerritEMail(String gerritEMail) {
        this.gerritEMail = gerritEMail;
    }

    /**
     * Sets the value for whom to notify.
     *
     * @param notificationLevel the notification level.
     */
    public void setNotificationLevel(Notify notificationLevel) {
        this.notificationLevel = notificationLevel;
    }

    @Override
    @Deprecated
    public int getNumberOfReceivingWorkerThreads() {
        if (numberOfWorkerThreads <= 0) {
            numberOfWorkerThreads = DEFAULT_NR_OF_RECEIVING_WORKER_THREADS;
        }
        return numberOfWorkerThreads;
    }

    @Override
    @Deprecated
    public int getNumberOfSendingWorkerThreads() {
        if (numberOfSendingWorkerThreads <= 0) {
            numberOfSendingWorkerThreads = DEFAULT_NR_OF_SENDING_WORKER_THREADS;
        }
        return numberOfSendingWorkerThreads;
    }

    /**
     * NumberOfWorkerThreads.
     *
     * @param numberOfReceivingWorkerThreads nr of threads.
     * @see #getNumberOfReceivingWorkerThreads()
     */
    @Deprecated
    public void setNumberOfReceivingWorkerThreads(int numberOfReceivingWorkerThreads) {
        this.numberOfWorkerThreads = numberOfReceivingWorkerThreads;
    }

    @Deprecated
    @Override
    public void setNumberOfSendingWorkerThreads(int numberOfSendingWorkerThreads) {
        this.numberOfSendingWorkerThreads = numberOfSendingWorkerThreads;
    }

    @Override
    public boolean isGerritBuildCurrentPatchesOnly() {
        return getBuildCurrentPatchesOnly().isEnabled();
    }

    @Override
    public BuildCancellationPolicy getBuildCurrentPatchesOnly() {
        if (this.buildCurrentPatchesOnly == null) {
            this.buildCurrentPatchesOnly = new BuildCancellationPolicy();
            this.buildCurrentPatchesOnly.setEnabled(false);
        }
        return this.buildCurrentPatchesOnly;
    }

    /**
     * Set build cancellation policy for current patches.
     *
     * Exposed for configuration as code.
     *
     * @param buildCurrentPatchesOnly new policy.
     */
    public void setBuildCurrentPatchesOnly(BuildCancellationPolicy buildCurrentPatchesOnly) {
        this.buildCurrentPatchesOnly = buildCurrentPatchesOnly;
    }

    @Override
    public boolean isVoteSameTopic() {
        return voteSameTopic;
    }

    /**
     * Standard setter for the voteSameTopic value.
     *
     * @param voteSameTopic true if patchsets with same topic should be voted together.
     */
    public void setVoteSameTopic(boolean voteSameTopic) {
        this.voteSameTopic = voteSameTopic;
    }

    /**
     * Returns the description message for the jelly entry.
     *
     * @return descriptionMsg for jelly.
     */
    public String getVoteSameTopicDescription() {
        return "<b>Warning:</b>"
                + " The current implementation takes into account that 'Build Current Patches Only'"
                + " with 'Abort new patch sets' and 'Abort patch sets with same topic' are <b>enabled</b>"
                + " (see help for more).";
    }

    /**
     * Get the command for successful builds.
     *
     * @return the command string.
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#getCmdBuildSuccessful()} instead.
     */
    @Deprecated
    @Override
    public String getGerritCmdBuildSuccessful() {
        return getCommandTemplates().getCmdBuildSuccessful();
    }

    /**
     * Set Gerrit Verified Cmd Build Successful.
     *
     * @param cmd the command
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#setCmdBuildSuccessful(String)} instead.
     */
    @Deprecated
    public void setGerritVerifiedCmdBuildSuccessful(String cmd) {
        setGerritCmdBuildSuccessful(cmd);
    }

    /**
     * Set Gerrit Verified Cmd Build Successful.
     *
     * @param cmd the Gerrit command for successful verification
     */
    public void setGerritCmdBuildSuccessful(String cmd) {
        getCommandTemplates().setCmdBuildSuccessful(cmd);
    }

    /**
     * Get the command for unstable builds.
     *
     * @return the command string.
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#getCmdBuildUnstable()} instead.
     */
    @Deprecated
    @Override
    public String getGerritCmdBuildUnstable() {
        return getCommandTemplates().getCmdBuildUnstable();
    }

    /**
     * Set Gerrit Verified Cmd Build Unstable.
     *
     * @param cmd the command
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#setCmdBuildUnstable(String)} instead.
     */
    @Deprecated
    public void setGerritVerifiedCmdBuildUnstable(String cmd) {
        setGerritCmdBuildUnstable(cmd);
    }

    /**
     * Set Gerrit Verified Cmd Build Unstable.
     *
     * @param cmd the command
     */
    public void setGerritCmdBuildUnstable(String cmd) {
        getCommandTemplates().setCmdBuildUnstable(cmd);
    }

    /**
     * Get the command for failed builds.
     *
     * @return the command string.
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#getCmdBuildFailed()} instead.
     */
    @Deprecated
    @Override
    public String getGerritCmdBuildFailed() {
        return getCommandTemplates().getCmdBuildFailed();
    }

    /**
     * Set Gerrit Verified Cmd Build Failed.
     *
     * @param cmd the command
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#setCmdBuildFailed(String)} instead.
     */
    @Deprecated
    public void setGerritVerifiedCmdBuildFailed(String cmd) {
        setGerritCmdBuildFailed(cmd);
    }

    /**
     * Set Gerrit Verified Cmd Build Failed.
     *
     * @param cmd the command
     */
    public void setGerritCmdBuildFailed(String cmd) {
        getCommandTemplates().setCmdBuildFailed(cmd);
    }

    /**
     * Get the command for started builds.
     *
     * @return the command string.
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#getCmdBuildStarted()} instead.
     */
    @Deprecated
    @Override
    public String getGerritCmdBuildStarted() {
        return getCommandTemplates().getCmdBuildStarted();
    }

    /**
     * Set Gerrit Verified Cmd Build Started.
     *
     * @param cmd the command
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#setCmdBuildStarted(String)} instead.
     */
    @Deprecated
    public void setGerritVerifiedCmdBuildStarted(String cmd) {
        setGerritCmdBuildStarted(cmd);
    }

    /**
     * Set Gerrit Verified Cmd Build Started.
     *
     * @param cmd the command
     */
    public void setGerritCmdBuildStarted(String cmd) {
        getCommandTemplates().setCmdBuildStarted(cmd);
    }

    /**
     * Get the command for not-built builds.
     *
     * @return the command string.
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#getCmdBuildNotBuilt()} instead.
     */
    @Deprecated
    @Override
    public String getGerritCmdBuildNotBuilt() {
        return getCommandTemplates().getCmdBuildNotBuilt();
    }

    /**
     * Set Gerrit Verified Cmd Build NotBuilt.
     *
     * @param cmd the command
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#setCmdBuildNotBuilt(String)} instead.
     */
    @Deprecated
    public void setGerritVerifiedCmdBuildNotBuilt(String cmd) {
        setGerritCmdBuildNotBuilt(cmd);
    }

    /**
     * Set Gerrit Verified Cmd Build NotBuilt.
     *
     * @param cmd the command
     */
    public void setGerritCmdBuildNotBuilt(String cmd) {
        getCommandTemplates().setCmdBuildNotBuilt(cmd);
    }

    /**
     * Get the command for aborted builds.
     *
     * @return the command string.
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#getCmdBuildAborted()} instead.
     */
    @Deprecated
    @Override
    public String getGerritCmdBuildAborted() {
        return getCommandTemplates().getCmdBuildAborted();
    }

    /**
     * Set Gerrit Verified Cmd Build Aborted.
     *
     * @param cmd the command
     * @deprecated Use {@link #getCommandTemplates()}.{@link GerritCommandTemplates#setCmdBuildAborted(String)} instead.
     */
    @Deprecated
    public void setGerritVerifiedCmdBuildAborted(String cmd) {
        setGerritCmdBuildAborted(cmd);
    }

    /**
     * Set Gerrit Verified Cmd Build Aborted.
     *
     * @param cmd the command
     */
    public void setGerritCmdBuildAborted(String cmd) {
        getCommandTemplates().setCmdBuildAborted(cmd);
    }

    @Override
    public Integer getGerritBuildStartedVerifiedValue() {
        return getVoteValues().getBuildStartedVerifiedValue();
    }

    @Override
    public Integer getGerritBuildStartedCodeReviewValue() {
        return getVoteValues().getBuildStartedCodeReviewValue();
    }

    @Override
    public Integer getGerritBuildSuccessfulVerifiedValue() {
        return getVoteValues().getBuildSuccessfulVerifiedValue();
    }

    @Override
    public Integer getGerritBuildSuccessfulCodeReviewValue() {
        return getVoteValues().getBuildSuccessfulCodeReviewValue();
    }

    @Override
    public Integer getGerritBuildFailedVerifiedValue() {
        return getVoteValues().getBuildFailedVerifiedValue();
    }

    @Override
    public Integer getGerritBuildFailedCodeReviewValue() {
        return getVoteValues().getBuildFailedCodeReviewValue();
    }

    @Override
    public Integer getGerritBuildUnstableVerifiedValue() {
        return getVoteValues().getBuildUnstableVerifiedValue();
    }

    @Override
    public Integer getGerritBuildUnstableCodeReviewValue() {
        return getVoteValues().getBuildUnstableCodeReviewValue();
    }

    @Override
    public Integer getGerritBuildNotBuiltVerifiedValue() {
        return getVoteValues().getBuildNotBuiltVerifiedValue();
    }

    @Override
    public Integer getGerritBuildNotBuiltCodeReviewValue() {
        return getVoteValues().getBuildNotBuiltCodeReviewValue();
    }

    @Override
    public Integer getGerritBuildAbortedVerifiedValue() {
        return getVoteValues().getBuildAbortedVerifiedValue();
    }

    @Override
    public Integer getGerritBuildAbortedCodeReviewValue() {
        return getVoteValues().getBuildAbortedCodeReviewValue();
    }

    /**
     * Set Gerrit Build Started Verified Value.
     * @param gerritBuildStartedVerifiedValue value
     */
    public void setGerritBuildStartedVerifiedValue(Integer gerritBuildStartedVerifiedValue) {
        getVoteValues().setBuildStartedVerifiedValue(gerritBuildStartedVerifiedValue);
    }

    /**
     * Set Gerrit Build Sucessful Verified Value.
     * @param gerritBuildSuccessfulVerifiedValue value
     */
    public void setGerritBuildSuccessfulVerifiedValue(Integer gerritBuildSuccessfulVerifiedValue) {
        getVoteValues().setBuildSuccessfulVerifiedValue(gerritBuildSuccessfulVerifiedValue);
    }

    /**
     * Set Gerrit Build Failed Verified Value.
     * @param gerritBuildFailedVerifiedValue value
     */
    public void setGerritBuildFailedVerifiedValue(Integer gerritBuildFailedVerifiedValue) {
        getVoteValues().setBuildFailedVerifiedValue(gerritBuildFailedVerifiedValue);
    }

    /**
     * Set Gerrit Build Unstable Verified Value.
     * @param gerritBuildUnstableVerifiedValue value
     */
    public void setGerritBuildUnstableVerifiedValue(Integer gerritBuildUnstableVerifiedValue) {
        getVoteValues().setBuildUnstableVerifiedValue(gerritBuildUnstableVerifiedValue);
    }

    /**
     * Set Gerrit Build Not Build Verified Value.
     * @param gerritBuildNotBuiltVerifiedValue value
     */
    public void setGerritBuildNotBuiltVerifiedValue(Integer gerritBuildNotBuiltVerifiedValue) {
        getVoteValues().setBuildNotBuiltVerifiedValue(gerritBuildNotBuiltVerifiedValue);
    }

    /**
     * Set Gerrit Build Aborted Verified Value.
     * @param gerritBuildAbortedVerifiedValue value
     */
    public void setGerritBuildAbortedVerifiedValue(Integer gerritBuildAbortedVerifiedValue) {
        getVoteValues().setBuildAbortedVerifiedValue(gerritBuildAbortedVerifiedValue);
    }

    /**
     * Set Gerrit Build Started Code Review Value.
     * @param gerritBuildStartedCodeReviewValue value
     */
    public void setGerritBuildStartedCodeReviewValue(Integer gerritBuildStartedCodeReviewValue) {
        getVoteValues().setBuildStartedCodeReviewValue(gerritBuildStartedCodeReviewValue);
    }

    /**
     * Set Gerrit Build Successful Code Review Value.
     * @param gerritBuildSuccessfulCodeReviewValue value
     */
    public void setGerritBuildSuccessfulCodeReviewValue(Integer gerritBuildSuccessfulCodeReviewValue) {
        getVoteValues().setBuildSuccessfulCodeReviewValue(gerritBuildSuccessfulCodeReviewValue);
    }

    /**
     * Set Gerrit Build Failed Code Review Value.
     * @param gerritBuildFailedCodeReviewValue value
     */
    public void setGerritBuildFailedCodeReviewValue(Integer gerritBuildFailedCodeReviewValue) {
        getVoteValues().setBuildFailedCodeReviewValue(gerritBuildFailedCodeReviewValue);
    }

    /**
     * Set Gerrit Build Unstable Code Review Value.
     * @param gerritBuildUnstableCodeReviewValue value
     */
    public void setGerritBuildUnstableCodeReviewValue(Integer gerritBuildUnstableCodeReviewValue) {
        getVoteValues().setBuildUnstableCodeReviewValue(gerritBuildUnstableCodeReviewValue);
    }

    /**
     * Set Gerrit Build Not Build Code Review Value.
     * @param gerritBuildNotBuiltCodeReviewValue value
     */
    public void setGerritBuildNotBuiltCodeReviewValue(Integer gerritBuildNotBuiltCodeReviewValue) {
        getVoteValues().setBuildNotBuiltCodeReviewValue(gerritBuildNotBuiltCodeReviewValue);
    }

    /**
     * Set Gerrit Build Aborted Code Review Value.
     * @param gerritBuildAbortedCodeReviewValue value
     */
    public void setGerritBuildAbortedCodeReviewValue(Integer gerritBuildAbortedCodeReviewValue) {
        getVoteValues().setBuildAbortedCodeReviewValue(gerritBuildAbortedCodeReviewValue);
    }

    @Override
    public String getGerritFrontEndUrlFor(String changeSetNumber, String revision) {
        StringBuilder str = new StringBuilder(getGerritFrontEndUrl());
        str.append(changeSetNumber);
        return str.toString();
    }

    @Override
    public String getGerritFrontEndUrlFor(GerritTriggeredEvent event) {
        if (event instanceof ChangeBasedEvent) {
            String changeUrl = ((ChangeBasedEvent)event).getChange().getUrl();
            if (changeUrl != null && !changeUrl.isEmpty()) {
                return changeUrl;
            }
        }
        String url = getGerritFrontEndUrl();
        Provider provider = event.getProvider();
        if (provider != null) {
            String providerUrl = provider.getUrl();
            if (providerUrl != null && !providerUrl.isEmpty()) {
                url = providerUrl;
            }
        }
        StringBuilder str = new StringBuilder(url);
        if (event instanceof ChangeBasedEvent) {
            str.append(((ChangeBasedEvent)event).getChange().getNumber());
        }
        return str.toString();
    }

    @Override
    public List<VerdictCategory> getCategories() {
        return categories;
    }

    /**
     * Setter for the list of VerdictCategories, used to make testing easier.
     * @param categories the list.
     */
    @Override
    public void setCategories(List<VerdictCategory> categories) {
        this.categories = categories;
    }

    /**
     * Getter for the enableManualTrigger value.
     * @return true if manual triggering is enabled.
     */
    @Override
    public boolean isEnableManualTrigger() {
        return enableManualTrigger;
    }

    /**
     * Sets if the manual trigger should be enabled or not.
     *
     * @param enableManualTrigger true if it should be enabled/shown.
     * @see #isEnableManualTrigger()
     */
    public void setEnableManualTrigger(boolean enableManualTrigger) {
        this.enableManualTrigger = enableManualTrigger;
    }

    @Override
    public Authentication getGerritAuthentication() {
        if (gerritCredentialsId != null) {
            // Looked up whenever a connection or command job needs it, so a rotated key is picked up then.
            SSHUserPrivateKey credential = SshCredentialsHelper.lookup(gerritCredentialsId);
            if (credential != null) {
                try {
                    return SshCredentialsHelper.toAuthentication(credential);
                } catch (IllegalStateException e) {
                    logger.error("Cannot use SSH credentials '{}' for Gerrit {}: {}. Falling back to key file {}",
                            gerritCredentialsId, gerritHostName, e.getMessage(), gerritAuthKeyFile);
                }
            } else {
                logger.error("SSH credentials '{}' configured for Gerrit {} were not found. "
                        + "Falling back to key file {}", gerritCredentialsId, gerritHostName, gerritAuthKeyFile);
            }
        }
        return new Authentication(gerritAuthKeyFile, gerritUserName, getGerritAuthKeyFilePassword());
    }

    @Override
    public boolean hasDefaultValues() {
        //both hostname and frontendurl should be null or "" for this to be true
        return (gerritHostName == null
                || (DEFAULT_GERRIT_HOSTNAME).equals(gerritHostName))

                && (gerritFrontEndUrl == null
                || (DEFAULT_GERRIT_HOSTNAME).equals(gerritFrontEndUrl));
    }

    @Override
    public boolean isEnablePluginMessages() {
        return enablePluginMessages;
    }

    @Override
    public boolean isTriggerOnAllComments() {
        return triggerOnAllComments;
    }

    /**
     * Sets triggerOnAllComments.
     *
     * @param triggerOnAllComments true if so
     * @see  #isTriggerOnAllComments()
     */
    public void setTriggerOnAllComments(boolean triggerOnAllComments) {
        this.triggerOnAllComments = triggerOnAllComments;
    }

    @Override
    public ReplicationConfig getReplicationConfig() {
        return replicationConfig;
    }

    /**
     * Set replication config.
     * @param replicationConfig The config
     */
    public void setReplicationConfig(ReplicationConfig replicationConfig) {
        this.replicationConfig = replicationConfig;
    }

    @Override
    public int getWatchdogTimeoutSeconds() {
        return (int)TimeUnit.MINUTES.toSeconds(watchdogTimeoutMinutes);
    }

    /**
     * Convenience getter for the jelly view.
     *
     * @return the watchdogTimeoutMinutes.
     */
    @Override
    public int getWatchdogTimeoutMinutes() {
        return watchdogTimeoutMinutes;
    }

    /**
     * Set watchdog timeout.
     * @param watchdogTimeoutMinutes Number of minutes.
     */
    public void setWatchdogTimeoutMinutes(int watchdogTimeoutMinutes) {
        this.watchdogTimeoutMinutes = watchdogTimeoutMinutes;
    }

    @Override
    public WatchTimeExceptionData getExceptionData() {
        return watchTimeExceptionData;
    }

    /**
     * Set exception data.
     * @param exceptionData The data.
     */
    public void setExceptionData(WatchTimeExceptionData exceptionData) {
        this.watchTimeExceptionData = exceptionData;
    }

    @Override
    public boolean isUseRestApi() {
        return useRestApi;
    }

    /**
     * Sets useRestApi.
     *
     * @param useRestApi true if so
     * @see #isUseRestApi()
     */
    public void setUseRestApi(boolean useRestApi) {
        this.useRestApi = useRestApi;
    }

    @Override
    public Secret getGerritHttpSecretPassword() {
        return gerritHttpPassword;
    }

    @Override
    public String getGerritHttpPassword() {
        return Secret.toString(gerritHttpPassword);
    }

    /**
     * Sets gerritHttpPassword.
     *
     * @param gerritHttpPassword the password
     * @see #getGerritHttpPassword()
     */
    public void setGerritHttpPassword(String gerritHttpPassword) {
        this.gerritHttpPassword = Secret.fromString(gerritHttpPassword);
    }

    @Override
    public String getGerritHttpUserName() {
        return gerritHttpUserName;
    }

    /**
     * Sets gerritHttpUserName.
     *
     * @param gerritHttpUserName the username
     * @see #getGerritHttpUserName()
     */
    public void setGerritHttpUserName(String gerritHttpUserName) {
        this.gerritHttpUserName = gerritHttpUserName;
    }

    @Override
    public Credentials getHttpCredentials() {
        return new UsernamePasswordCredentials(gerritHttpUserName, getGerritHttpPassword());
    }

    @Override
    public boolean isRestCodeReview() {
        return restCodeReview;
    }

    /**
     * Sets restCodeReview.
     * @param restCodeReview true if include Code-Review label to REST API for ReviewInput.
     */
    public void setRestCodeReview(boolean restCodeReview) {
        this.restCodeReview = restCodeReview;
    }

    @Override
    public boolean isRestVerified() {
        return restVerified;
    }

    /**
     * Sets restVerified.
     * @param restVerified true if include Verified label to REST API for ReviewInput.
     */
    public void setRestVerified(boolean restVerified) {
        this.restVerified = restVerified;
    }

    @Override
    public boolean isUseHttpsPoller() {
        return useHttpsPoller;
    }

    /**
     * Sets useHttpsPoller.
     * @param useHttpsPoller true if HTTPS polling should be used for event ingestion.
     * @see #isUseHttpsPoller()
     */
    public void setUseHttpsPoller(boolean useHttpsPoller) {
        this.useHttpsPoller = useHttpsPoller;
    }

    @Override
    public int getHttpsPollInterval() {
        if (httpsPollInterval <= 0) {
            httpsPollInterval = DEFAULT_HTTPS_POLL_INTERVAL;
        }
        return httpsPollInterval;
    }

    /**
     * Sets httpsPollInterval.
     * @param httpsPollInterval the poll interval in seconds.
     * @see #getHttpsPollInterval()
     */
    public void setHttpsPollInterval(int httpsPollInterval) {
        this.httpsPollInterval = httpsPollInterval;
    }

    @Override
    public int getHttpsPollMaxChanges() {
        if (httpsPollMaxChanges <= 0) {
            httpsPollMaxChanges = DEFAULT_HTTPS_POLL_MAX_CHANGES;
        }
        return httpsPollMaxChanges;
    }

    /**
     * Sets httpsPollMaxChanges.
     * @param httpsPollMaxChanges the maximum changes per poll.
     * @see #getHttpsPollMaxChanges()
     */
    public void setHttpsPollMaxChanges(int httpsPollMaxChanges) {
        this.httpsPollMaxChanges = httpsPollMaxChanges;
    }

    /**
     * Lazily-initialized accessor for the vote values sub-object.
     * Ensures a non-null GerritVoteValues in the default constructor path
     * where XStream has not performed readResolve().
     *
     * @return the vote values sub-object, never null.
     */
    public synchronized GerritVoteValues getVoteValues() {
        if (voteValues == null) {
            voteValues = new GerritVoteValues();
        }
        return voteValues;
    }

    /**
     * Lazily-initialized accessor for the command templates sub-object.
     * Ensures a non-null GerritCommandTemplates in the default constructor path
     * where XStream has not performed readResolve().
     *
     * @return the command templates sub-object, never null.
     */
    public synchronized GerritCommandTemplates getCommandTemplates() {
        if (commandTemplates == null) {
            commandTemplates = new GerritCommandTemplates();
        }
        return commandTemplates;
    }

    /**
     * When upgrading from an older version where buildCurrentPatchesOnly doesn't exist,
     * get the value from the now deprecated gerritBuildCurrentPatchesOnly.
     *
     * Secondly the possilbity to specific the behavour in case of an aborted build was not
     * present in earlier versions. For backward compatibility the values and therfore behaviour
     * of a failed build are used by default.
     *
     * @return the resolved instance.
     */
    Object readResolve() {
        if (this.buildCurrentPatchesOnly == null) {
            this.buildCurrentPatchesOnly = new BuildCancellationPolicy();
            this.buildCurrentPatchesOnly.setEnabled(gerritBuildCurrentPatchesOnly);
            this.buildCurrentPatchesOnly.setAbortManualPatchsets(false);
            this.buildCurrentPatchesOnly.setAbortNewPatchsets(false);
        }

        if (this.gerritVerifiedCmdBuildAborted == null) {
            this.gerritVerifiedCmdBuildAborted = this.gerritVerifiedCmdBuildFailed;

            /* Only set these values when dealing with an old configuration */
            if (this.gerritBuildAbortedCodeReviewValue == null) {
                this.gerritBuildAbortedCodeReviewValue = this.gerritBuildFailedCodeReviewValue;
            }

            if (this.gerritBuildAbortedVerifiedValue == null) {
                this.gerritBuildAbortedVerifiedValue = this.gerritBuildFailedVerifiedValue;
            }
        }

        // Migrate old flat vote-value fields into the sub-object
        if (this.voteValues == null) {
            this.voteValues = new GerritVoteValues();
            if (this.gerritBuildStartedVerifiedValue != null) {
                this.voteValues.setBuildStartedVerifiedValue(gerritBuildStartedVerifiedValue);
                this.voteValues.setBuildSuccessfulVerifiedValue(gerritBuildSuccessfulVerifiedValue);
                this.voteValues.setBuildFailedVerifiedValue(gerritBuildFailedVerifiedValue);
                this.voteValues.setBuildUnstableVerifiedValue(gerritBuildUnstableVerifiedValue);
                this.voteValues.setBuildNotBuiltVerifiedValue(gerritBuildNotBuiltVerifiedValue);
                this.voteValues.setBuildAbortedVerifiedValue(gerritBuildAbortedVerifiedValue);
                this.voteValues.setBuildStartedCodeReviewValue(gerritBuildStartedCodeReviewValue);
                this.voteValues.setBuildSuccessfulCodeReviewValue(gerritBuildSuccessfulCodeReviewValue);
                this.voteValues.setBuildFailedCodeReviewValue(gerritBuildFailedCodeReviewValue);
                this.voteValues.setBuildUnstableCodeReviewValue(gerritBuildUnstableCodeReviewValue);
                this.voteValues.setBuildNotBuiltCodeReviewValue(gerritBuildNotBuiltCodeReviewValue);
                this.voteValues.setBuildAbortedCodeReviewValue(gerritBuildAbortedCodeReviewValue);
            }
        }

        // Migrate old flat command-template fields into the sub-object
        if (this.commandTemplates == null) {
            this.commandTemplates = new GerritCommandTemplates();
            if (this.gerritVerifiedCmdBuildStarted != null) {
                this.commandTemplates.setCmdBuildStarted(gerritVerifiedCmdBuildStarted);
                this.commandTemplates.setCmdBuildSuccessful(gerritVerifiedCmdBuildSuccessful);
                this.commandTemplates.setCmdBuildFailed(gerritVerifiedCmdBuildFailed);
                this.commandTemplates.setCmdBuildUnstable(gerritVerifiedCmdBuildUnstable);
                this.commandTemplates.setCmdBuildNotBuilt(gerritVerifiedCmdBuildNotBuilt);
                this.commandTemplates.setCmdBuildAborted(gerritVerifiedCmdBuildAborted);
            }
        }

        return this;
    }
}
