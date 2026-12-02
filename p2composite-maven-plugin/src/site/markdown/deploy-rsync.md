# Deploying with rsync

Use [deploy](deploy-mojo.html) with the rsync transport when an update site is served from a directory on a host you can reach over SSH. Install rsync on the build machine and remote host and configure SSH access to the site directory.

Replace `PLUGIN_VERSION` with the latest published version. [Choosing a plugin version](getting-started.html#install-the-plugin)

## Configure an rsync deployment

In the [plugin declaration](getting-started.html), replace the example execution with this one. It copies the repository built by Tycho and registers it in the site's root composite. For another version, update the release path in both the copy and the child entry.

```xml
<execution>
  <id>deploy-p2-rsync</id>
  <phase>deploy</phase>
  <goals>
    <goal>deploy</goal>
  </goals>
  <configuration>
    <transport>rsync</transport>
    <remote>publisher@example.org:/srv/www/updates/</remote>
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

Set `<remote>` to your rsync destination in `user@host:/path/` form. Run this command from the repository module to build and preview the deployment.

```shell
mvn package \
  io.github.lorenzobettini.p2utils:p2composite-maven-plugin:PLUGIN_VERSION:deploy@deploy-p2-rsync
```

The default download uses `rsync -av remote/ staging/`. The default upload uses `rsync -av --delete staging/ remote/`. The trailing slashes transfer directory contents, and `-v` reports transferred files. A failed download stops the deployment. The dry run fetches the existing site and updates `target/p2-staging`. Inspect the staged tree and logs, then set `<dryRun>false</dryRun>` and rerun to upload the result.

For a hierarchy with major and minor release lines and a stable `latest/` URL, use the [versioned update site example](versioned-update-sites.html). Copy `<transport>`, `<remote>`, and `<dryRun>` into that execution's `<configuration>`, along with any custom `<rsync>` settings.

## Override rsync options

Add an `<rsync>` block inside the execution's `<configuration>` when you need custom options. Each list replaces the defaults for its own direction. Use one `<argument>` per command argument. The example uses an SSH port override, excludes an independently managed `archive/` directory from the download, and uploads with `-av`.

```xml
<rsync>
  <remoteShell>ssh -p 2222</remoteShell>
  <downloadArguments>
    <argument>-av</argument>
    <argument>--exclude=/archive/</argument>
  </downloadArguments>
  <uploadArguments>
    <argument>-av</argument>
  </uploadArguments>
</rsync>
```

The plugin passes `remoteShell` as a single value after rsync's `-e` option.

**A selective download followed by a full-tree upload with `--delete` can delete remote files that are absent from staging, even without `<keep>`.** With the upload arguments above, files removed from staging can remain on the remote. That includes older files removed by [retention](retention.html) or by replacing a copy.

## Try the same site layout offline

Use the local transport with an existing directory as the remote. In the example execution, set `<transport>local</transport>` and `<remote>${project.build.directory}/test-site</remote>`, keep `<dryRun>true</dryRun>`, and omit any `<rsync>` block. With the default Maven build directory, create the fixture as shown below and rerun the same deployment command.

```shell
mkdir -p target/test-site
```

Keep the fixture outside any path you clean during the build. With dry-run disabled, publishing updates the local fixture to match the staged site.
