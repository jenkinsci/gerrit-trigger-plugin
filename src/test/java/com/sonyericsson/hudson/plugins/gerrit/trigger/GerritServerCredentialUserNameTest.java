/*
 * The MIT License
 *
 * Copyright 2026 Jenkins project contributors.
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

import com.cloudbees.jenkins.plugins.sshcredentials.impl.BasicSSHUserPrivateKey;
import com.cloudbees.plugins.credentials.CredentialsScope;
import com.cloudbees.plugins.credentials.SystemCredentialsProvider;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.KeyPair;
import com.sonyericsson.hudson.plugins.gerrit.trigger.config.Config;
import com.sonymobile.tools.gerrit.gerritevents.ssh.Authentication;
import com.sonymobile.tools.gerrit.gerritevents.ssh.SshConnectionFactory;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mockStatic;

/**
 * The SSH credential's user name is used for a Gerrit server configured with SSH credentials,
 * and the Username field belongs to the SSH key file method (GitHub issue #1049).
 */
@WithJenkins
class GerritServerCredentialUserNameTest {

    private static final String SERVER_NAME = "credential-user-test";
    private static final String CREDENTIALS_ID = "gerrit-ssh";
    private static final String CREDENTIAL_USER = "credential-user";
    private static final String NO_USER_ID = "gerrit-ssh-no-user";
    private static final int KEY_SIZE = 2048;
    private static final int SSH_PORT = 29418;

    private JenkinsRule j;
    private GerritServer server;
    private Config config;

    /**
     * Stores an SSH credential and adds a Gerrit server that does not connect.
     *
     * @param rule the jenkins rule.
     * @throws Exception if so.
     */
    @BeforeEach
    void setUp(JenkinsRule rule) throws Exception {
        j = rule;
        SystemCredentialsProvider store = SystemCredentialsProvider.getInstance();
        store.getCredentials().add(new BasicSSHUserPrivateKey(CredentialsScope.GLOBAL, CREDENTIALS_ID,
                CREDENTIAL_USER, new BasicSSHUserPrivateKey.DirectEntryPrivateKeySource(generateKey()),
                null, "test"));
        store.save();

        server = new GerritServer(SERVER_NAME);
        server.setNoConnectionOnStartup(true);
        PluginImpl.getInstance().addServer(server);
        config = (Config)server.getConfig();
        config.setGerritUserName("jenkins");
    }

    /**
     * Saving the configuration page with SSH credentials selected keeps the stored user name,
     * and the server reports the credential's user name.
     *
     * @throws Exception if so.
     */
    @Test
    void configPageWithCredentialsUsesCredentialUserName() throws Exception {
        config.setGerritCredentialsId(CREDENTIALS_ID);

        j.submit(getConfigForm());

        assertEquals(CREDENTIALS_ID, config.getGerritCredentialsId());
        assertEquals("jenkins", config.getGerritUserName());
        assertEquals(CREDENTIAL_USER, server.getUserName());
        assertEquals(CREDENTIAL_USER, config.getGerritAuthentication().getUsername());
    }

    /**
     * With the SSH key file method the Username field is submitted and used as before.
     *
     * @throws Exception if so.
     */
    @Test
    void configPageWithKeyFileUsesUserNameField() throws Exception {
        config.setGerritAuthKeyFile(new File("/some/key"));

        HtmlForm form = getConfigForm();
        form.getInputByName("gerritUserName").setValue("keyfile-user");
        j.submit(form);

        assertNull(config.getGerritCredentialsId());
        assertEquals("keyfile-user", config.getGerritUserName());
        assertEquals("keyfile-user", server.getUserName());
        assertEquals("keyfile-user", config.getGerritAuthentication().getUsername());
    }

    /**
     * Test Connection with SSH credentials connects with the credential's user name,
     * whatever user name is passed in.
     */
    @Test
    void testConnectionWithCredentialsUsesCredentialUserName() {
        GerritServer.DescriptorImpl descriptor = j.jenkins.getDescriptorByType(GerritServer.DescriptorImpl.class);
        ArgumentCaptor<Authentication> authentication = ArgumentCaptor.forClass(Authentication.class);
        try (MockedStatic<SshConnectionFactory> factory = mockStatic(SshConnectionFactory.class)) {
            factory.when(() -> SshConnectionFactory.getConnection(any(), anyInt(), any(), authentication.capture()))
                    .thenThrow(new IOException("not connecting in this test"));

            descriptor.doTestConnection("localhost", SSH_PORT, "", "jenkins", CREDENTIALS_ID, null, null);
        }
        assertEquals(CREDENTIAL_USER, authentication.getValue().getUsername());
    }

    /**
     * Test Connection with a credential without a user name connects without one, never with the stored
     * user name, which the form does not show for SSH credentials.
     *
     * @throws Exception if so.
     */
    @Test
    void testConnectionWithCredentialWithoutUserNameConnectsWithoutOne() throws Exception {
        SystemCredentialsProvider.getInstance().getCredentials().add(new NoUserNameKey(NO_USER_ID, generateKey()));
        GerritServer.DescriptorImpl descriptor = j.jenkins.getDescriptorByType(GerritServer.DescriptorImpl.class);
        ArgumentCaptor<Authentication> authentication = ArgumentCaptor.forClass(Authentication.class);
        try (MockedStatic<SshConnectionFactory> factory = mockStatic(SshConnectionFactory.class)) {
            factory.when(() -> SshConnectionFactory.getConnection(any(), anyInt(), any(), authentication.capture()))
                    .thenThrow(new IOException("not connecting in this test"));

            descriptor.doTestConnection("localhost", SSH_PORT, "", "jenkins", NO_USER_ID, null, null);
        }
        assertNull(authentication.getValue().getUsername());
    }

    /**
     * An SSH key credential without a user name. {@link BasicSSHUserPrivateKey} itself replaces an
     * empty user name with the JVM user.
     */
    private static final class NoUserNameKey extends BasicSSHUserPrivateKey {
        private static final long serialVersionUID = 1L;

        /**
         * Constructor.
         *
         * @param id  the credential id.
         * @param key the private key.
         */
        NoUserNameKey(String id, String key) {
            super(CredentialsScope.GLOBAL, id, "unused", new DirectEntryPrivateKeySource(key), null, "no username");
        }

        @Override
        public String getUsername() {
            return "";
        }
    }

    /**
     * The configuration form of the server.
     *
     * @return the form.
     * @throws Exception if so.
     */
    private HtmlForm getConfigForm() throws Exception {
        HtmlPage page = j.createWebClient().goTo(server.getUrl() + "/");
        return page.getFormByName("config");
    }

    /**
     * Generates an unencrypted RSA private key in PEM format.
     *
     * @return the key.
     * @throws Exception if so.
     */
    private static String generateKey() throws Exception {
        KeyPair keyPair = KeyPair.genKeyPair(new JSch(), KeyPair.RSA, KEY_SIZE);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            keyPair.writePrivateKey(out);
            return out.toString(StandardCharsets.UTF_8);
        } finally {
            keyPair.dispose();
        }
    }
}
