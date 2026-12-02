# p2composite-maven-plugin

[![Maven Central](https://img.shields.io/maven-central/v/io.github.lorenzobettini.p2utils/p2composite-maven-plugin.svg?label=Maven%20Central)](https://central.sonatype.com/artifact/io.github.lorenzobettini.p2utils/p2composite-maven-plugin)

A Maven plugin for creating, maintaining, and deploying Eclipse p2 composite update sites. It can update composite metadata, copy Tycho-built repositories, and publish a complete staged site through Git or rsync.

## Documentation

- **This README** covers [choosing a plugin version](#choose-a-plugin-version), configuring the plugin, [examples for each goal](#goals), and a [parameter summary](#parameters).
- The **documentation site** offers step-by-step guides for Git and rsync deployment, versioned update sites, retention, and Maven property overrides, plus a generated reference for each goal. [Documentation site](https://lorenzobettini.github.io/p2composite-maven-plugin/) · [Guide sources](p2composite-maven-plugin/src/site/markdown/)

## Requirements

- Java 21
- Maven 3.9.9 or later

## Choose a plugin version

Use the latest published version shown in the badge above. Replace `PLUGIN_VERSION` in the POM and command examples with that version. Maven downloads the plugin from Central when you build the consuming project. [Maven Central](https://central.sonatype.com/artifact/io.github.lorenzobettini.p2utils/p2composite-maven-plugin)

## Publishing the documentation site

In the GitHub repository, the owner opens **Settings > Pages > Build and deployment** and sets **Source** to **GitHub Actions**.

To publish documentation updates, open **Actions > Publish Maven Site > Run workflow**, select the default branch, and click **Run workflow**. Open the run and select the **build** or **deploy** job to inspect its logs. The deploy job shows the site URL after a successful deployment.

## Publishing to Maven Central

The `sonatype-oss-release` Maven profile prepares both the parent POM and the plugin for the Central Publisher Portal. It attaches a sources JAR and a Javadoc JAR to the plugin, signs the artifacts with GPG, and uploads them through the Central Publishing Maven plugin.

### Deploying from GitHub Actions

Open **Actions > Deploy Maven > Run workflow**, select the default branch, and choose a deployment type. The workflow runs unit and integration tests before uploading.

- **snapshot** deploys the current `-SNAPSHOT` version to the Portal's snapshot repository. [Enable snapshots for the namespace in the Portal first](https://central.sonatype.org/publish/publish-portal-snapshots/).
- **release** strips the `-SNAPSHOT` suffix in the runner's checkout and uploads a release bundle. Review and publish the validated deployment in the [Central Publisher Portal](https://central.sonatype.com/publishing/deployments).

### Deploying from a local checkout

From the repository root, set the release version, then deploy:

```shell
./removeSnapshots.sh
./deploy.sh
```

`removeSnapshots.sh` removes the `-SNAPSHOT` suffix from the reactor version. To select a different version, run `./setVersion.sh VERSION` instead. Review the POM version changes before deploying. `deploy.sh` skips test compilation and execution, creates and signs the release artifacts, and uploads the bundle. Run `mvn --show-version verify -Prun-its` separately before deployment. Check the deployment in the Portal and publish it there after validation.

## Configure the plugin

Add the plugin to the consuming project's `pom.xml`. The existing repository goals default to Maven's `package` phase; `deploy` defaults to the `deploy` phase.

```xml
<build>
  <plugins>
    <plugin>
      <groupId>io.github.lorenzobettini.p2utils</groupId>
      <artifactId>p2composite-maven-plugin</artifactId>
      <version>PLUGIN_VERSION</version>
      <extensions>true</extensions>
      <!-- Add a goal execution and its configuration here. -->
    </plugin>
  </plugins>
</build>
```

When this plugin is used in a build that also uses Tycho, set `<extensions>true</extensions>` on its plugin declaration. This is crucial for the plugin to coexist with Tycho and avoid `ClassCastException`s caused by different class realms. The element is optional in builds that do not use Tycho. Note that the Maven element is plural: `<extensions>`, not `<extension>`.

## Goals

### `deploy` (Git, rsync, and local transport)

The `deploy` goal supports `transport=git` for Git publication, `transport=rsync` for rsync publication, and `transport=local` for offline testing with an **existing directory** supplied as `remote`. It cleans `stagingDirectory` (default `target/p2-staging`), retrieves the existing site, applies `<copies>` in declaration order, updates `<composites>` in declaration order, and publishes staged files. Configure composites from most specific to root; the goal does not sort them. Each copy uses `sourceDirectory`, a staging-relative `copyAs`, and optional `replace`. Each composite uses an explicit `outputDirectory` inside staging and the existing `run` settings. Child location strings are passed to p2 unchanged.

Set `-Dp2composite.deploy.skip=true` to skip this plugin goal entirely. The goal returns before deployment validation, staging changes, p2 work, or remote access, so `transport` and `remote` can be omitted. Maven still parses and converts configuration values before invoking the goal. For a preview that fetches and modifies staging without publishing, use `-Dp2composite.deploy.dryRun=true`.

The Maven user properties in the deploy parameter table apply when the corresponding XML element is omitted. An explicit literal such as `<dryRun>false</dryRun>` takes precedence over `-Dp2composite.deploy.dryRun=true`. To make a configured value adjustable from the command line, interpolate a POM property. For example, use `<branch>${p2.site.branch}</branch>` and pass `-Dp2.site.branch=staging` to override the POM property. Nested settings use the same Maven interpolation, for example `<keep>${p2.site.keep}</keep>` with `-Dp2.site.keep=5`.

This example publishes an Edelta-style hierarchy (https://github.com/LorenzoBettini/edelta). It assumes the build supplies `qualifiedVersion`, `majorVersion`, and `minorVersion` properties (for example, `4.2.1`, `4`, and `2`) and creates a p2 repository in `target/repository`. Substitute your project's version properties and Git remote. The most specific composite is updated first; the root is updated last.

```xml
<execution>
  <id>deploy-p2-site</id>
  <phase>deploy</phase>
  <goals>
    <goal>deploy</goal>
  </goals>
  <configuration>
    <transport>git</transport>
    <remote>${p2.site.git.remote}</remote>
    <branch>main</branch>
    <stagingDirectory>${project.build.directory}/p2-staging</stagingDirectory>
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
        <outputDirectory>${project.build.directory}/p2-staging/updates/${majorVersion}.x/${majorVersion}.${minorVersion}.x</outputDirectory>
        <name>Updates ${majorVersion}.${minorVersion}.x</name>
        <childrenToAdd>
          <childToAdd>../../../releases/${qualifiedVersion}</childToAdd>
        </childrenToAdd>
        <keep>3</keep>
      </composite>
      <composite>
        <outputDirectory>${project.build.directory}/p2-staging/updates/${majorVersion}.x</outputDirectory>
        <name>Updates ${majorVersion}.x</name>
        <childrenToAdd>
          <childToAdd>${majorVersion}.${minorVersion}.x</childToAdd>
        </childrenToAdd>
      </composite>
      <composite>
        <outputDirectory>${project.build.directory}/p2-staging</outputDirectory>
        <name>All versions</name>
        <childrenToAdd>
          <childToAdd>updates/${majorVersion}.x</childToAdd>
        </childrenToAdd>
        <keep>3</keep>
      </composite>
    </composites>
  </configuration>
</execution>
```

For each composite, `keep=3` retains its last three **registered** children in p2 order; omitting `keep` disables retention for that composite. If the root holds `updates/1.x`, `updates/2.x`, and `updates/3.x`, deploying `updates/4.x` removes `updates/1.x` from root metadata. Deploy then traverses that obsolete composite subtree and physically removes its local directories, including `releases/1.*` reached through the leaf composites' `../../../releases/...` references. The copy to `latest/` is independent of retention; `replace=true` removes stale files from the previous `latest/` contents. The plugin does not scan all other composites for references to a physical child, so configure shared local children and retention together with care.

`run` changes only p2 metadata. In `deploy`, `childrenToRemove` removes metadata references and also deletes an existing local child directory when it can be resolved safely inside staging. An absent local child or a remote URL can be removed from metadata without physical deletion; set per-composite `failIfMissing=true` to require a local child to exist. Physical cleanup refuses staging-root and outside paths or escaping symbolic links. `dryRun=true` still fetches and modifies staging, logs planned cleanup, and skips publication. A failed fetch or composite update stops before publication; dry run does not change the remote site.

For Git, set `remote` to any Git remote accepted by `git clone` (including SSH and HTTPS); Git and SSH use their normal credentials and environment. Optional `branch` selects an existing remote branch or names the initial branch of an empty repository; when omitted, the remote default branch is used. Optional `<git><depth>1</depth><commitMessage>...</commitMessage></git>` sets clone depth (default `1`, a shallow clone; `0` fetches full history) and the commit message (default `Update p2 composite site`). Git may ignore shallow depth for a plain local filesystem path; use a `file://` remote when shallow history is needed locally. Deployment makes a fresh clone, stages all additions and deletions, and commits and pushes only when staged content changes. Pushes are never forced. Configure an ordinary Git author and committer identity for commits. Set `dryRun=true` to stage and update without committing or pushing. A failed clone or Git command stops deployment. The local transport is intended for tests and local fixtures.

For rsync, set `remote` to a location accepted by rsync, such as `deploy-host:/srv/www/updates/`. The default download is `rsync -av remote/ staging/`; the default upload is `rsync -av --delete staging/ remote/`. The trailing slashes transfer directory contents, and `-v` reports transferred files. A failed download stops deployment; it does not start with an empty site. `dryRun=true` downloads and stages changes but skips upload. Rsync uses its normal remote shell and credentials. Optional `<rsync><remoteShell>ssh -p 2222</remoteShell></rsync>` passes the entire string as one `-e` argument to rsync. Explicit `<downloadArguments>` or `<uploadArguments>` replace that direction's default options, with one `<argument>` per command argument:

```xml
<rsync>
  <downloadArguments>
    <argument>-a</argument>
    <argument>--exclude=large/*</argument>
  </downloadArguments>
  <uploadArguments>
    <argument>-av</argument>
  </uploadArguments>
</rsync>
```

Selective downloads are user-managed. Pairing a partial download with an unrestricted `--delete` upload can delete remote files absent from staging, even without `<keep>`. If custom upload arguments omit `--delete`, remote files removed from staging are not necessarily removed from the remote.

```xml
<configuration>
  <transport>local</transport>
  <remote>${project.build.directory}/test-site</remote>
  <copies>
    <copy>
      <sourceDirectory>${project.build.directory}/repository</sourceDirectory>
      <copyAs>releases/1.2</copyAs>
    </copy>
  </copies>
  <composites>
    <composite>
      <outputDirectory>${project.build.directory}/p2-staging</outputDirectory>
      <childrenToAdd>
        <childToAdd>releases/1.2</childToAdd>
      </childrenToAdd>
    </composite>
  </composites>
</configuration>
```

### `run`

Creates or updates a composite repository by recording child repository locations in its p2 metadata. It does not copy child repository files. Relative child locations are resolved against the composite repository's location, so the child repositories must already be present at the corresponding locations in the final deployed layout. Use `childrenToAdd` to register child p2 repositories and `childrenToRemove` to remove children from an existing composite. With no children to add or remove, the goal creates an empty composite repository.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>PLUGIN_VERSION</version>
  <extensions>true</extensions>
  <executions>
    <execution>
      <id>create-composite-repository</id>
      <phase>package</phase>
      <goals>
        <goal>run</goal>
      </goals>
    </execution>
  </executions>
  <configuration>
    <outputDirectory>${project.build.directory}/composite</outputDirectory>
    <childrenToAdd>
      <childToAdd>../site-1</childToAdd>
      <childToAdd>https://example.org/p2/site-2</childToAdd>
    </childrenToAdd>
  </configuration>
</plugin>
```

Here, `../site-1` is relative to the composite repository directory. With the example output directory, the child repository must already be available at `${project.build.directory}/site-1`; `run` will not copy it there. The HTTPS location is an absolute URL and can refer to a remote repository. To remove an existing child, specify the same location used to add it. Relative removal locations are resolved against the composite repository location too. The goal removes the child URI from the composite metadata; it does not delete the child's local directory or files, or modify a remote repository:

```xml
<childrenToRemove>
  <childToRemove>../site-1</childToRemove>
</childrenToRemove>
```

The output directory defaults to `${project.build.directory}/compositerepo`. The goal writes the composite repository metadata and a `p2.index` file there.

### `add-repository`

Copies a p2 repository into a named child directory, then registers that child in the composite repository. By default, the source is `${project.build.directory}/repository`, the location commonly produced by Tycho.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>PLUGIN_VERSION</version>
  <extensions>true</extensions>
  <executions>
    <execution>
      <id>add-built-repository</id>
      <phase>package</phase>
      <goals>
        <goal>add-repository</goal>
      </goals>
    </execution>
  </executions>
  <configuration>
    <childName>1.0</childName>
  </configuration>
</plugin>
```

The source directory defaults to `${project.build.directory}/repository`; set `sourceDirectory` to use a different location. The goal copies its contents to `<outputDirectory>/<childName>` and registers `childName` as a child. The composite output directory defaults to `${project.build.directory}/compositerepo`, and the goal also writes `p2.index` there. Copying merges by default; set `replace` to `true` to replace an existing child directory before registering it.

### `remove-repository`

Removes a child from the composite repository and deletes its local directory under `outputDirectory`.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>PLUGIN_VERSION</version>
  <extensions>true</extensions>
  <executions>
    <execution>
      <id>remove-old-repository</id>
      <phase>package</phase>
      <goals>
        <goal>remove-repository</goal>
      </goals>
    </execution>
  </executions>
  <configuration>
    <childName>1.0</childName>
  </configuration>
</plugin>
```

`childName` identifies the child to remove. The goal removes its entry from the composite metadata, then deletes `${outputDirectory}/${childName}`. The default output directory is `${project.build.directory}/compositerepo`. A child name that resolves outside the output directory is rejected. If the local child directory is missing, the metadata entry is still removed by default; set `failIfMissing` to `true` to fail before changing the metadata.

### `copy-repository`

Copies a repository into a named subdirectory under the output directory. Unlike `add-repository`, this goal only copies files; it does not create or update composite metadata.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>PLUGIN_VERSION</version>
  <extensions>true</extensions>
  <executions>
    <execution>
      <id>copy-built-repository</id>
      <phase>package</phase>
      <goals>
        <goal>copy-repository</goal>
      </goals>
    </execution>
  </executions>
  <configuration>
    <copyAs>latest</copyAs>
    <replace>true</replace>
  </configuration>
</plugin>
```

The source directory defaults to `${project.build.directory}/repository`; set `sourceDirectory` to use a different location. The output directory defaults to `${project.build.directory}/compositerepo`, so this example copies to `target/compositerepo/latest`. By default, copying merges into an existing destination and preserves destination-only files. Set `replace` to `true` to delete and recreate the destination, which is useful for stable names such as `latest`. The destination must remain under `outputDirectory` and must not overlap the source.

## Parameters

The existing repository goals use `${project.build.directory}/compositerepo` as the default output directory. `deploy` instead requires an explicit `outputDirectory` for every configured composite; it defaults its staging directory to `${project.build.directory}/p2-staging`.

| Parameter | Goal(s) | Default | Description |
| --- | --- | --- | --- |
| `outputDirectory` | `run`, `add-repository`, `remove-repository`, `copy-repository` | `${project.build.directory}/compositerepo` | Directory for the generated composite or copied repository. Maven user property: `outputDir`. |
| `sourceDirectory` | `add-repository`, `copy-repository` | `${project.build.directory}/repository` | Repository directory to copy. Maven user property: `sourceDir`. |
| `childrenToAdd` | `run` | Empty | Absolute or relative p2 repository locations to add. Relative locations are resolved against the composite repository's location. |
| `childrenToRemove` | `run` | Empty | Existing child locations to remove from the composite. Use the same relative or absolute location used to add the child; relative locations are resolved against the composite repository's location. |
| `name` | `run`, `add-repository`, `remove-repository` | `Composite Artifact Repository` | Name for the composite repository. |
| `atomic` | `run`, `add-repository`, `remove-repository` | `false` | Whether loading the composite should fail if any child fails to load. Maven user property `p2composite.atomic`. |
| `compressed` | `run`, `add-repository`, `remove-repository` | `false` | Whether to compress the composite content and artifact metadata into JARs. Maven user property `p2composite.compressed`. |
| `show` | `run`, `add-repository`, `remove-repository` | `false` | Whether to log the composite repository name, output directory, and resulting child locations. Maven user property `show`. |
| `childName` | `add-repository`, `remove-repository` | Required | Name of the child repository to add or remove. |
| `failIfMissing` | `remove-repository` | `false` | Whether to fail if the local child directory does not exist. Maven user property `p2composite.remove.failIfMissing`. |
| `copyAs` | `copy-repository` | Required | Name of the destination subdirectory for the copied repository. |
| `replace` | `add-repository`, `copy-repository` | `false` | Replace the destination directory before copying instead of merging its contents. Maven user properties `p2composite.add.replace` and `p2composite.copy.replace`, respectively. |

`deploy` uses these top-level parameters and nested entries:

| Parameter | Default | Description |
| --- | --- | --- |
| `skip` | `false` | Skip before validation, staging changes, p2 work, or remote access. Maven user property `p2composite.deploy.skip`. |
| `transport` | Required unless skipped | `git`, `rsync`, or `local`. The local transport is for an existing local site directory. Maven user property `p2composite.deploy.transport`. |
| `remote` | Required unless skipped | Git remote, rsync location, or existing local directory, according to `transport`. Maven user property `p2composite.deploy.remote`. |
| `branch` | Git remote default | Optional exact Git branch. Maven user property `p2composite.deploy.branch`. |
| `git.depth` | `1` | Git clone depth; `0` fetches full history. |
| `stagingDirectory` | `${project.build.directory}/p2-staging` | Clean staging directory. An in-project staging path must be under the build directory. Maven user property `p2composite.deploy.stagingDirectory`. |
| `dryRun` | `false` | Fetch and stage changes, then skip publication. Maven user property `p2composite.deploy.dryRun`. |
| `git.commitMessage` | `Update p2 composite site` | Message for a Git commit when staged content changes. |
| `rsync.downloadArguments` | `-av` | Complete replacement for default download arguments; one `<argument>` per process argument. |
| `rsync.uploadArguments` | `-av --delete` | Complete replacement for default upload arguments. |
| `rsync.remoteShell` | rsync default | Optional value passed to rsync with `-e`. |
| `copies.copy.sourceDirectory` | `${project.build.directory}/repository` | Source repository directory. Copies run in listed order. |
| `copies.copy.copyAs` | Required | Destination path relative to staging. |
| `copies.copy.replace` | `false` | Replace the destination directory instead of merging. |
| `composites.composite.outputDirectory` | Required | Composite directory inside staging. Composites run in listed order. |
| `composites.composite.name` | `Composite Artifact Repository` | Composite repository name. |
| `composites.composite.atomic`, `.compressed`, `.show` | `false` | Same p2 settings as `run`. |
| `composites.composite.childrenToAdd`, `.childrenToRemove` | Empty | Child location strings passed to p2. Deployment also cleans safe existing local removals. |
| `composites.composite.keep` | None | Positive maximum child count; retains the last N registered children. |
| `composites.composite.failIfMissing` | `false` | Fail if a local child selected for physical removal does not exist. |

`outputDir` and `sourceDir` can also be set on the Maven command line, for example `-DoutputDir=target/site`.

## Running a goal directly

You can invoke a goal directly instead of binding it to a lifecycle phase. For example:

```shell
mvn io.github.lorenzobettini.p2utils:p2composite-maven-plugin:PLUGIN_VERSION:run
```

When the corresponding XML element is omitted, Maven uses the goal's user property. For example, pass `-Dp2composite.copy.replace=true` to replace the destination of `copy-repository` when its `<replace>` element is omitted. A literal `<replace>false</replace>` takes precedence in that invocation. To make an explicit setting adjustable, use `<replace>${p2.site.replace}</replace>` and pass `-Dp2.site.replace=true` to override the POM property through Maven interpolation.

For individual entries in `deploy`, use POM interpolation in the entry itself. For example, use `<replace>${p2.site.replaceLatest}</replace>` in a `<copy>` and `<keep>${p2.site.keep}</keep>` in a `<composite>`.
