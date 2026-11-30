package io.github.lorenzobettini.p2utils.p2composite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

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
		assertThatThrownBy(mojo::execute).hasMessageContaining("not implemented yet");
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
