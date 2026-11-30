package io.github.lorenzobettini.p2utils.p2composite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;

import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.plugin.testing.MojoRule;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class P2DeployMojoTest {
	@Rule
	public MojoRule rule = new MojoRule() {
		@Override
		protected void before() throws Throwable {
		}

		@Override
		protected void after() {
		}
	};

	@Rule
	public TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Test
	public void descriptorDeclaresDeployPhaseAndParameters() throws Exception {
		String descriptor = Files.readString(Path.of("target/classes/META-INF/maven/plugin.xml"));
		assertThat(descriptor).contains("<goal>deploy</goal>", "<phase>deploy</phase>",
				"<name>copies</name>", "<name>composites</name>", "<name>transport</name>");
	}

	@Test
	public void bindsMultipleCopiesAndComposites() throws Exception {
		P2DeployMojo mojo = lookup("project-deploy-full");
		assertThat(mojo).isNotInstanceOf(AbstractP2CompositeMojo.class);
		assertThat(mojo.getTransport()).isEqualTo("rsync");
		assertThat(mojo.getRemote()).isEqualTo("host:/updates/");
		assertThat(mojo.getBranch()).isEqualTo("release");
		assertThat(mojo.isDryRun()).isTrue();
		assertPathEndsWith(mojo.getStagingDirectory(), "target", "p2-staging");
		assertThat(mojo.getGit().getCommitMessage()).isEqualTo("Publish updates");
		assertThat(mojo.getRsync().getRemoteShell()).isEqualTo("ssh -p 2222");
		assertThat(mojo.getRsync().getDownloadArguments()).containsExactly("-az", "--exclude=large/*");
		assertThat(mojo.getRsync().getUploadArguments()).containsExactly("-av", "--delete");
		assertThat(mojo.getCopies()).hasSize(2);
		assertThat(mojo.getCopies().get(0).getCopyAs()).isEqualTo("releases/1.2");
		assertThat(mojo.getCopies().get(0).isReplace()).isFalse();
		assertPathEndsWith(mojo.getCopies().get(1).getSourceDirectory(), "target", "other");
		assertThat(mojo.getCopies().get(1).getCopyAs()).isEqualTo("latest");
		assertThat(mojo.getCopies().get(1).isReplace()).isTrue();
		assertThat(mojo.getComposites()).hasSize(2);
		var first = mojo.getComposites().get(0);
		assertPathEndsWith(first.getOutputDirectory(), "target", "p2-staging", "updates", "1.x");
		assertThat(first.getName()).isEqualTo("Release 1.x");
		assertThat(first.isAtomic()).isTrue();
		assertThat(first.isCompressed()).isTrue();
		assertThat(first.isShow()).isTrue();
		assertThat(first.getChildrenToAdd()).containsExactly("../../../releases/1.2", "https://example.org/p2");
		assertThat(first.getChildrenToRemove()).containsExactly("../../../releases/1.0");
		assertThat(first.getKeep()).isEqualTo(3);
		assertThat(first.isFailIfMissing()).isTrue();
		assertThat(mojo.getComposites().get(1).getChildrenToAdd()).containsExactly("updates/1.x");
		mojo.validateConfiguration();
		assertPathEndsWith(mojo.getCopies().get(0).getSourceDirectory(), "target", "repository");
	}

	@Test
	public void missingOptionalValuesUseDocumentedDefaults() throws Exception {
		P2DeployMojo mojo = lookup("project-deploy-defaults");
		assertThat(mojo.getBranch()).isNull();
		assertThat(mojo.isDryRun()).isFalse();
		assertPathEndsWith(mojo.getStagingDirectory(), "target", "p2-staging");
		assertThat(mojo.getGit().getCommitMessage()).isEqualTo("Update p2 composite site");
		assertThat(mojo.getRsync().getRemoteShell()).isNull();
		assertThat(mojo.getRsync().getDownloadArguments()).containsExactly("-av");
		assertThat(mojo.getRsync().getUploadArguments()).containsExactly("-av", "--delete");
		assertThat(mojo.getCopies().get(0).isReplace()).isFalse();
		var composite = mojo.getComposites().get(0);
		assertThat(composite.getName()).isEqualTo("Composite Artifact Repository");
		assertThat(composite.isAtomic()).isFalse();
		assertThat(composite.isCompressed()).isFalse();
		assertThat(composite.isShow()).isFalse();
		assertThat(composite.getChildrenToAdd()).isEmpty();
		assertThat(composite.getChildrenToRemove()).isEmpty();
		assertThat(composite.getKeep()).isNull();
		assertThat(composite.isFailIfMissing()).isFalse();
		mojo.validateConfiguration();
		assertPathEndsWith(mojo.getCopies().get(0).getSourceDirectory(), "target", "repository");
		assertThatThrownBy(mojo::execute).hasMessageContaining("not supported yet");
	}

	@Test
	public void rejectsInvalidTransportAndRequiredFields() throws Exception {
		P2DeployMojo mojo = lookup("project-deploy-defaults");
		rule.setVariableValueToObject(mojo, "transport", "ftp");
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("transport");
		rule.setVariableValueToObject(mojo, "transport", "git");
		rule.setVariableValueToObject(mojo, "remote", "  ");
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("remote");
		rule.setVariableValueToObject(mojo, "remote", "file:///tmp/site.git");
		mojo.getCopies().get(0).setCopyAs(" ");
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("copyAs");
		mojo.getCopies().get(0).setCopyAs("latest");
		mojo.getComposites().get(0).setOutputDirectory(null);
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("outputDirectory");
	}

	@Test
	public void rejectsInvalidKeepAndUnsafePaths() throws Exception {
		P2DeployMojo mojo = lookup("project-deploy-defaults");
		mojo.getComposites().get(0).setKeep(0);
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("keep must be positive");
		mojo.getComposites().get(0).setKeep(null);
		mojo.getComposites().get(0).setOutputDirectory(temporaryFolder.newFolder("outside-staging"));
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("outputDirectory must be within stagingDirectory");
		mojo.getComposites().get(0).setOutputDirectory(mojo.getStagingDirectory());
		mojo.getCopies().get(0).setCopyAs("../outside");
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("copyAs must be a child path");
		mojo.getCopies().get(0).setCopyAs("latest");
		rule.setVariableValueToObject(mojo, "stagingDirectory", mojo.getStagingDirectory().toPath().getRoot().toFile());
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("stagingDirectory");
		rule.setVariableValueToObject(mojo, "stagingDirectory", new File("target/test-classes/project-deploy-defaults/src"));
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("stagingDirectory inside the project");
	}

	@Test
	public void rejectsOutputThroughEscapingSymbolicLink() throws Exception {
		P2DeployMojo mojo = lookup("project-deploy-defaults");
		Path staging = mojo.getStagingDirectory().toPath();
		Files.createDirectories(staging);
		Path link = staging.resolve("escape");
		Path outside = temporaryFolder.newFolder("outside-staging").toPath();
		try {
			Files.deleteIfExists(link);
			Files.createSymbolicLink(link, outside);
		} catch (UnsupportedOperationException | java.io.IOException | SecurityException e) {
			Assume.assumeNoException(e);
		}
		mojo.getComposites().get(0).setOutputDirectory(link.resolve("outside").toFile());
		assertThatThrownBy(mojo::validateConfiguration).hasMessageContaining("outputDirectory must be within stagingDirectory");
	}

	@Test
	public void stagesCopiesAndCompositesInConfiguredOrderAndPublishes() throws Exception {
		Path remote = temporaryFolder.newFolder("remote").toPath();
		Path source = temporaryFolder.newFolder("source").toPath();
		Files.writeString(remote.resolve("preserved.txt"), "existing");
		Path fixture = Path.of("src/test/resources/test-repos/child1");
		Files.copy(fixture.resolve("compositeArtifacts.xml"), source.resolve("compositeArtifacts.xml"));
		Files.copy(fixture.resolve("compositeContent.xml"), source.resolve("compositeContent.xml"));
		Files.writeString(source.resolve("new.txt"), "release");
		P2DeployMojo mojo = localMojo(remote);
		Path staging = mojo.getStagingDirectory().toPath();
		Files.createDirectories(staging);
		Files.writeString(staging.resolve("stale.txt"), "old staging");
		DeployCopyConfiguration release = new DeployCopyConfiguration();
		release.setSourceDirectory(source.toFile());
		release.setCopyAs("releases/1.2");
		DeployCopyConfiguration latest = new DeployCopyConfiguration();
		latest.setSourceDirectory(source.toFile());
		latest.setCopyAs("latest");
		latest.setReplace(true);
		mojo.getCopies().clear();
		mojo.getCopies().addAll(List.of(release, latest));
		DeployCompositeConfiguration nested = new DeployCompositeConfiguration();
		nested.setOutputDirectory(staging.resolve("updates/1.x").toFile());
		nested.setChildrenToAdd(List.of("../../releases/1.2"));
		DeployCompositeConfiguration root = new DeployCompositeConfiguration();
		root.setOutputDirectory(staging.toFile());
		root.setChildrenToAdd(List.of("updates/1.x"));
		mojo.getComposites().clear();
		mojo.getComposites().addAll(List.of(nested, root));
		List<String> updates = new ArrayList<>();
		mojo.setLog(new SystemStreamLog() {
			@Override
			public void info(CharSequence content) {
				if (content.toString().startsWith("Updating composite ")) {
					updates.add(content.toString());
				}
			}
		});

		mojo.execute();
		assertThat(updates).hasSize(2);
		assertThat(updates.get(0)).contains(staging.resolve("updates/1.x").toString());
		assertThat(updates.get(1)).contains("Updating composite " + staging + " (");
		assertThat(Files.exists(staging.resolve("stale.txt"))).isFalse();
		assertThat(Files.readString(remote.resolve("preserved.txt"))).isEqualTo("existing");
		assertThat(Files.readString(remote.resolve("releases/1.2/new.txt"))).isEqualTo("release");
		assertThat(Files.readString(remote.resolve("latest/new.txt"))).isEqualTo("release");
		assertThat(CustomCompositeRepositoryApplication.extractChildLocations(
				CustomCompositeRepositoryApplication.readCompositeArtifacts(remote.resolve("updates/1.x").toFile())))
				.containsExactly("../../releases/1.2");
		assertThat(CustomCompositeRepositoryApplication.extractChildLocations(
				CustomCompositeRepositoryApplication.readCompositeArtifacts(remote.toFile())))
				.containsExactly("updates/1.x");
		FileTime publicationTime = FileTime.fromMillis(1_000_000L);
		Files.setLastModifiedTime(remote.resolve("p2.index"), publicationTime);
		mojo.execute();
		assertThat(Files.getLastModifiedTime(remote.resolve("p2.index"))).isEqualTo(publicationTime);
	}

	@Test
	public void dryRunStagesButDoesNotPublish() throws Exception {
		Path remote = temporaryFolder.newFolder("dry-remote").toPath();
		Files.writeString(remote.resolve("existing.txt"), "existing");
		P2DeployMojo mojo = localMojo(remote);
		rule.setVariableValueToObject(mojo, "dryRun", true);
		mojo.getCopies().clear();
		mojo.getComposites().clear();
		DeployCompositeConfiguration root = new DeployCompositeConfiguration();
		root.setOutputDirectory(mojo.getStagingDirectory());
		mojo.getComposites().add(root);
		mojo.execute();
		assertThat(Files.readString(mojo.getStagingDirectory().toPath().resolve("existing.txt"))).isEqualTo("existing");
		assertThat(Files.exists(mojo.getStagingDirectory().toPath().resolve("p2.index"))).isTrue();
		assertThat(Files.exists(remote.resolve("p2.index"))).isFalse();
	}

	@Test
	public void failedFetchAndUnsupportedFeaturesDoNotChangeRemote() throws Exception {
		Path remote = temporaryFolder.getRoot().toPath().resolve("missing-remote");
		P2DeployMojo mojo = localMojo(remote);
		mojo.getCopies().clear();
		mojo.getComposites().clear();
		assertThatThrownBy(mojo::execute).hasMessageContaining("Local remote must be an existing");
		Files.createDirectory(remote);
		Files.writeString(remote.resolve("marker"), "keep");
		DeployCompositeConfiguration root = new DeployCompositeConfiguration();
		root.setOutputDirectory(mojo.getStagingDirectory());
		root.setKeep(1);
		mojo.getComposites().add(root);
		assertThatThrownBy(mojo::execute).hasMessageContaining("retention and physical child removal are not supported");
		assertThat(Files.readString(remote.resolve("marker"))).isEqualTo("keep");
	}

	@Test
	public void stagingCleanupDoesNotFollowSymbolicLinks() throws Exception {
		Path remote = temporaryFolder.newFolder("link-remote").toPath();
		Path outside = temporaryFolder.newFolder("outside").toPath();
		Files.writeString(outside.resolve("marker"), "safe");
		P2DeployMojo mojo = localMojo(remote);
		mojo.getCopies().clear();
		mojo.getComposites().clear();
		Path staging = mojo.getStagingDirectory().toPath();
		Files.createDirectories(staging);
		try {
			Files.createSymbolicLink(staging.resolve("old-link"), outside);
		} catch (UnsupportedOperationException | java.io.IOException | SecurityException e) {
			Assume.assumeNoException(e);
		}
		mojo.execute();
		assertThat(Files.exists(staging.resolve("old-link"))).isFalse();
		assertThat(Files.readString(outside.resolve("marker"))).isEqualTo("safe");
	}

	@Test
	public void failedCompositeUpdateDoesNotPublish() throws Exception {
		Path remote = temporaryFolder.newFolder("failure-remote").toPath();
		Files.writeString(remote.resolve("marker"), "safe");
		P2DeployMojo mojo = localMojo(remote);
		mojo.getCopies().clear();
		mojo.getComposites().clear();
		DeployCompositeConfiguration composite = new DeployCompositeConfiguration();
		composite.setOutputDirectory(mojo.getStagingDirectory());
		composite.setChildrenToAdd(List.of("http://[invalid"));
		mojo.getComposites().add(composite);
		assertThatThrownBy(mojo::execute).hasMessageContaining("Error deploying p2 site");
		assertThat(Files.readString(remote.resolve("marker"))).isEqualTo("safe");
		assertThat(Files.exists(remote.resolve("p2.index"))).isFalse();
	}

	private P2DeployMojo localMojo(Path remote) throws Exception {
		P2DeployMojo mojo = lookup("project-deploy-defaults");
		rule.setVariableValueToObject(mojo, "transport", "local");
		rule.setVariableValueToObject(mojo, "remote", remote.toString());
		rule.setVariableValueToObject(mojo, "stagingDirectory", temporaryFolder.getRoot().toPath().resolve("staging").toFile());
		return mojo;
	}

	private P2DeployMojo lookup(String fixture) throws Exception {
		return rule.lookupConfiguredMojo(new File("target/test-classes/" + fixture), "deploy");
	}

	private static void assertPathEndsWith(File actual, String first, String... more) {
		Path suffix = Path.of(first, more);
		assertThat(actual.toPath().endsWith(suffix))
				.as("Expected %s to end with %s", actual, suffix)
				.isTrue();
	}
}
