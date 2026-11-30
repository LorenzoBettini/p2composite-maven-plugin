package io.github.lorenzobettini.p2utils.p2composite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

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
	public void logsOutputBeforeProcessExitWithoutBufferingTheStream() throws Exception {
		String remote = "user:secret@host:/updates";
		var firstLineLogged = new AtomicBoolean();
		var process = new ScriptedProcess(remote, 2000, 0, firstLineLogged);
		var messages = new ArrayList<String>();
		var log = new SystemStreamLog() {
			@Override
			public void info(CharSequence content) {
				String message = content.toString();
				assertThat(message).doesNotContain(remote);
				assertThat(process.isAlive()).isTrue();
				messages.add(message);
				if (message.contains("line-0")) {
					firstLineLogged.set(true);
				}
			}
		};
		var transport = new RsyncDeployTransport(remote, temporaryFolder.getRoot().toPath().resolve("stage"),
				new DeployRsyncConfiguration(), log, command -> process);
		transport.fetch();
		assertThat(firstLineLogged).isTrue();
		assertThat(messages).hasSize(2000);
		assertThat(messages.get(0)).contains("rsync download: line-0 [remote]");
		assertThat(messages.get(1999)).contains("line-1999");
	}

	@Test
	public void failureIncludesExitCodeAndOnlyRecentRedactedOutput() throws Exception {
		String remote = "user:secret@host:/updates";
		var firstLineLogged = new AtomicBoolean();
		var process = new ScriptedProcess(remote, 1000, 23, firstLineLogged);
		var messages = new ArrayList<String>();
		var log = new SystemStreamLog() {
			@Override
			public void info(CharSequence content) {
				messages.add(content.toString());
				firstLineLogged.set(true);
			}
		};
		var transport = new RsyncDeployTransport(remote, temporaryFolder.getRoot().toPath().resolve("stage"),
				new DeployRsyncConfiguration(), log, command -> process);
		assertThatThrownBy(transport::fetch).isInstanceOf(IOException.class)
				.hasMessageContaining("rsync download failed (exit 23)")
				.hasMessageContaining("line-999 [remote]")
				.hasMessageNotContaining("line-0 ")
				.hasMessageNotContaining(remote);
		assertThat(messages).hasSize(1000).allSatisfy(message -> assertThat(message).doesNotContain(remote));
	}

	@Test
	public void startFailureKeepsOperationAndMasksRemote() throws Exception {
		String remote = "user:secret@host:/updates";
		var transport = new RsyncDeployTransport(remote, temporaryFolder.getRoot().toPath().resolve("stage"),
				new DeployRsyncConfiguration(), new SystemStreamLog(),
				command -> { throw new IOException("cannot reach " + remote); });
		assertThatThrownBy(transport::fetch).isInstanceOf(IOException.class)
				.hasMessageContaining("Unable to start rsync download")
				.hasMessageContaining("[remote]")
				.hasMessageNotContaining(remote);
	}

	@Test
	public void interruptionDestroysProcessAndRestoresInterruptStatus() throws Exception {
		var firstLineLogged = new AtomicBoolean();
		var process = new ScriptedProcess("remote", 0, 0, firstLineLogged) {
			@Override
			public int waitFor() throws InterruptedException {
				throw new InterruptedException("interrupted");
			}
		};
		var transport = new RsyncDeployTransport("remote", temporaryFolder.getRoot().toPath().resolve("stage"),
				new DeployRsyncConfiguration(), new SystemStreamLog(), command -> process);
		try {
			assertThatThrownBy(transport::fetch).isInstanceOf(IOException.class)
					.hasMessageContaining("Interrupted during rsync download");
			assertThat(process.wasDestroyed()).isTrue();
			assertThat(Thread.currentThread().isInterrupted()).isTrue();
		} finally {
			Thread.interrupted();
		}
	}

	private static class ScriptedProcess extends Process {
		private final String remote;
		private final int lineCount;
		private final int status;
		private final AtomicBoolean firstLineLogged;
		private int nextLine;
		private boolean exited;
		private boolean destroyed;

		ScriptedProcess(String remote, int lineCount, int status, AtomicBoolean firstLineLogged) {
			this.remote = remote;
			this.lineCount = lineCount;
			this.status = status;
			this.firstLineLogged = firstLineLogged;
		}

		@Override
		public InputStream getInputStream() {
			return new InputStream() {
				private byte[] line = new byte[0];
				private int position;

				@Override
				public int read() throws IOException {
					byte[] oneByte = new byte[1];
					return read(oneByte, 0, 1) == -1 ? -1 : oneByte[0] & 0xff;
				}

				@Override
				public int read(byte[] bytes, int offset, int length) {
					if (length == 0) {
						return 0;
					}
					if (position == line.length) {
						if (nextLine == lineCount) {
							return -1;
						}
						if (nextLine > 0) {
							assertThat(firstLineLogged).as("first line logged before next output is read").isTrue();
						}
						line = ("line-" + nextLine++ + " " + remote + "\n").getBytes(StandardCharsets.UTF_8);
						position = 0;
					}
					int count = Math.min(length, line.length - position);
					System.arraycopy(line, position, bytes, offset, count);
					position += count;
					return count;
				}
			};
		}

		@Override
		public OutputStream getOutputStream() {
			return OutputStream.nullOutputStream();
		}

		@Override
		public InputStream getErrorStream() {
			return InputStream.nullInputStream();
		}

		@Override
		public int waitFor() throws InterruptedException {
			exited = true;
			return status;
		}

		@Override
		public int exitValue() {
			if (!exited) {
				throw new IllegalThreadStateException();
			}
			return status;
		}

		@Override
		public boolean isAlive() {
			return !exited;
		}

		@Override
		public void destroy() {
			destroyed = true;
			exited = true;
		}

		boolean wasDestroyed() {
			return destroyed;
		}

		@Override
		public Process destroyForcibly() {
			destroy();
			return this;
		}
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
		P2DeployMojo mojo = rule.lookupConfiguredMojo(new File("target/test-classes/project-deploy-rsync"), "deploy");
		assertThat(mojo.getTransport()).isEqualTo("rsync");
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
