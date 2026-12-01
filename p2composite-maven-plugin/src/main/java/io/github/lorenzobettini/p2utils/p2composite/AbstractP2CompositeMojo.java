/**
 * 
 */
package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;

import javax.inject.Inject;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.Parameter;

/**
 * Abstract base class for mojos dealing with p2 composite repositories.
 * 
 * @author Lorenzo Bettini
 *
 */
public abstract class AbstractP2CompositeMojo extends AbstractMojo {

	/**
	 * Location of the generated composite repository.
	 */
	@Parameter(defaultValue = "${project.build.directory}/compositerepo", property = "outputDir", required = true)
	protected File outputDirectory;

	/**
	 * Name for the composite repository.
	 */
	@Parameter(defaultValue = "Composite Artifact Repository")
	protected String name;

	/**
	 * Whether to compress the composite content/artifact xml into a jar.
	 * Maven user property {@code p2composite.compressed}.
	 */
	@Parameter(defaultValue = "false", property = "p2composite.compressed")
	protected boolean compressed;

	/**
	 * Whether the composite repository will fail to load if any of its children
	 * fail to load.
	 * Maven user property {@code p2composite.atomic}.
	 */
	@Parameter(defaultValue = "false", property = "p2composite.atomic")
	protected boolean atomic;

	/**
	 * Whether to log the resulting composite repository metadata and children.
	 */
	@Parameter(defaultValue = "false", property = "show")
	protected boolean show;

	@Inject
	protected CompositeRepositoryService compositeRepositoryService;

	protected CompositeRepositoryConfiguration compositeConfiguration() {
		var configuration = new CompositeRepositoryConfiguration();
		configuration.setOutputDirectory(outputDirectory);
		configuration.setName(name);
		configuration.setAtomic(atomic);
		configuration.setCompressed(compressed);
		configuration.setShow(show);
		return configuration;
	}

}
