package io.github.lorenzobettini.p2utils.p2composite;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.apache.maven.plugin.logging.Log;

/** Rsync transport. Rsync interprets the remote and its configured remote shell. */
final class RsyncDeployTransport implements DeployTransport {
	private static final int OUTPUT_TAIL_LINES = 20;
	private static final int OUTPUT_TAIL_LINE_LENGTH = 256;

	@FunctionalInterface
	interface ProcessLauncher {
		Process start(List<String> command) throws IOException;
	}

	private final String remote;
	private final Path staging;
	private final DeployRsyncConfiguration configuration;
	private final Log log;
	private final ProcessLauncher processLauncher;

	RsyncDeployTransport(String remote, Path staging, DeployRsyncConfiguration configuration, Log log) {
		this(remote, staging, configuration, log,
				command -> new ProcessBuilder(command).redirectErrorStream(true).start());
	}

	RsyncDeployTransport(String remote, Path staging, DeployRsyncConfiguration configuration, Log log,
			ProcessLauncher processLauncher) {
		this.remote = remote;
		this.staging = staging;
		this.configuration = configuration;
		this.log = log;
		this.processLauncher = processLauncher;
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
			process = processLauncher.start(command);
		} catch (IOException e) {
			throw new IOException("Unable to start rsync " + action + ": "
					+ e.getMessage().replace(remote, "[remote]"), e);
		}
		var outputTail = new ArrayDeque<String>(OUTPUT_TAIL_LINES);
		try (var reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				String safeLine = line.replace(remote, "[remote]");
				if (!safeLine.isBlank()) {
					log.info("rsync " + action + ": " + safeLine);
					if (outputTail.size() == OUTPUT_TAIL_LINES) {
						outputTail.removeFirst();
					}
					outputTail.addLast(safeLine.length() > OUTPUT_TAIL_LINE_LENGTH
							? safeLine.substring(0, OUTPUT_TAIL_LINE_LENGTH) + "..." : safeLine);
				}
			}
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
					+ (outputTail.isEmpty() ? "" : ": " + String.join(" | ", outputTail)));
		}
	}
}
