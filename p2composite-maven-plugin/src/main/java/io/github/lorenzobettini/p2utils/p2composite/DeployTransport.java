package io.github.lorenzobettini.p2utils.p2composite;

import java.io.IOException;

/** Retrieves an existing site into staging and publishes the staged result. */
interface DeployTransport {
	void fetch() throws IOException;

	void publish() throws IOException;
}
