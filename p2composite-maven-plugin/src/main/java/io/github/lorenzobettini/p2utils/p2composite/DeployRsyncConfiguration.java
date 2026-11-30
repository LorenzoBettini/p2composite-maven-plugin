package io.github.lorenzobettini.p2utils.p2composite;

import java.util.List;

/** Optional rsync command options. Explicit argument lists replace the defaults. */
public class DeployRsyncConfiguration {
	private String remoteShell;
	private List<String> downloadArguments = List.of("-av");
	private List<String> uploadArguments = List.of("-av", "--delete");

	public String getRemoteShell() {
		return remoteShell;
	}

	public void setRemoteShell(String remoteShell) {
		this.remoteShell = remoteShell;
	}

	public List<String> getDownloadArguments() {
		return downloadArguments;
	}

	public void setDownloadArguments(List<String> downloadArguments) {
		this.downloadArguments = downloadArguments;
	}

	public List<String> getUploadArguments() {
		return uploadArguments;
	}

	public void setUploadArguments(List<String> uploadArguments) {
		this.uploadArguments = uploadArguments;
	}
}
