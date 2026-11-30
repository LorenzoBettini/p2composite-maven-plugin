package io.github.lorenzobettini.p2utils.p2composite;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.maven.plugin.logging.Log;

/** Rsync transport. Rsync interprets the remote and its configured remote shell. */
final class RsyncDeployTransport implements DeployTransport {
	private final String remote;
	private final Path staging;
	private final DeployRsyncConfiguration configuration;
	private final Log log;

	RsyncDeployTransport(String remote, Path staging, DeployRsyncConfiguration configuration, Log log) {
		this.remote = remote;
		this.staging = staging;
		this.configuration = configuration;
		this.log = log;
	}

	@Override
	public void fetch() throws IOException {
		LocalDeployTransport.clearStaging(staging);
		run("download", downloadCommand());
	}

	@Override
	public void publish() throws IOException {
		log.info("Publishing staged site with rsync");
		run("upload", uploadCommand());
	}

	List<String> downloadCommand() {
		return command(configuration.getDownloadArguments(), withTrailingSlash(remote), withTrailingSlash(staging.toString()));
	}

	List<String> uploadCommand() {
		return command(configuration.getUploadArguments(), withTrailingSlash(staging.toString()), withTrailingSlash(remote));
	}

	private List<String> command(List<String> arguments, String source, String destination) {
		var command = new ArrayList<String>();
		command.add("rsync");
		command.addAll(arguments);
		if (configuration.getRemoteShell() != null && !configuration.getRemoteShell().isBlank()) {
			command.add("-e");
			command.add(configuration.getRemoteShell());
		}
		command.add(source);
		command.add(destination);
		return command;
	}

	private static String withTrailingSlash(String directory) {
		return directory.endsWith("/") ? directory : directory + "/";
	}

	private void run(String action, List<String> command) throws IOException {
		Process process;
		try {
			process = new ProcessBuilder(command).redirectErrorStream(true).start();
		} catch (IOException e) {
			throw new IOException("Unable to start rsync " + action + ": " + e.getMessage(), e);
		}
		String output;
		try (var stream = process.getInputStream()) {
			output = new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace(remote, "[remote]").trim();
		}
		int status;
		try {
			status = process.waitFor();
		} catch (InterruptedException e) {
			process.destroyForcibly();
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted during rsync " + action, e);
		}
		if (status != 0) {
			throw new IOException("rsync " + action + " failed (exit " + status + ")"
					+ (output.isEmpty() ? "" : ": " + output));
		}
		if (!output.isEmpty()) {
			log.info("rsync " + action + ": " + output);
		}
	}
}
