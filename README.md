# p2composite-maven-plugin

A Maven plugin for creating and maintaining Eclipse p2 composite update sites. It provides goals to create a composite repository from child repositories, add a Tycho-built repository as a child, or copy a repository into a destination directory.

## Requirements

- Java 21
- Maven 3.9.9 or later

## Installing the current snapshot

The current version is `0.0.1-SNAPSHOT`. To use it before a release is published, check out this project and install it into your local Maven repository:

```shell
mvn install
```

Run this command from the repository root. Once a release is published, replace `0.0.1-SNAPSHOT` in the examples below with that release version.

## Configure the plugin

Add the plugin to the consuming project's `pom.xml`. The examples below bind each goal to Maven's `package` phase, which is also the default phase for all three goals.

```xml
<build>
  <plugins>
    <plugin>
      <groupId>io.github.lorenzobettini.p2utils</groupId>
      <artifactId>p2composite-maven-plugin</artifactId>
      <version>0.0.1-SNAPSHOT</version>
      <extensions>true</extensions>
      <!-- Add a goal execution and its configuration here. -->
    </plugin>
  </plugins>
</build>
```

When this plugin is used in a build that also uses Tycho, set `<extensions>true</extensions>` on its plugin declaration. This is crucial for the plugin to coexist with Tycho and avoid `ClassCastException`s caused by different class realms. The element is optional in builds that do not use Tycho. Note that the Maven element is plural: `<extensions>`, not `<extension>`.

## Goals

### `run`

Creates or updates a composite repository. Use `childrenToAdd` to register child p2 repositories and `childrenToRemove` to remove children from an existing composite. With no children to add or remove, the goal creates an empty composite repository.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>0.0.1-SNAPSHOT</version>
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
      <childToAdd>file:/path/to/site-1</childToAdd>
      <childToAdd>https://example.org/p2/site-2</childToAdd>
    </childrenToAdd>
  </configuration>
</plugin>
```

Replace the example locations with the URIs of your child repositories. To remove an existing child, configure it under `childrenToRemove`:

```xml
<childrenToRemove>
  <childToRemove>file:/path/to/old-site</childToRemove>
</childrenToRemove>
```

The output directory defaults to `${project.build.directory}/compositerepo`. The goal writes the composite repository metadata and a `p2.index` file there.

### `add-repository`

Copies a p2 repository into a named child directory, then registers that child in the composite repository. By default, the source is `${project.build.directory}/repository`, the location commonly produced by Tycho.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>0.0.1-SNAPSHOT</version>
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

The source directory defaults to `${project.build.directory}/repository`; set `sourceDirectory` to use a different location. The goal copies its contents to `<outputDirectory>/<childName>` and registers `childName` as a child. The composite output directory defaults to `${project.build.directory}/compositerepo`, and the goal also writes `p2.index` there.

### `copy-repository`

Copies a repository into a named subdirectory under the output directory. Unlike `add-repository`, this goal only copies files; it does not create or update composite metadata.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>0.0.1-SNAPSHOT</version>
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
    <copyAs>1.0</copyAs>
  </configuration>
</plugin>
```

The source directory defaults to `${project.build.directory}/repository`; set `sourceDirectory` to use a different location. The output directory defaults to `${project.build.directory}/compositerepo`, so this example copies to `target/compositerepo/1.0`.

## Parameters

All goals use `${project.build.directory}/compositerepo` as the default output directory.

| Parameter | Goal(s) | Default | Description |
| --- | --- | --- | --- |
| `outputDirectory` | `run`, `add-repository`, `copy-repository` | `${project.build.directory}/compositerepo` | Directory for the generated composite or copied repository. Maven user property: `outputDir`. |
| `sourceDirectory` | `add-repository`, `copy-repository` | `${project.build.directory}/repository` | Repository directory to copy. Maven user property: `sourceDir`. |
| `childrenToAdd` | `run` | Empty | p2 repository locations to add to the composite. |
| `childrenToRemove` | `run` | Empty | Existing child locations to remove from the composite. |
| `name` | `run`, `add-repository` | `Composite Artifact Repository` | Name for the composite repository. |
| `atomic` | `run`, `add-repository` | `false` | Whether loading the composite should fail if any child fails to load. |
| `compressed` | `run`, `add-repository` | `false` | Whether to compress the composite content and artifact metadata into JARs. |
| `childName` | `add-repository` | Required | Name of the copied repository's child directory and composite child. |
| `copyAs` | `copy-repository` | Required | Name of the destination subdirectory for the copied repository. |

`outputDir` and `sourceDir` can also be set on the Maven command line, for example `-DoutputDir=target/site`.

## Running a goal directly

You can invoke a goal directly instead of binding it to a lifecycle phase. For example:

```shell
mvn io.github.lorenzobettini.p2utils:p2composite-maven-plugin:0.0.1-SNAPSHOT:run
```

Configure goal parameters in the project's `pom.xml` as shown above, or supply supported Maven user properties on the command line.
