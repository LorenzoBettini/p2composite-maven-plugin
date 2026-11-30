package io.github.lorenzobettini.p2utils.p2composite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.plugin.testing.MojoRule;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class RsyncDeployTransportTest {
	@Rule
	public TemporaryFolder temporaryFolder = new TemporaryFolder();
	@Rule
	public MojoRule rule = new MojoRule() {
		@Override
		protected void before() throws Throwable {
		}

		@Override
		protected void after() {
		}
	};

	@Test
	public void buildsDefaultCommandsWithDirectoryContentsSemantics() {
		Path staging = Path.of("stage");
		var transport = new RsyncDeployTransport("host:/updates/", staging, new DeployRsyncConfiguration(), new SystemStreamLog());
		assertThat(transport.downloadCommand()).containsExactly("rsync", "-av", "host:/updates/", "stage/");
		assertThat(transport.uploadCommand()).containsExactly("rsync", "-av", "--delete", "stage/", "host:/updates/");
	}

	@Test
	public void explicitArgumentsReplaceDefaultsAndRemoteShellIsOneArgument() {
		var configuration = new DeployRsyncConfiguration();
		configuration.setDownloadArguments(List.of("-a", "--exclude=large/*"));
		configuration.setUploadArguments(List.of("-a", "--dry-run"));
		configuration.setRemoteShell("ssh -p 2222 -i key with spaces");
		var transport = new RsyncDeployTransport("host:/updates", Path.of("stage"), configuration, new SystemStreamLog());
		assertThat(transport.downloadCommand()).containsExactly("rsync", "-a", "--exclude=large/*",
				"-e", "ssh -p 2222 -i key with spaces", "host:/updates/", "stage/");
		assertThat(transport.uploadCommand()).containsExactly("rsync", "-a", "--dry-run",
				"-e", "ssh -p 2222 -i key with spaces", "stage/", "host:/updates/");
	}

	@Test
	public void downloadsContentsAndPublishesWithDeletionAndVerboseOutput() throws Exception {
		requireRsync();
		Path remote = temporaryFolder.newFolder("remote").toPath();
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		Files.createDirectories(remote.resolve("releases/old"));
		Files.writeString(remote.resolve("releases/old/marker"), "old");
		List<String> messages = new ArrayList<>();
		var log = new SystemStreamLog() {
			@Override
			public void info(CharSequence content) {
				messages.add(content.toString());
			}
		};
		var transport = new RsyncDeployTransport(remote.toString(), staging, new DeployRsyncConfiguration(), log);
		transport.fetch();
		assertThat(Files.readString(staging.resolve("releases/old/marker"))).isEqualTo("old");
		assertThat(Files.exists(staging.resolve("remote"))).isFalse();
		Files.delete(staging.resolve("releases/old/marker"));
		Files.delete(staging.resolve("releases/old"));
		Files.createDirectories(staging.resolve("releases/new"));
		Files.writeString(staging.resolve("releases/new/marker"), "new");
		transport.publish();
		assertThat(Files.exists(remote.resolve("releases/old"))).isFalse();
		assertThat(Files.readString(remote.resolve("releases/new/marker"))).isEqualTo("new");
		assertThat(messages).anySatisfy(message -> assertThat(message).contains("releases/old/marker"))
				.anySatisfy(message -> assertThat(message).contains("releases/new/marker"));
	}

	@Test
	public void missingRemoteFailsDownload() throws Exception {
		requireRsync();
		Path missing = temporaryFolder.getRoot().toPath().resolve("missing");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		var transport = new RsyncDeployTransport(missing.toString(), staging, new DeployRsyncConfiguration(), new SystemStreamLog());
		assertThatThrownBy(transport::fetch).isInstanceOf(IOException.class).hasMessageContaining("rsync download failed");
		assertThat(Files.exists(staging.resolve("missing"))).isFalse();
	}

	@Test
	public void customUploadWithoutDeletePreservesRemoteFiles() throws Exception {
		requireRsync();
		Path remote = temporaryFolder.newFolder("custom-remote").toPath();
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		Files.writeString(remote.resolve("preserved.txt"), "remote");
		var configuration = new DeployRsyncConfiguration();
		configuration.setDownloadArguments(List.of("-a", "--exclude=preserved.txt"));
		configuration.setUploadArguments(List.of("-a"));
		var transport = new RsyncDeployTransport(remote.toString(), staging, configuration, new SystemStreamLog());
		transport.fetch();
		assertThat(Files.exists(staging.resolve("preserved.txt"))).isFalse();
		Files.writeString(staging.resolve("new.txt"), "new");
		transport.publish();
		assertThat(Files.readString(remote.resolve("preserved.txt"))).isEqualTo("remote");
		assertThat(Files.readString(remote.resolve("new.txt"))).isEqualTo("new");
	}

	@Test
	public void mojoDryRunStagesWithoutPublishing() throws Exception {
		requireRsync();
		Path remote = temporaryFolder.newFolder("dry-remote").toPath();
		Path source = temporaryFolder.newFolder("source").toPath();
		Files.writeString(remote.resolve("existing.txt"), "remote");
		Files.writeString(source.resolve("new.txt"), "staged");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		P2DeployMojo mojo = rule.lookupConfiguredMojo(new File("target/test-classes/project-deploy-git"), "deploy");
		rule.setVariableValueToObject(mojo, "transport", "rsync");
		rule.setVariableValueToObject(mojo, "remote", remote.toString());
		rule.setVariableValueToObject(mojo, "stagingDirectory", staging.toFile());
		rule.setVariableValueToObject(mojo, "dryRun", true);
		mojo.getCopies().clear();
		mojo.getComposites().clear();
		var copy = new DeployCopyConfiguration();
		copy.setSourceDirectory(source.toFile());
		copy.setCopyAs("latest");
		mojo.getCopies().add(copy);
		mojo.execute();
		assertThat(Files.readString(staging.resolve("existing.txt"))).isEqualTo("remote");
		assertThat(Files.readString(staging.resolve("latest/new.txt"))).isEqualTo("staged");
		assertThat(Files.exists(remote.resolve("latest/new.txt"))).isFalse();
	}

	private static void requireRsync() {
		try {
			Process process = new ProcessBuilder("rsync", "--version").start();
			try (var output = process.getInputStream()) {
				output.readAllBytes();
			}
			Assume.assumeTrue("rsync executable unavailable", process.waitFor() == 0);
		} catch (IOException | InterruptedException e) {
			if (e instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			Assume.assumeNoException("rsync executable unavailable", e);
		}
	}
}
