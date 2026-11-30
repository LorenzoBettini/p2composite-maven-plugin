package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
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
import org.eclipse.core.runtime.URIUtil;
import org.eclipse.equinox.p2.core.ProvisionException;

/**
 * Retrieve an existing site, stage copies and ordered p2 composite updates, then
 * publish through Git, rsync, or a local directory. Configure composites from
 * most specific to root; each optional keep value retains the last N children
 * in p2 registration order. Deployment removes obsolete local subtrees within
 * staging, including descendants referenced outside a composite directory.
 * This physical cleanup does not scan other composites for shared references;
 * users must manage shared child directories. A dry run changes staging only.
 * The local transport is intended for offline testing with an existing directory.
 */
@Mojo(name = "deploy", defaultPhase = LifecyclePhase.DEPLOY)
public class P2DeployMojo extends AbstractMojo {
	/** Transport to use: local, git, or rsync. */
	@Parameter(required = true)
	private String transport;

	/** Local directory, Git repository, or rsync remote. */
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

	/** Optional rsync remoteShell and per-direction argument lists. Download
	 * defaults to -av; upload defaults to -av --delete. Custom lists replace the
	 * defaults. Selective downloads paired with unrestricted --delete can remove
	 * remote files absent from staging, even without retention. */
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
		try {
			Path staging = stagingDirectory.toPath().toAbsolutePath().normalize();
			Path localRemote = "local".equals(transport) ? Path.of(remote).toAbsolutePath().normalize() : null;
			LocalDeployTransport local = localRemote == null ? null : new LocalDeployTransport(localRemote, staging);
			GitDeployTransport gitTransport = "git".equals(transport)
					? new GitDeployTransport(remote, branch, staging, getLog()) : null;
			RsyncDeployTransport rsyncTransport = "rsync".equals(transport)
					? new RsyncDeployTransport(remote, staging, rsync, getLog()) : null;
			for (var copy : copies) {
				Path source = copy.getSourceDirectory().toPath().toAbsolutePath().normalize();
				if ((local != null && local.overlapsStaging(source))
						|| ((gitTransport != null || rsyncTransport != null) && (resolveExistingPath(source).startsWith(resolveExistingPath(staging))
								|| resolveExistingPath(staging).startsWith(resolveExistingPath(source))))) {
					throw new MojoExecutionException("Copy source must not overlap stagingDirectory: " + source);
				}
			}
			getLog().info("Fetching existing " + transport + " site into " + staging);
			if (local != null) {
				local.fetch();
			} else if (gitTransport != null) {
				gitTransport.fetch();
			} else {
				rsyncTransport.fetch();
			}
			for (var copy : copies) {
				validateConfiguration();
				getLog().info("Copying " + copy.getSourceDirectory() + " to " + copy.getCopyAs()
						+ (copy.isReplace() ? " (replace)" : " (merge)"));
				P2RepositoryFileUtils.copyDirectoryContentsAs(copy.getSourceDirectory(), staging.toFile(),
						copy.getCopyAs(), copy.isReplace());
			}
			var cleanup = new DeployPhysicalCleanup(staging, compositeRepositoryService);
			for (var composite : composites) {
				validateConfiguration();
				getLog().info("Updating composite " + composite.getOutputDirectory()
						+ " (add " + composite.getChildrenToAdd() + ", remove " + composite.getChildrenToRemove() + ")");
				var application = compositeRepositoryService.run(composite);
				Path output = composite.getOutputDirectory().toPath().toAbsolutePath().normalize();
				var children = composite.getKeep() != null || !composite.getChildrenToRemove().isEmpty()
						? compositeRepositoryService.registeredChildren(composite.getOutputDirectory()) : List.<URI>of();
				for (String child : composite.getChildrenToRemove()) {
					URI location = URIUtil.makeAbsolute(URIUtil.fromString(child), output.toUri());
					if (!children.contains(location)) {
						cleanup.record(location, composite.isFailIfMissing());
					}
				}
				if (composite.getKeep() != null) {
					int excess = children.size() - composite.getKeep();
					if (excess > 0) {
						var obsolete = List.copyOf(children.subList(0, excess));
						getLog().info("Retaining last " + composite.getKeep() + " registered children in " + output
								+ "; removing " + obsolete);
						var removal = new CompositeRepositoryConfiguration();
						removal.setOutputDirectory(composite.getOutputDirectory());
						removal.setName(composite.getName());
						removal.setAtomic(composite.isAtomic());
						removal.setCompressed(composite.isCompressed());
						removal.setChildrenToRemove(obsolete.stream().map(child -> removalLocation(output, child)).toList());
						compositeRepositoryService.run(removal);
						for (var child : obsolete) {
							cleanup.record(child, composite.isFailIfMissing());
						}
					}
				}
				if (composite.isShow()) {
					application.showResult();
				}
			}
			var deletions = cleanup.plan();
			for (Path deletion : deletions) {
				getLog().info("Deleting obsolete local child " + deletion);
			}
			cleanup.delete(deletions);
			if (dryRun) {
				getLog().info("Dry run: staged site at " + staging + "; publication skipped");
			} else if (gitTransport != null) {
				gitTransport.publish(git.getCommitMessage());
			} else if (rsyncTransport != null) {
				getLog().info("Publishing staged site with rsync");
				rsyncTransport.publish();
			} else if (local.isUnchanged()) {
				getLog().info("Local site is unchanged; publication skipped");
			} else {
				getLog().info("Publishing staged site to local directory " + localRemote);
				local.publish();
			}
		} catch (IOException | URISyntaxException | ProvisionException | InvalidPathException e) {
			throw new MojoExecutionException("Error deploying p2 site: " + e.getMessage(), e);
		}
	}

	private static String removalLocation(Path composite, URI child) {
		if ("file".equalsIgnoreCase(child.getScheme()) && child.getAuthority() == null) {
			return composite.relativize(Path.of(child)).toString().replace(File.separatorChar, '/');
		}
		return child.toString();
	}

	void validateConfiguration() throws MojoExecutionException {
		if (!"git".equals(transport) && !"rsync".equals(transport) && !"local".equals(transport)) {
			throw new MojoExecutionException("transport must be 'local', 'git', or 'rsync'");
		}
		requireText(remote, "remote");
		if ("git".equals(transport)) {
			requireText(git == null ? null : git.getCommitMessage(), "git.commitMessage");
		}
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
