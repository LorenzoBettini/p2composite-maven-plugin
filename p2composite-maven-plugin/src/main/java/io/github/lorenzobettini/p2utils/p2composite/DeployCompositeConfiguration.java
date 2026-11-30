package io.github.lorenzobettini.p2utils.p2composite;

/** One composite update. Child locations retain their p2 syntax and meaning. */
public class DeployCompositeConfiguration extends CompositeRepositoryConfiguration {
	private Integer keep;
	private boolean failIfMissing;

	/** Optional positive maximum number of registered children to retain, in p2 order.
	 * Physical cleanup does not check references from other composites; shared
	 * local children must be managed by the user. */
	public Integer getKeep() {
		return keep;
	}

	public void setKeep(Integer keep) {
		this.keep = keep;
	}

	/** Whether an absent local child requested for physical removal is an error. */
	public boolean isFailIfMissing() {
		return failIfMissing;
	}

	public void setFailIfMissing(boolean failIfMissing) {
		this.failIfMissing = failIfMissing;
	}
}
