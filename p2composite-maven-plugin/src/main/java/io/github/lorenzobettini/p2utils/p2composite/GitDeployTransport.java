package io.github.lorenzobettini.p2utils.p2composite;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.maven.plugin.logging.Log;

/** Fresh-clone Git transport. Git interprets the remote and obtains credentials itself. */
final class GitDeployTransport implements DeployTransport {
	private final String remote;
	private final String branch;
	private final Path staging;
	private final String commitMessage;
	private final int depth;
	private final Log log;
	private final Map<String, String> environment;

	GitDeployTransport(String remote, String branch, Path staging, String commitMessage, int depth, Log log) {
		this(remote, branch, staging, commitMessage, depth, log, Map.of());
	}

	// The environment override lets offline tests supply a Git identity without changing user configuration.
	GitDeployTransport(String remote, String branch, Path staging, String commitMessage, int depth, Log log, Map<String, String> environment) {
		this.remote = remote;
		this.branch = branch;
		this.staging = staging;
		this.commitMessage = commitMessage;
		this.depth = depth;
		this.log = log;
		this.environment = environment;
	}

	@Override
	public void fetch() throws IOException {
		LocalDeployTransport.clearStaging(staging);
		var command = new ArrayList<>(List.of("git", "clone"));
		if (depth > 0) {
			command.add("--depth=" + depth);
			command.add("--no-single-branch");
		}
		command.add("--");
		command.add(remote);
		command.add(staging.toString());
		run("clone", command);
		if (branch != null && !branch.isBlank()) {
			int head = run("inspect HEAD", List.of("git", "-C", staging.toString(), "rev-parse", "-q", "--verify", "HEAD"), 0, 1);
			if (head == 0) {
				run("select branch", List.of("git", "-C", staging.toString(), "switch", branch));
			} else {
				String remoteBranches = output("inspect remote branches", List.of("git", "-C", staging.toString(),
						"for-each-ref", "--format=%(refname)", "refs/remotes/origin"));
				if (!remoteBranches.isBlank()) {
					run("select branch", List.of("git", "-C", staging.toString(), "switch", branch));
				} else {
					run("create initial branch", List.of("git", "-C", staging.toString(), "switch", "-c", branch));
				}
			}
		}
	}

	@Override
	public void publish() throws IOException {
		run("add", List.of("git", "-C", staging.toString(), "add", "-A"));
		int diff = run("diff", List.of("git", "-C", staging.toString(), "diff", "--cached", "--quiet", "--exit-code"), 0, 1);
		if (diff == 0) {
			log.info("Git site is unchanged; commit and push skipped");
			return;
		}
		String pushBranch = branch;
		if (pushBranch == null || pushBranch.isBlank()) {
			pushBranch = output("current branch", List.of("git", "-C", staging.toString(), "symbolic-ref", "--quiet", "--short", "HEAD")).trim();
		}
		run("commit", List.of("git", "-C", staging.toString(), "commit", "-m", commitMessage));
		run("push", List.of("git", "-C", staging.toString(), "push", "origin", "HEAD:refs/heads/" + pushBranch));
	}

	private void run(String action, List<String> command) throws IOException {
		run(action, command, 0);
	}

	private String output(String action, List<String> command) throws IOException {
		return execute(action, command, 0).output();
	}

	private int run(String action, List<String> command, int... allowed) throws IOException {
		return execute(action, command, allowed).exitCode();
	}

	private Result execute(String action, List<String> command, int... allowed) throws IOException {
		var builder = new ProcessBuilder(command).redirectErrorStream(true);
		builder.environment().putAll(environment);
		Process process;
		try {
			process = builder.start();
		} catch (IOException e) {
			throw new IOException("Unable to start git " + action + ": " + e.getMessage(), e);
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
			throw new IOException("Interrupted during git " + action, e);
		}
		for (int expected : allowed) {
			if (status == expected) {
				if (!output.isEmpty() && !"diff".equals(action)) {
					log.info("git " + action + ": " + output);
				}
				return new Result(status, output);
			}
		}
		throw new IOException("git " + action + " failed (exit " + status + ")" + (output.isEmpty() ? "" : ": " + output));
	}

	private record Result(int exitCode, String output) {
	}
}
