package io.github.lorenzobettini.p2utils.p2composite;

/** Optional Git publication settings. */
public class DeployGitConfiguration {
	private String commitMessage = "Update p2 composite site";
	private int depth = 1;

	public String getCommitMessage() {
		return commitMessage;
	}

	public void setCommitMessage(String commitMessage) {
		this.commitMessage = commitMessage;
	}

	public int getDepth() {
		return depth;
	}

	public void setDepth(int depth) {
		this.depth = depth;
	}
}
