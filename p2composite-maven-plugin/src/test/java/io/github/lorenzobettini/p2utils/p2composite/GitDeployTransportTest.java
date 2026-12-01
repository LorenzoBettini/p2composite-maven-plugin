package io.github.lorenzobettini.p2utils.p2composite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.DosFileAttributeView;
import java.util.List;
import java.util.Map;

import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.plugin.testing.MojoRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class GitDeployTransportTest {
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

	private final Map<String, String> identity = Map.of(
			"GIT_AUTHOR_NAME", "P2 Test", "GIT_AUTHOR_EMAIL", "p2@example.invalid",
			"GIT_COMMITTER_NAME", "P2 Test", "GIT_COMMITTER_EMAIL", "p2@example.invalid");

	@Test
	public void clearsReadOnlyGitObjectsBeforeCloningAgain() throws Exception {
		Path bare = bare("read-only.git");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		GitDeployTransport first = transport(bare, null, staging, "Initial site");
		first.fetch();
		Files.writeString(staging.resolve("site.txt"), "content");
		first.publish();
		try (var files = Files.walk(staging.resolve(".git/objects"))) {
			Path object = files.filter(Files::isRegularFile).findFirst().orElseThrow();
			DosFileAttributeView dos = Files.getFileAttributeView(object, DosFileAttributeView.class);
			if (dos != null) {
				assertThat(object.toFile().setWritable(true)).isTrue();
				dos.setReadOnly(true);
			}
		}
		transport(bare, null, staging, "Unused").fetch();
		assertThat(Files.readString(staging.resolve("site.txt"))).isEqualTo("content");
	}

	@Test
	public void firstSecondAndNoOpDeployment() throws Exception {
		Path bare = bare("site.git");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		GitDeployTransport first = transport(bare, null, staging, "First site");
		first.fetch();
		Files.writeString(staging.resolve("obsolete.txt"), "old");
		Files.createDirectories(staging.resolve("releases/1.0"));
		Files.writeString(staging.resolve("releases/1.0/p2.index"), "old");
		first.publish();
		String firstHead = git("--git-dir=" + bare, "rev-parse", "HEAD");
		assertThat(git("--git-dir=" + bare, "log", "-1", "--format=%s")).isEqualTo("First site");
		assertThat(git("--git-dir=" + bare, "show", "HEAD:obsolete.txt")).isEqualTo("old");

		GitDeployTransport second = transport(bare, null, staging, "Second site");
		second.fetch();
		assertThat(Files.exists(staging.resolve("releases/1.0/p2.index"))).isTrue();
		Files.delete(staging.resolve("obsolete.txt"));
		Files.delete(staging.resolve("releases/1.0/p2.index"));
		Files.delete(staging.resolve("releases/1.0"));
		Files.writeString(staging.resolve("current.txt"), "new");
		second.publish();
		String secondHead = git("--git-dir=" + bare, "rev-parse", "HEAD");
		assertThat(secondHead).isNotEqualTo(firstHead);
		assertThat(git("--git-dir=" + bare, "ls-tree", "-r", "--name-only", "HEAD")).contains("current.txt").doesNotContain("obsolete.txt", "releases/1.0");

		GitDeployTransport noOp = transport(bare, null, staging, "Should not commit");
		noOp.fetch();
		noOp.publish();
		assertThat(git("--git-dir=" + bare, "rev-parse", "HEAD")).isEqualTo(secondHead);
	}

	@Test
	public void selectsExistingBranchAndDoesNotPushDryRun() throws Exception {
		Path bare = bare("branches.git");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		GitDeployTransport main = transport(bare, null, staging, "Initial");
		main.fetch();
		Files.writeString(staging.resolve("original.txt"), "main");
		main.publish();
		String mainHead = git("--git-dir=" + bare, "rev-parse", "HEAD");
		git("--git-dir=" + bare, "branch", "release", "HEAD");

		GitDeployTransport release = transport(bare, "release", staging, "Release update");
		release.fetch();
		Files.writeString(staging.resolve("draft.txt"), "staged only");
		assertThat(git("--git-dir=" + bare, "rev-parse", "refs/heads/release")).isEqualTo(mainHead);
		// A dry run ends after staging, with no call to publish.
		release.fetch();
		assertThat(Files.exists(staging.resolve("draft.txt"))).isFalse();
		Files.writeString(staging.resolve("released.txt"), "release");
		release.publish();
		assertThat(git("--git-dir=" + bare, "rev-parse", "HEAD")).isEqualTo(mainHead);
		assertThat(git("--git-dir=" + bare, "show", "release:released.txt")).isEqualTo("release");
	}

	@Test
	public void initialDeploymentCanSelectNewBranch() throws Exception {
		Path bare = bare("new-branch.git");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		GitDeployTransport transport = transport(bare, "release", staging, "Initial release");
		transport.fetch();
		Files.writeString(staging.resolve("site.txt"), "release");
		transport.publish();
		assertThat(git("--git-dir=" + bare, "show", "release:site.txt")).isEqualTo("release");
	}

	@Test
	public void shallowCloneAndFullCloneHaveDifferentHistory() throws Exception {
		Path bare = bare("history.git");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		for (int i = 1; i <= 3; i++) {
			GitDeployTransport deploy = transport(bare, null, staging, "Commit " + i);
			deploy.fetch();
			Files.writeString(staging.resolve("site.txt"), "version " + i);
			deploy.publish();
		}
		String remote = bare.toUri().toString();
		new GitDeployTransport(remote, null, staging, "Unused", 1, new SystemStreamLog(), identity).fetch();
		assertThat(git("-C", staging.toString(), "rev-list", "--count", "HEAD")).isEqualTo("1");
		assertThat(Files.exists(staging.resolve(".git/shallow"))).isTrue();
		new GitDeployTransport(remote, null, staging, "Unused", 0, new SystemStreamLog(), identity).fetch();
		assertThat(git("-C", staging.toString(), "rev-list", "--count", "HEAD")).isEqualTo("3");
		assertThat(Files.exists(staging.resolve(".git/shallow"))).isFalse();
	}

	@Test
	public void shallowCloneSelectsNonDefaultBranchFromFileRemote() throws Exception {
		Path bare = bare("shallow-branches.git");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		GitDeployTransport initial = transport(bare, null, staging, "Initial");
		initial.fetch();
		Files.writeString(staging.resolve("site.txt"), "main");
		initial.publish();
		git("--git-dir=" + bare, "branch", "release", "HEAD");
		GitDeployTransport release = new GitDeployTransport(bare.toUri().toString(), "release", staging,
				"Release", 1, new SystemStreamLog(), identity);
		release.fetch();
		assertThat(git("-C", staging.toString(), "branch", "--show-current")).isEqualTo("release");
		Files.writeString(staging.resolve("site.txt"), "release");
		release.publish();
		assertThat(git("--git-dir=" + bare, "show", "release:site.txt")).isEqualTo("release");
		assertThat(git("--git-dir=" + bare, "show", "HEAD:site.txt")).isEqualTo("main");
	}

	@Test
	public void doesNotCreateMissingBranchOnNonemptyRemoteWithUnbornDefault() throws Exception {
		Path bare = bare("unborn-default.git");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		GitDeployTransport initial = transport(bare, "release", staging, "Initial");
		initial.fetch();
		Files.writeString(staging.resolve("site.txt"), "release");
		initial.publish();
		GitDeployTransport existing = transport(bare, "release", staging, "Unused");
		existing.fetch();
		assertThat(git("-C", staging.toString(), "branch", "--show-current")).isEqualTo("release");
		GitDeployTransport missing = transport(bare, "missing", staging, "Unused");
		assertThatThrownBy(missing::fetch).isInstanceOf(IOException.class).hasMessageContaining("git select branch failed");
	}

	@Test
	public void reportsCloneAndPushFailures() throws Exception {
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		GitDeployTransport missing = transport(temporaryFolder.getRoot().toPath().resolve("missing.git"), null, staging, "Unused");
		assertThatThrownBy(missing::fetch).isInstanceOf(IOException.class).hasMessageContaining("git clone failed");

		Path bare = bare("failure.git");
		GitDeployTransport transport = transport(bare, null, staging, "Cannot push");
		transport.fetch();
		Files.writeString(staging.resolve("site.txt"), "content");
		git("-C", staging.toString(), "remote", "set-url", "origin", temporaryFolder.getRoot().toPath().resolve("missing.git").toString());
		assertThatThrownBy(transport::publish)
				.isInstanceOf(IOException.class).hasMessageContaining("git push failed");
	}

	@Test
	public void mojoDryRunStagesCopiesWithoutPublishing() throws Exception {
		Path bare = bare("dry-run.git");
		Path source = temporaryFolder.newFolder("source").toPath();
		Files.writeString(source.resolve("p2.index"), "site");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		P2DeployMojo mojo = rule.lookupConfiguredMojo(new File("target/test-classes/project-deploy-git"), "deploy");
		assertThat(mojo.getTransport()).isEqualTo("git");
		rule.setVariableValueToObject(mojo, "remote", bare.toString());
		rule.setVariableValueToObject(mojo, "stagingDirectory", staging.toFile());
		rule.setVariableValueToObject(mojo, "dryRun", true);
		mojo.getComposites().clear();
		mojo.getCopies().clear();
		DeployCopyConfiguration copy = new DeployCopyConfiguration();
		copy.setSourceDirectory(source.toFile());
		copy.setCopyAs("latest");
		mojo.getCopies().add(copy);
		mojo.execute();
		assertThat(Files.readString(staging.resolve("latest/p2.index"))).isEqualTo("site");
		assertThat(git("--git-dir=" + bare, "for-each-ref", "--format=%(refname)", "refs/heads")).isEmpty();
	}

	@Test
	public void negativeDepthIsRejectedBeforeFetch() throws Exception {
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		P2DeployMojo mojo = rule.lookupConfiguredMojo(new File("target/test-classes/project-deploy-git"), "deploy");
		assertThat(mojo.getGit().getDepth()).isEqualTo(1);
		rule.setVariableValueToObject(mojo, "remote", temporaryFolder.getRoot().toPath().resolve("missing.git").toString());
		rule.setVariableValueToObject(mojo, "stagingDirectory", staging.toFile());
		mojo.getGit().setDepth(-1);
		assertThatThrownBy(mojo::execute).hasMessageContaining("git.depth must not be negative");
		assertThat(Files.exists(staging)).isFalse();
	}

	@Test
	public void gitStagingRetainsNewChildAndPublishesPhysicalCleanup() throws Exception {
		Path bare = bare("retention.git");
		Path staging = temporaryFolder.getRoot().toPath().resolve("stage");
		Path source = temporaryFolder.newFolder("p2-source").toPath();
		Path fixture = Path.of("src/test/resources/test-repos/child1");
		Files.copy(fixture.resolve("compositeArtifacts.xml"), source.resolve("compositeArtifacts.xml"));
		Files.copy(fixture.resolve("compositeContent.xml"), source.resolve("compositeContent.xml"));

		P2DeployMojo first = gitMojo(bare, staging, source, "releases/1.0");
		first.execute();
		transport(bare, null, staging, "First release").publish();
		assertThat(git("--git-dir=" + bare, "ls-tree", "-r", "--name-only", "HEAD"))
				.contains("releases/1.0/compositeArtifacts.xml");

		P2DeployMojo second = gitMojo(bare, staging, source, "releases/1.1");
		second.execute();
		assertThat(Files.exists(staging.resolve("releases/1.0"))).isFalse();
		transport(bare, null, staging, "Second release").publish();
		String tree = git("--git-dir=" + bare, "ls-tree", "-r", "--name-only", "HEAD");
		assertThat(tree).contains("releases/1.1/compositeArtifacts.xml").doesNotContain("releases/1.0");
	}

	private P2DeployMojo gitMojo(Path bare, Path staging, Path source, String child) throws Exception {
		P2DeployMojo mojo = rule.lookupConfiguredMojo(new File("target/test-classes/project-deploy-git"), "deploy");
		assertThat(mojo.getTransport()).isEqualTo("git");
		rule.setVariableValueToObject(mojo, "remote", bare.toString());
		rule.setVariableValueToObject(mojo, "stagingDirectory", staging.toFile());
		rule.setVariableValueToObject(mojo, "dryRun", true);
		mojo.getCopies().clear();
		DeployCopyConfiguration copy = new DeployCopyConfiguration();
		copy.setSourceDirectory(source.toFile());
		copy.setCopyAs(child);
		mojo.getCopies().add(copy);
		mojo.getComposites().clear();
		DeployCompositeConfiguration composite = new DeployCompositeConfiguration();
		composite.setOutputDirectory(staging.toFile());
		composite.setChildrenToAdd(List.of(child));
		composite.setKeep(1);
		mojo.getComposites().add(composite);
		return mojo;
	}

	private Path bare(String name) throws Exception {
		Path path = temporaryFolder.getRoot().toPath().resolve(name);
		git("init", "--bare", path.toString());
		return path;
	}

	private GitDeployTransport transport(Path bare, String branch, Path staging, String commitMessage) {
		return new GitDeployTransport(bare.toString(), branch, staging, commitMessage, 1, new SystemStreamLog(), identity);
	}

	private String git(String... arguments) throws Exception {
		var command = new java.util.ArrayList<>(List.of("git"));
		command.addAll(List.of(arguments));
		var builder = new ProcessBuilder(command).redirectErrorStream(true);
		builder.environment().putAll(identity);
		Process process = builder.start();
		String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
		int exit = process.waitFor();
		if (exit != 0) {
			throw new IOException("git fixture command failed (exit " + exit + "): " + output);
		}
		return output;
	}
}
