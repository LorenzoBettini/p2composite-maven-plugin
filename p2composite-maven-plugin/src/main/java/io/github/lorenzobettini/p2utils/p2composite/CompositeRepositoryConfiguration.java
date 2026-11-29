package io.github.lorenzobettini.p2utils.p2composite;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Configuration for one composite repository operation.
 */
public class CompositeRepositoryConfiguration {
	private File outputDirectory;
	private String name = "Composite Artifact Repository";
	private boolean atomic;
	private boolean compressed;
	private boolean show;
	private List<String> childrenToAdd = new ArrayList<>();
	private List<String> childrenToRemove = new ArrayList<>();

	public File getOutputDirectory() {
		return outputDirectory;
	}

	public void setOutputDirectory(File outputDirectory) {
		this.outputDirectory = outputDirectory;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public boolean isAtomic() {
		return atomic;
	}

	public void setAtomic(boolean atomic) {
		this.atomic = atomic;
	}

	public boolean isCompressed() {
		return compressed;
	}

	public void setCompressed(boolean compressed) {
		this.compressed = compressed;
	}

	public boolean isShow() {
		return show;
	}

	public void setShow(boolean show) {
		this.show = show;
	}

	public List<String> getChildrenToAdd() {
		return childrenToAdd;
	}

	public void setChildrenToAdd(List<String> childrenToAdd) {
		this.childrenToAdd = childrenToAdd;
	}

	public List<String> getChildrenToRemove() {
		return childrenToRemove;
	}

	public void setChildrenToRemove(List<String> childrenToRemove) {
		this.childrenToRemove = childrenToRemove;
	}
}
