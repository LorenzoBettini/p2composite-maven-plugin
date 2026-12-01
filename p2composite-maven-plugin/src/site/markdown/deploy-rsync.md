# Deploying with rsync

Use [deploy](deploy-mojo.html) with the rsync transport when an update site is served from a directory on a host you can reach over SSH. Install rsync on the build machine and remote host and configure SSH access to the site directory.

## Configure an rsync deployment

In the [plugin declaration](getting-started.html), replace the example execution with this one. It copies the repository built by Tycho and registers it in the site's root composite. Use a new release path for subsequent versions.

```xml
<execution>
  <id>deploy-p2-rsync</id>
  <phase>deploy</phase>
  <goals>
    <goal>deploy</goal>
  </goals>
  <configuration>
    <transport>rsync</transport>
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

Run the command for the repository module with your own rsync destination in `user@host:/path/` form. Start with a dry run to fetch the current site and inspect the resulting staging tree before enabling upload.

```shell
mvn package \
  io.github.lorenzobettini.p2utils:p2composite-maven-plugin:0.0.1-SNAPSHOT:deploy@deploy-p2-rsync \
  -Dp2composite.deploy.remote=publisher@example.org:/srv/www/updates/ \
  -Dp2composite.deploy.dryRun=true
```

The default download uses `rsync -av remote/ staging/`. The default upload uses `rsync -av --delete staging/ remote/`. The trailing slashes transfer directory contents, and `-v` reports transferred files. A failed download stops the deployment. Once the staged changes look right, rerun without the dry-run flag to upload them.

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

Use the local transport with an existing directory as the remote. In the example execution, change `<transport>rsync</transport>` to `<transport>local</transport>` and omit the `<rsync>` block. Create a test directory separate from staging and use it in the same command.

```shell
mkdir -p target/test-site
mvn package \
  io.github.lorenzobettini.p2utils:p2composite-maven-plugin:0.0.1-SNAPSHOT:deploy@deploy-p2-rsync \
  "-Dp2composite.deploy.remote=$PWD/target/test-site" \
  -Dp2composite.deploy.dryRun=true
```

Keep the fixture outside any path you clean during the build. With dry-run disabled, publishing updates the local fixture to match the staged site.
