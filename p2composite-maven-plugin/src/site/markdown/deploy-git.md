# Deploying with Git

Use [deploy](deploy-mojo.html) to publish a Tycho-built repository to a Git-backed update site. The goal clears its staging directory, fetches the existing site into it, runs the configured copies and then the composite updates in declaration order, and publishes the result.

## Configure the site layout

Add this plugin to `<build><plugins>` in the Tycho repository module. The build must first produce `${project.build.directory}/repository` and supply the version properties used below.

- Tycho's `build-qualifier` goal supplies `qualifiedVersion`, including the resolved qualifier when applicable.
- Configure `org.codehaus.mojo:build-helper-maven-plugin` with a `parse-version` execution in `validate` to supply `parsedVersion.majorVersion` and `parsedVersion.minorVersion`. If your build already supplies equivalent values, use those property names in the example.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>0.0.1-SNAPSHOT</version>
  <extensions>true</extensions>
  <executions>
    <execution>
      <id>deploy-p2-site</id>
      <phase>deploy</phase>
      <goals>
        <goal>deploy</goal>
      </goals>
      <configuration>
        <transport>git</transport>
        <git>
          <commitMessage>Release ${qualifiedVersion}</commitMessage>
        </git>
        <copies>
          <copy>
            <sourceDirectory>${project.build.directory}/repository</sourceDirectory>
            <copyAs>releases/${qualifiedVersion}</copyAs>
          </copy>
          <copy>
            <sourceDirectory>${project.build.directory}/repository</sourceDirectory>
            <copyAs>latest</copyAs>
            <replace>true</replace>
          </copy>
        </copies>
        <composites>
          <composite>
            <outputDirectory>${project.build.directory}/p2-staging/updates/${parsedVersion.majorVersion}.x/${parsedVersion.majorVersion}.${parsedVersion.minorVersion}.x</outputDirectory>
            <name>Minor release line</name>
            <childrenToAdd>
              <childToAdd>../../../releases/${qualifiedVersion}</childToAdd>
            </childrenToAdd>
          </composite>
          <composite>
            <outputDirectory>${project.build.directory}/p2-staging/updates/${parsedVersion.majorVersion}.x</outputDirectory>
            <name>Major release line</name>
            <childrenToAdd>
              <childToAdd>${parsedVersion.majorVersion}.${parsedVersion.minorVersion}.x</childToAdd>
            </childrenToAdd>
          </composite>
          <composite>
            <outputDirectory>${project.build.directory}/p2-staging</outputDirectory>
            <name>All releases</name>
            <childrenToAdd>
              <childToAdd>updates/${parsedVersion.majorVersion}.x</childToAdd>
            </childrenToAdd>
          </composite>
        </composites>
      </configuration>
    </execution>
  </executions>
</plugin>
```

For version `4.2.1`, the build copies the repository to `releases/4.2.1/` and refreshes the standalone `latest/` directory. Declare composites **leaf to root**. The first entry registers the release from `updates/4.x/4.2.x/`, the second registers `4.2.x/` from `updates/4.x/`, and the third registers `updates/4.x/` from the site root. The plugin runs entries in the order written. Relative child locations resolve from each composite directory. If you change the staging directory, update the composite paths to match.

## Preview and publish

Run the command for the repository module with your own Git remote and an existing branch. For an empty remote, the branch can name the initial branch. Omit the branch property to use the remote's default branch.

```shell
mvn package \
  io.github.lorenzobettini.p2utils:p2composite-maven-plugin:0.0.1-SNAPSHOT:deploy@deploy-p2-site \
  -Dp2composite.deploy.remote=ssh://git@example.org/updates.git \
  -Dp2composite.deploy.branch=main \
  -Dp2composite.deploy.dryRun=true
```

This command builds the repository and runs the named p2 deployment execution. A dry run still clones the remote and applies all changes, including cleanup, to `target/p2-staging`. Inspect the staged tree and logs, then rerun the command without the dry-run flag to publish. The execution also runs during `mvn deploy`, which runs Maven's artifact deployment lifecycle.

Git handles authentication through its usual SSH or HTTPS configuration. Configure a Git author and committer identity for publication. The plugin makes a fresh shallow clone with depth `1` by default. Set `<depth>0</depth>` inside `<git>` to fetch full history. For local Git testing, use a `file://` URL to have Git honor the depth. When content changes, the plugin commits the staged additions and deletions and pushes without forcing.

See [retention and cleanup](retention.html) before enabling automatic pruning and [Maven properties](configuration-properties.html) to make nested deployment settings adjustable.
