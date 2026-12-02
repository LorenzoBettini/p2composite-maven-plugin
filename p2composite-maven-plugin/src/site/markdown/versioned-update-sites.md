# Versioned update sites

Use this layout to keep releases under versioned paths, offer a stable `latest/` URL, and group releases into major and minor lines. The same layout works with Git and rsync.

Replace `PLUGIN_VERSION` with the latest published version. [Choosing a plugin version](getting-started.html#install-the-plugin)

## Prepare the version properties

Add this plugin under `<build><plugins>` in the Tycho repository module. If the module already declares Build Helper, add the execution to that declaration.

```xml
<plugin>
  <groupId>org.codehaus.mojo</groupId>
  <artifactId>build-helper-maven-plugin</artifactId>
  <version>3.6.1</version>
  <executions>
    <execution>
      <id>parse-version</id>
      <phase>validate</phase>
      <goals>
        <goal>parse-version</goal>
      </goals>
    </execution>
  </executions>
</plugin>
```

For Maven project version `4.2.1`, this execution sets `parsedVersion.majorVersion` to `4` and `parsedVersion.minorVersion` to `2`. Tycho's `build-qualifier` goal supplies `qualifiedVersion`, including the resolved qualifier when applicable. The layout uses that full version for the release directory.

## Configure the hierarchy

Add this plugin declaration alongside Build Helper. It uses the repository that Tycho produces in `${project.build.directory}/repository`.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>PLUGIN_VERSION</version>
  <extensions>true</extensions>
  <executions>
    <execution>
      <id>deploy-p2-site</id>
      <phase>deploy</phase>
      <goals>
        <goal>deploy</goal>
      </goals>
      <configuration>
        <!-- Add the transport, remote, and dry-run settings here. -->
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

With a qualified version of `4.2.1`, the build copies the repository to `releases/4.2.1/` and refreshes the standalone `latest/` directory. The composites run in the order written, **leaf to root**. The first entry registers the release from `updates/4.x/4.2.x/`, the second registers `4.2.x/` from `updates/4.x/`, and the third registers `updates/4.x/` from the site root. Relative child locations resolve from each composite directory. If you change the staging directory, update the composite paths to match.

## Choose a transport and preview

Choose the setup from the [Git guide](deploy-git.html#Configure_a_Git_deployment) or the [rsync guide](deploy-rsync.html#Configure_an_rsync_deployment). Copy its transport settings into the `deploy-p2-site` execution as directed there and supply your own remote. Keep the copies and composites from this page.

From the Tycho repository module, build the repository and run the named deployment execution.

```shell
mvn package \
  io.github.lorenzobettini.p2utils:p2composite-maven-plugin:PLUGIN_VERSION:deploy@deploy-p2-site
```

With `<dryRun>true</dryRun>`, inspect the logs and staged tree before setting it to `false` and rerunning to publish. Running `mvn deploy` also triggers this execution as part of Maven's artifact deployment. See [retention and cleanup](retention.html) to add pruning to this hierarchy.
