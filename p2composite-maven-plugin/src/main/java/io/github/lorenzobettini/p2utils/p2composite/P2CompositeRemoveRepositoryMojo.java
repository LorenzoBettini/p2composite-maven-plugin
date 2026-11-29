package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import org.apache.commons.io.FileUtils;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.eclipse.equinox.p2.core.ProvisionException;

/**
 * Goal which removes a child repository from a composite repository and deletes
 * its local directory.
 *
 * @author Lorenzo Bettini
 */
@Mojo(name = "remove-repository", defaultPhase = LifecyclePhase.PACKAGE)
public class P2CompositeRemoveRepositoryMojo extends AbstractP2CompositeMojo {

	/**
	 * Name of the repository as a child of the p2 composite repository.
	 */
	@Parameter(required = true)
	private String childName;

	/**
	 * Whether to fail if the local child directory does not exist.
	 */
	@Parameter(defaultValue = "false")
	private boolean failIfMissing;

	public void execute() throws MojoExecutionException {
		Path childDirectory = resolveChildDirectory();
		try {
			if (failIfMissing && !exists(childDirectory)) {
				throw new MojoExecutionException("Child directory does not exist: " + childDirectory);
			}
			compositeRepositoryApplication.addDestination(outputDirectory, name, atomic, compressed);
			compositeRepositoryApplication.removeChild(childName);
			compositeRepositoryApplication.run();
			if (exists(childDirectory)) {
				if (Files.isSymbolicLink(childDirectory)) {
					Files.delete(childDirectory);
				} else {
					FileUtils.deleteDirectory(childDirectory.toFile());
				}
			}
			if (show) {
				compositeRepositoryApplication.showResult();
			}
		} catch (ProvisionException | URISyntaxException | IOException e) {
			throw new MojoExecutionException("Error removing composite repository child " + childName, e);
		}
	}

	private Path resolveChildDirectory() throws MojoExecutionException {
		Path outputPath = outputDirectory.toPath().toAbsolutePath().normalize();
		Path childPath;
		try {
			childPath = outputPath.resolve(childName).normalize();
		} catch (InvalidPathException e) {
			throw new MojoExecutionException("Invalid child name: " + childName, e);
		}
		if (childPath.equals(outputPath) || !childPath.startsWith(outputPath)) {
			throw new MojoExecutionException("Child name must resolve to a directory under outputDirectory: " + childName);
		}
		try {
			Path realOutputPath = outputPath.toRealPath();
			Path existingAncestor = childPath.getParent();
			while (existingAncestor != null && !Files.exists(existingAncestor, LinkOption.NOFOLLOW_LINKS)) {
				existingAncestor = existingAncestor.getParent();
			}
			if (existingAncestor == null || !existingAncestor.toRealPath().startsWith(realOutputPath)) {
				throw new MojoExecutionException(
						"Child name must resolve to a directory under outputDirectory: " + childName);
			}
		} catch (IOException e) {
			throw new MojoExecutionException("Cannot resolve child directory for " + childName, e);
		}
		return childPath;
	}

	private boolean exists(Path path) throws IOException {
		if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
			return true;
		}
		if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
			return false;
		}
		throw new IOException("Cannot determine whether child directory exists: " + path);
	}
}
