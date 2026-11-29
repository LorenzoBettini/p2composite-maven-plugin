package io.github.lorenzobettini.p2utils.p2composite;

import static io.github.lorenzobettini.p2utils.p2composite.TestUtils.assertGeneratedChildren;
import static io.github.lorenzobettini.p2utils.p2composite.TestUtils.assertGeneratedChildrenDoNotContain;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.Assert.assertNotNull;

import java.io.File;
import java.io.IOException;

import org.apache.commons.io.FileUtils;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.testing.MojoRule;
import org.junit.Rule;
import org.junit.Test;

public class P2CompositeRemoveRepositoryMojoTest {
	private static final String TARGET_TEST_CLASSES = "target/test-classes/";
	private static final String TEST_REPOS = TARGET_TEST_CLASSES + "test-repos";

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
	public void testRemoveRepository() throws Exception {
		File pom = prepareComposite("project-remove-repository");
		File outputDirectory = new File(pom, "target/compositerepo");
		File childDirectory = new File(outputDirectory, "child1");

		runRemoveMojo(pom);

		assertThat(childDirectory).doesNotExist();
		assertGeneratedChildrenDoNotContain(outputDirectory, "child1");
	}

	@Test
	public void testMissingDirectoryStillRemovesMetadataByDefault() throws Exception {
		File pom = prepareComposite("project-remove-repository");
		File outputDirectory = new File(pom, "target/compositerepo");
		FileUtils.deleteDirectory(new File(outputDirectory, "child1"));

		runRemoveMojo(pom);

		assertGeneratedChildrenDoNotContain(outputDirectory, "child1");
	}

	@Test
	public void testFailIfMissingPreservesMetadata() throws Exception {
		File sourcePom = prepareComposite("project-remove-repository");
		File pom = getPom("project-remove-repository-fail-if-missing");
		FileUtils.copyDirectory(
				new File(sourcePom, "target/compositerepo"),
				new File(pom, "target/compositerepo"));
		File outputDirectory = new File(pom, "target/compositerepo");
		FileUtils.deleteDirectory(new File(outputDirectory, "child1"));
		P2CompositeRemoveRepositoryMojo mojo = lookupRemoveMojo(pom);

		assertThatThrownBy(mojo::execute)
				.isInstanceOf(MojoExecutionException.class)
				.hasMessageContaining("Child directory does not exist");

		assertGeneratedChildren(outputDirectory, false, "Composite Artifact Repository", "child1");
	}

	@Test
	public void testRejectsChildDirectoryOutsideOutputDirectory() throws Exception {
		File pom = getPom("project-remove-repository-outside-path");
		File outputDirectory = new File(pom, "target/compositerepo");
		File outsideDirectory = new File(pom, "target/outside");
		FileUtils.forceMkdir(outputDirectory);
		FileUtils.forceMkdir(outsideDirectory);
		File marker = new File(outsideDirectory, "keep.txt");
		FileUtils.writeStringToFile(marker, "keep", "UTF-8");
		P2CompositeRemoveRepositoryMojo mojo = lookupRemoveMojo(pom);

		assertThatThrownBy(mojo::execute)
				.isInstanceOf(MojoExecutionException.class)
				.hasMessageContaining("under outputDirectory");

		assertThat(marker).exists();
	}

	private File prepareComposite(String projectPath) throws Exception {
		File pom = getPom(projectPath);
		prepareSourceDirectory(pom);
		P2CompositeAddRepositoryMojo addMojo = rule.lookupConfiguredMojo(pom, "add-repository");
		assertNotNull(addMojo);
		addMojo.execute();
		return pom;
	}

	private void prepareSourceDirectory(File pom) throws IOException {
		FileUtils.copyDirectoryToDirectory(
				new File(TEST_REPOS, "repository"),
				new File(pom.getAbsoluteFile(), "target"));
	}

	private void runRemoveMojo(File pom) throws Exception {
		P2CompositeRemoveRepositoryMojo mojo = lookupRemoveMojo(pom);
		mojo.execute();
	}

	private P2CompositeRemoveRepositoryMojo lookupRemoveMojo(File pom) throws Exception {
		P2CompositeRemoveRepositoryMojo mojo = rule.lookupConfiguredMojo(pom, "remove-repository");
		assertNotNull(mojo);
		return mojo;
	}

	private File getPom(String projectPath) throws Exception {
		var targetDirectory = new File(TARGET_TEST_CLASSES + projectPath + "/target");
		FileUtils.deleteDirectory(targetDirectory);
		assertThat(targetDirectory).doesNotExist();
		File pom = new File(TARGET_TEST_CLASSES + projectPath);
		assertNotNull(pom);
		assertThat(pom).exists();
		return pom;
	}
}
