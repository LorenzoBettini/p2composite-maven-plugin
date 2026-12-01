package io.github.lorenzobettini.p2utils.p2composite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assert.assertNotNull;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.commons.io.FileUtils;
import org.apache.maven.plugin.testing.MojoRule;
import org.junit.Rule;
import org.junit.Test;

public class P2CopyRepositoryMojoTest {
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
	public void testDefaultCopy() throws Exception {
		String projectPath = "project-copy-repository";
		String outputFolder = "target/compositerepo";
		File pom = getPom(projectPath);
		prepareSourceDirectory(TEST_REPOS, projectPath, "target", "repository");
		File staleFile = new File(pom, outputFolder + "/child1/stale.txt");
		FileUtils.writeStringToFile(staleFile, "keep me", StandardCharsets.UTF_8);
		runMojo(pom);

		File expectedOutputDirectory = new File(pom.getAbsoluteFile(), outputFolder);
		File expectedCopiedDirectory = new File(expectedOutputDirectory, "child1");
		assertThat(expectedCopiedDirectory)
			.isNotEmptyDirectory();
		assertThat(staleFile).hasContent("keep me");
	}

	@Test
	public void testCopyWithOptions() throws Exception {
		String projectPath = "project-copy-repository-with-options";
		String outputFolder = "target/customrepo";
		File pom = getPom(projectPath);
		prepareSourceDirectory(TEST_REPOS, projectPath, "target", "myrepo");
		File staleFile = new File(pom, outputFolder + "/latest/stale.txt");
		FileUtils.writeStringToFile(staleFile, "remove me", StandardCharsets.UTF_8);
		runMojo(pom);

		File expectedOutputDirectory = new File(pom.getAbsoluteFile(), outputFolder);
		File expectedCopiedDirectory = new File(expectedOutputDirectory, "latest");
		assertThat(expectedCopiedDirectory)
			.isNotEmptyDirectory();
		assertThat(staleFile).doesNotExist();
	}

	private void prepareSourceDirectory(String sourceFolder, String projectPath, String outputFolder, String childDirName) throws IOException {
		FileUtils.copyDirectoryToDirectory(
			new File(sourceFolder, childDirName),
			new File(TARGET_TEST_CLASSES + projectPath, outputFolder));
	}

	private P2CopyRepositoryMojo runMojo(File pom) throws Exception {
		P2CopyRepositoryMojo myMojo = rule.lookupConfiguredMojo(pom, "copy-repository");
		assertNotNull(myMojo);
		myMojo.execute();
		return myMojo;
	}

	private File getPom(String projectPath) throws Exception {
		var targetDirectory = new File(
			TARGET_TEST_CLASSES + projectPath + "/target");
		FileUtils.deleteDirectory(targetDirectory);
		assertThat(targetDirectory)
			.doesNotExist();
		File pom = new File(TARGET_TEST_CLASSES + projectPath);
		assertNotNull(pom);
		assertThat(pom).exists();
		return pom;
	}

}
