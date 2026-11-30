package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.equinox.p2.core.IProvisioningAgent;
import org.eclipse.equinox.p2.core.ProvisionException;
import org.eclipse.equinox.p2.repository.ICompositeRepository;
import org.eclipse.equinox.p2.repository.artifact.IArtifactRepositoryManager;

/**
 * Executes composite repository operations using a fresh p2 application for
 * every run.
 */
@Named
@Singleton
public class CompositeRepositoryService {
	private final IProvisioningAgent agent;

	@Inject
	public CompositeRepositoryService(IProvisioningAgent agent) {
		this.agent = agent;
	}

	public CustomCompositeRepositoryApplication run(CompositeRepositoryConfiguration configuration)
			throws ProvisionException, URISyntaxException, IOException {
		var application = newApplication();
		application.addDestination(configuration.getOutputDirectory(), configuration.getName(),
				configuration.isAtomic(), configuration.isCompressed());
		for (String child : configuration.getChildrenToAdd()) {
			application.addChild(child);
		}
		for (String child : configuration.getChildrenToRemove()) {
			application.removeChild(child);
		}
		application.run();
		return application;
	}

	public CustomCompositeRepositoryApplication newApplication() {
		return new CustomCompositeRepositoryApplication(agent);
	}

	/** Children in the order maintained by p2, including unresolvable children. */
	public List<URI> registeredChildren(File directory) throws ProvisionException, IOException {
		var manager = (IArtifactRepositoryManager) agent.getService(IArtifactRepositoryManager.SERVICE_NAME);
		if (manager == null) {
			throw new IOException("p2 artifact repository manager is unavailable");
		}
		var repository = manager.loadRepository(directory.toURI(), new NullProgressMonitor());
		if (!(repository instanceof ICompositeRepository<?> composite)) {
			throw new IOException("Not a p2 composite repository: " + directory);
		}
		return List.copyOf(composite.getChildren());
	}
}
