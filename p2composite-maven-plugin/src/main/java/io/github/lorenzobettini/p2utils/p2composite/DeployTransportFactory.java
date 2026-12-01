package io.github.lorenzobettini.p2utils.p2composite;

import java.io.IOException;
import java.nio.file.Path;

import org.apache.maven.plugin.logging.Log;

/** Selects the configured transport once for a deployment. */
final class DeployTransportFactory {
	private DeployTransportFactory() {
	}

	static DeployTransport create(String type, String remote, String branch, Path staging,
			DeployGitConfiguration git, DeployRsyncConfiguration rsync, Log log) throws IOException {
		return switch (type) {
		case "local" -> new LocalDeployTransport(Path.of(remote).toAbsolutePath().normalize(), staging, log);
		case "git" -> new GitDeployTransport(remote, branch, staging, git.getCommitMessage(), git.getDepth(), log);
		case "rsync" -> new RsyncDeployTransport(remote, staging, rsync, log);
		default -> throw new IllegalArgumentException("Unsupported deploy transport: " + type);
		};
	}
}
