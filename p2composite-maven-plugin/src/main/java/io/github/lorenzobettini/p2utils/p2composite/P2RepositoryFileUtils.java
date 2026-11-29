/**
 * 
 */
package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;
import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Utility class for p2 repository file operations.
 * 
 * @author Lorenzo Bettini
 *
 */
public class P2RepositoryFileUtils {

	private final static Logger LOGGER = LoggerFactory.getLogger(P2RepositoryFileUtils.class);

	private P2RepositoryFileUtils() {
		// just static methods
	}

	/**
	 * Merge the contents of the sourceDirectory into a named directory under
	 * outputDirectory.
	 * 
	 * @param sourceDirectory
	 * @param outputDirectory
	 * @param copyAs relative destination path under outputDirectory
	 * @throws IOException 
	 */
	public static void copyDirectoryContentsAs(File sourceDirectory, File outputDirectory, String copyAs) throws IOException {
		copyDirectoryContentsAs(sourceDirectory, outputDirectory, copyAs, false);
	}

	/**
	 * Copy the contents of the sourceDirectory into a named directory under
	 * outputDirectory. When replacing, the existing destination is deleted
	 * before the copy starts.
	 *
	 * @param sourceDirectory directory to copy
	 * @param outputDirectory root under which the destination is created
	 * @param copyAs relative destination path under outputDirectory
	 * @param replace whether to replace, rather than merge with, the destination
	 * @throws IOException if a path is unsafe or copying/deletion fails
	 */
	public static void copyDirectoryContentsAs(File sourceDirectory, File outputDirectory, String copyAs, boolean replace) throws IOException {
		Path sourcePath = requireSourceDirectory(sourceDirectory);
		Path outputPath = requireOutputDirectory(outputDirectory);
		Path relativeDestination = relativeDestination(copyAs);
		Path destination = outputPath.resolve(relativeDestination).normalize();
		Path canonicalOutput = outputPath.toFile().getCanonicalFile().toPath();
		Path canonicalDestination = destination.toFile().getCanonicalFile().toPath();

		if (!destination.startsWith(outputPath) || destination.equals(outputPath)
				|| !canonicalDestination.startsWith(canonicalOutput) || canonicalDestination.equals(canonicalOutput)) {
			throw new IOException("Copy destination must be a child of the output directory: " + copyAs);
		}

		Path canonicalSource = sourcePath.toRealPath();
		if (canonicalSource.startsWith(canonicalDestination) || canonicalDestination.startsWith(canonicalSource)) {
			throw new IOException("Copy source and destination must not overlap: " + sourceDirectory + " and " + destination);
		}

		LOGGER.info("Copying contents of " + sourceDirectory);
		LOGGER.info("Destination: " + destination);
		if (replace && Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) {
			deletePath(destination);
		}
		FileUtils.copyDirectory(sourcePath.toFile(), destination.toFile());
		LOGGER.info("Done");
	}

	private static Path requireSourceDirectory(File sourceDirectory) throws IOException {
		if (sourceDirectory == null) {
			throw new IOException("Copy source directory must be specified");
		}
		Path sourcePath = sourceDirectory.toPath().toAbsolutePath().normalize();
		if (!Files.isDirectory(sourcePath)) {
			throw new IOException("Copy source directory does not exist or is not a directory: " + sourceDirectory);
		}
		return sourcePath;
	}

	private static Path requireOutputDirectory(File outputDirectory) throws IOException {
		if (outputDirectory == null) {
			throw new IOException("Copy output directory must be specified");
		}
		return outputDirectory.toPath().toAbsolutePath().normalize();
	}

	private static Path relativeDestination(String copyAs) throws IOException {
		if (copyAs == null || copyAs.isBlank()) {
			throw new IOException("Copy destination path must be specified");
		}
		try {
			Path destination = Path.of(copyAs);
			if (destination.isAbsolute()) {
				throw new IOException("Copy destination must be relative to the output directory: " + copyAs);
			}
			return destination;
		} catch (InvalidPathException e) {
			throw new IOException("Invalid copy destination path: " + copyAs, e);
		}
	}

	private static void deletePath(Path path) throws IOException {
		if (Files.isSymbolicLink(path) || !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
			Files.delete(path);
		} else {
			FileUtils.deleteDirectory(path.toFile());
		}
	}

	/**
	 * Delete a directory without following a symbolic link at its path.
	 *
	 * @param directory directory to delete
	 * @throws IOException if deletion fails
	 */
	public static void deleteDirectory(Path directory) throws IOException {
		if (Files.isSymbolicLink(directory)) {
			Files.delete(directory);
		} else {
			FileUtils.deleteDirectory(directory.toFile());
		}
	}
}
