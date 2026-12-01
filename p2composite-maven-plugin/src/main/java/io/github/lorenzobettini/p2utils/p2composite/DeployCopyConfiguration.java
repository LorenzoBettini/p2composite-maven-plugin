package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;

/** One repository copy into the deployment staging directory. */
public class DeployCopyConfiguration {
	private File sourceDirectory;
	private String copyAs;
	private boolean replace;

	public File getSourceDirectory() {
		return sourceDirectory;
	}

	public void setSourceDirectory(File sourceDirectory) {
		this.sourceDirectory = sourceDirectory;
	}

	public String getCopyAs() {
		return copyAs;
	}

	public void setCopyAs(String copyAs) {
		this.copyAs = copyAs;
	}

	public boolean isReplace() {
		return replace;
	}

	public void setReplace(boolean replace) {
		this.replace = replace;
	}
}
