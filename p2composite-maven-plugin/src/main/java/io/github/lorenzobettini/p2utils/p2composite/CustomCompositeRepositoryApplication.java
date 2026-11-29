package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.URIUtil;
import org.eclipse.equinox.p2.core.IProvisioningAgent;
import org.eclipse.equinox.p2.core.ProvisionException;
import org.eclipse.equinox.p2.internal.repository.tools.CompositeRepositoryApplication;
import org.eclipse.equinox.p2.internal.repository.tools.RepositoryDescriptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Custom {@link CompositeRepositoryApplication} to be injected in a mojo, with
 * some easier to use methods.
 * 
 * It must NOT be a {@link Singleton} because {@link CompositeRepositoryApplication}
 * resets the lists of children to add/remove to null so using the same instance again
 * would lead to a {@link NullPointerException}.
 * 
 * @author Lorenzo Bettini
 *
 */
@Named
public class CustomCompositeRepositoryApplication extends CompositeRepositoryApplication {

	private static final String P2_INDEX_CONTENTS = """
			version=1
			metadata.repository.factory.order=compositeContent.xml,\\!
			artifact.repository.factory.order=compositeArtifacts.xml,\\!""";

	private File outputDirectory;
	private String name;

	private final Logger logger = LoggerFactory.getLogger(CustomCompositeRepositoryApplication.class);

	@Inject
	public CustomCompositeRepositoryApplication(IProvisioningAgent agent) {
		super(agent);
	}

	public void addDestination(File outputDirectory, String name, boolean atomic, boolean compressed) {
		this.outputDirectory = outputDirectory;
		this.name = name;
		logger.info("Destination: " + outputDirectory);
		var destination = new RepositoryDescriptor();
		destination.setLocation(outputDirectory.toURI());
		destination.setAtomic("" + atomic);
		destination.setCompressed(compressed);
		destination.setName(name);
		addDestination(destination);
	}

	public void addChild(String child) throws URISyntaxException {
		logger.info("Adding " + child);
		super.addChild(fromStringToRepositoryDescriptor(child));
	}

	public void removeChild(String child) throws URISyntaxException {
		logger.info("Removing " + child);
		super.removeChild(fromStringToRepositoryDescriptor(child));
	}

	public void run() throws ProvisionException, IOException {
		super.run(new NullProgressMonitor());
		logger.info("Generating p2.index");
		Files.writeString(new File(outputDirectory, "p2.index").toPath(),
				P2_INDEX_CONTENTS);
		logger.info("Done");
	}

	public void showResult() throws IOException {
		logger.info("Composite repository: {}", name);
		logger.info("Output directory: {}", outputDirectory);
		var children = extractChildLocations(readCompositeArtifacts(outputDirectory));
		if (children.isEmpty()) {
			logger.info("Children: (none)");
		} else {
			logger.info("Children:");
			for (String child : children) {
				logger.info("  {}", child);
			}
		}
	}

	static String readCompositeArtifacts(File repositoryDirectory) throws IOException {
		var xmlFile = new File(repositoryDirectory, "compositeArtifacts.xml");
		if (xmlFile.isFile()) {
			return Files.readString(xmlFile.toPath());
		}

		var jarFile = new File(repositoryDirectory, "compositeArtifacts.jar");
		try (var jar = new JarFile(jarFile)) {
			var entries = jar.entries();
			while (entries.hasMoreElements()) {
				var entry = entries.nextElement();
				if (entry.getName().endsWith("compositeArtifacts.xml")) {
					try (var input = jar.getInputStream(entry)) {
						return new String(input.readAllBytes());
					}
				}
			}
		}
		throw new IOException("Composite artifact metadata not found in " + repositoryDirectory);
	}

	static List<String> extractChildLocations(String compositeArtifactsContents) {
		var result = new ArrayList<String>();
		var matcher = Pattern.compile("<child\\s+location=['\"]([^'\"]+)['\"]\\s*/>")
				.matcher(compositeArtifactsContents);
		while (matcher.find()) {
			result.add(matcher.group(1));
		}
		return List.copyOf(result);
	}

	private RepositoryDescriptor fromStringToRepositoryDescriptor(String child) throws URISyntaxException {
		var childRepo = new RepositoryDescriptor();
		childRepo.setLocation(URIUtil.fromString(child));
		return childRepo;
	}

}
