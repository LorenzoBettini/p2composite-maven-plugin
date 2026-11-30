package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import javax.inject.Inject;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/**
 * Configure deployment of copies and ordered p2 composite updates. Execution
 * is reserved for the staging and transport implementation.
 */
@Mojo(name = "deploy", defaultPhase = LifecyclePhase.DEPLOY)
public class P2DeployMojo extends AbstractMojo {
	/** Transport to use: git or rsync. */
	@Parameter(required = true)
	private String transport;

	/** Git repository or rsync remote, passed unchanged to the selected tool. */
	@Parameter(required = true)
	private String remote;

	/** Optional exact Git branch; omitted to use the remote default. */
	@Parameter
	private String branch;

	/** Clean staging area; defaults to the project's target/p2-staging. */
	@Parameter(defaultValue = "${project.build.directory}/p2-staging")
	private File stagingDirectory;

	/** Stage changes without publishing to the remote. */
	@Parameter(defaultValue = "false")
	private boolean dryRun;

	/** Copies in declaration order, using &lt;copies&gt;&lt;copy&gt;. Each sourceDirectory
	 * defaults to the project's target/repository; copyAs is required and relative
	 * to stagingDirectory; replace defaults to false. */
	@Parameter
	private List<DeployCopyConfiguration> copies = new ArrayList<>();

	/** Composite updates in declaration order, using &lt;composites&gt;&lt;composite&gt;.
	 * Each outputDirectory is explicit and contained in stagingDirectory. Existing
	 * p2 parameters keep their defaults; keep is optional and failIfMissing defaults
	 * to false. Child strings are passed to p2 unchanged. */
	@Parameter
	private List<DeployCompositeConfiguration> composites = new ArrayList<>();

	/** Optional Git settings, including commitMessage. */
	@Parameter
	private DeployGitConfiguration git = new DeployGitConfiguration();

	/** Optional rsync remoteShell and per-direction argument lists. */
	@Parameter
	private DeployRsyncConfiguration rsync = new DeployRsyncConfiguration();

	@Parameter(defaultValue = "${project.basedir}", readonly = true)
	private File projectDirectory;

	@Parameter(defaultValue = "${project.build.directory}", readonly = true)
	private File buildDirectory;

	@Inject
	private CompositeRepositoryService compositeRepositoryService;

	@Override
	public void execute() throws MojoExecutionException {
		validateConfiguration();
		throw new MojoExecutionException("deploy execution is not implemented yet");
	}

	void validateConfiguration() throws MojoExecutionException {
		if (!"git".equals(transport) && !"rsync".equals(transport)) {
			throw new MojoExecutionException("transport must be 'git' or 'rsync'");
		}
		requireText(remote, "remote");
		try {
			Path staging = requireDirectoryPath(stagingDirectory, "stagingDirectory");
			Path project = requireDirectoryPath(projectDirectory, "projectDirectory");
			Path build = requireDirectoryPath(buildDirectory, "buildDirectory");
			Path canonicalStaging = resolveExistingPath(staging);
			Path canonicalProject = resolveExistingPath(project);
			Path canonicalBuild = resolveExistingPath(build);
			if (staging.getParent() == null || staging.equals(project) || project.startsWith(staging)
					|| build.startsWith(staging) || canonicalStaging.getParent() == null
					|| canonicalProject.startsWith(canonicalStaging)
					|| canonicalBuild.startsWith(canonicalStaging)) {
				throw new MojoExecutionException("stagingDirectory must not be a filesystem, project, or build root or their ancestor");
			}
			if ((staging.startsWith(project) && !staging.startsWith(build))
					|| (canonicalStaging.startsWith(canonicalProject) && !canonicalStaging.startsWith(canonicalBuild))
					|| Files.isSymbolicLink(staging)) {
				throw new MojoExecutionException("stagingDirectory inside the project must be under the build directory and must not be a symbolic link");
			}
			for (int i = 0; i < copies.size(); i++) {
				var copy = copies.get(i);
				if (copy == null) {
					throw new MojoExecutionException("copies.copy[" + i + "] must not be empty");
				}
				if (copy.getSourceDirectory() == null) {
					copy.setSourceDirectory(new File(buildDirectory, "repository"));
				}
				requireText(copy.getCopyAs(), "copies.copy[" + i + "].copyAs");
				Path copyAs = Path.of(copy.getCopyAs());
				Path destination = staging.resolve(copyAs).normalize();
				if (copyAs.isAbsolute() || destination.equals(staging) || !destination.startsWith(staging)
						|| !resolveExistingPath(destination).startsWith(canonicalStaging)
						|| resolveExistingPath(destination).equals(canonicalStaging)) {
					throw new MojoExecutionException("copies.copy[" + i + "].copyAs must be a child path within stagingDirectory");
				}
			}
			for (int i = 0; i < composites.size(); i++) {
				var composite = composites.get(i);
				if (composite == null || composite.getOutputDirectory() == null) {
					throw new MojoExecutionException("composites.composite[" + i + "].outputDirectory is required");
				}
				Path output = requireDirectoryPath(composite.getOutputDirectory(), "outputDirectory");
				if (!output.startsWith(staging) || !resolveExistingPath(output).startsWith(canonicalStaging)) {
					throw new MojoExecutionException("composites.composite[" + i + "].outputDirectory must be within stagingDirectory");
				}
				if (composite.getKeep() != null && composite.getKeep() <= 0) {
					throw new MojoExecutionException("composites.composite[" + i + "].keep must be positive");
				}
			}
		} catch (IOException | InvalidPathException e) {
			throw new MojoExecutionException("Invalid deploy staging or output path: " + e.getMessage(), e);
		}
	}

	private static void requireText(String value, String setting) throws MojoExecutionException {
		if (value == null || value.isBlank()) {
			throw new MojoExecutionException(setting + " must not be empty");
		}
	}

	private static Path requireDirectoryPath(File value, String setting) throws MojoExecutionException {
		if (value == null || value.toString().isBlank()) {
			throw new MojoExecutionException(setting + " is required");
		}
		return value.toPath().toAbsolutePath().normalize();
	}

	private static Path resolveExistingPath(Path path) throws IOException {
		Deque<Path> missing = new ArrayDeque<>();
		Path existing = path;
		while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
			missing.push(existing.getFileName());
			existing = existing.getParent();
			if (existing == null) {
				throw new IOException("Unable to resolve " + path);
			}
		}
		Path resolved = existing.toRealPath();
		while (!missing.isEmpty()) {
			resolved = resolved.resolve(missing.pop());
		}
		return resolved.normalize();
	}

	List<DeployCopyConfiguration> getCopies() {
		return copies;
	}

	List<DeployCompositeConfiguration> getComposites() {
		return composites;
	}

	String getTransport() {
		return transport;
	}

	String getRemote() {
		return remote;
	}

	String getBranch() {
		return branch;
	}

	File getStagingDirectory() {
		return stagingDirectory;
	}

	boolean isDryRun() {
		return dryRun;
	}

	DeployGitConfiguration getGit() {
		return git;
	}

	DeployRsyncConfiguration getRsync() {
		return rsync;
	}
}
