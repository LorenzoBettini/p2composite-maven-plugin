package io.github.lorenzobettini.p2utils.p2composite;

import java.io.IOException;
import java.net.URISyntaxException;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.eclipse.equinox.p2.core.IProvisioningAgent;
import org.eclipse.equinox.p2.core.ProvisionException;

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
}
