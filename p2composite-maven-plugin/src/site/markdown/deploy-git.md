# Deploying with Git

Use [deploy](deploy-mojo.html) to publish a Tycho-built repository to a Git-backed update site. Install Git on the build machine and configure access to the remote through Git's usual SSH or HTTPS configuration.

Replace `PLUGIN_VERSION` with the latest published version. [Choosing a plugin version](getting-started.html#install-the-plugin)

## Configure a Git deployment

In the [plugin declaration](getting-started.html), replace the example execution with this one. It copies the repository built by Tycho and registers it in the site's root composite. For another version, update the release path in both the copy and the child entry.

```xml
<execution>
  <id>deploy-p2-git</id>
  <phase>deploy</phase>
  <goals>
    <goal>deploy</goal>
  </goals>
  <configuration>
    <transport>git</transport>
    <remote>ssh://git@example.org/updates.git</remote>
    <branch>main</branch>
    <dryRun>true</dryRun>
    <copies>
      <copy>
        <sourceDirectory>${project.build.directory}/repository</sourceDirectory>
        <copyAs>releases/1.2.0</copyAs>
      </copy>
    </copies>
    <composites>
      <composite>
        <outputDirectory>${project.build.directory}/p2-staging</outputDirectory>
        <name>Example update site</name>
        <childrenToAdd>
          <childToAdd>releases/1.2.0</childToAdd>
        </childrenToAdd>
      </composite>
    </composites>
  </configuration>
</execution>
```

Set `<remote>` to your Git URL and `<branch>` to an existing branch. For an empty remote, the branch can name the initial branch. Omit `<branch>` to use the remote's default branch.

Run this command from the repository module to build and preview the deployment.

```shell
mvn package \
  io.github.lorenzobettini.p2utils:p2composite-maven-plugin:PLUGIN_VERSION:deploy@deploy-p2-git
```

The dry run clones the remote and applies the changes to `target/p2-staging`. Inspect the staged tree and logs, then set `<dryRun>false</dryRun>` and rerun to publish.

Configure a Git author and committer identity for publication. The plugin makes a fresh shallow clone with depth `1` by default. Set `<depth>0</depth>` inside an optional `<git>` block to fetch full history. For local Git testing, use a `file://` URL to have Git honor the depth. When content changes, the plugin commits the staged additions and deletions and pushes without forcing. Set `<commitMessage>` inside `<git>` to customize the commit message.

For a hierarchy with major and minor release lines and a stable `latest/` URL, use the [versioned update site example](versioned-update-sites.html). Copy `<transport>`, `<remote>`, `<branch>` if needed, and `<dryRun>` into that execution's `<configuration>`, along with any custom `<git>` settings.
