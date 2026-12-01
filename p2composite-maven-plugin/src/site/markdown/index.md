# p2composite Maven Plugin

An Eclipse p2 composite repository gives Eclipse users one update-site URL for several child repositories. The composite stores links to those repositories, which can live alongside it or at separate URLs.

Use this plugin to create and maintain composites, copy repositories built by Tycho, or publish a staged update site through Git or rsync. You need Java 21 and Maven 3.9.9 or later.

[Get started](getting-started.html) to install the plugin and create your first composite. To publish an update site, follow the [Git walkthrough](deploy-git.html) or the [rsync walkthrough](deploy-rsync.html).

## Goal reference

- [run](run-mojo.html) creates a composite or updates its child references.
- [add-repository](add-repository-mojo.html) copies a local repository and registers it as a child.
- [remove-repository](remove-repository-mojo.html) unregisters a child and deletes its local directory.
- [copy-repository](copy-repository-mojo.html) copies a repository to a named destination.
- [deploy](deploy-mojo.html) fetches, updates, and publishes a staged site.

The [generated plugin reference](plugin-info.html) lists the available goals. Each goal page documents its parameters, defaults, and Maven user properties.
