/**
 * 
 */
package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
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
	 * Copy the contents of the sourceDirectory into outputDirectory
	 * as a new directory with name copyAs.
	 * 
	 * @param sourceDirectory
	 * @param outputDirectory
	 * @param copyAs
	 * @throws IOException 
	 */
	public static void copyDirectoryContentsAs(File sourceDirectory, File outputDirectory, String copyAs) throws IOException {
		File destination = new File(outputDirectory, copyAs);
		LOGGER.info("Copying contents of " + sourceDirectory);
		LOGGER.info("Destination: " + destination);
		FileUtils.copyDirectory(sourceDirectory, destination);
		LOGGER.info("Done");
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
