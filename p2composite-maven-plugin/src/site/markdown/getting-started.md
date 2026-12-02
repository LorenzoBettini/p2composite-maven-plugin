# Getting started

## Install the plugin

Use Java 21 and Maven 3.9.9 or later. Replace `PLUGIN_VERSION` in the POM and command examples with the latest published version. Maven downloads the plugin from Central when you build the consuming project. [Maven Central](https://central.sonatype.com/artifact/io.github.lorenzobettini.p2utils/p2composite-maven-plugin)

## Create your first composite

From a consuming Maven project, invoke [run](run-mojo.html) directly using the full plugin coordinates.

```shell
mvn io.github.lorenzobettini.p2utils:p2composite-maven-plugin:PLUGIN_VERSION:run
```

With no child configuration, this creates an empty composite in `target/compositerepo` for a project with Maven's default build directory. Look for the composite content and artifact metadata and `p2.index`.

## Bind a goal to the build

Add this declaration under `<build><plugins>` in the consuming POM. This execution creates or updates the composite when you run `mvn package`.

```xml
<plugin>
  <groupId>io.github.lorenzobettini.p2utils</groupId>
  <artifactId>p2composite-maven-plugin</artifactId>
  <version>PLUGIN_VERSION</version>
  <extensions>true</extensions>
  <executions>
    <execution>
      <id>create-composite</id>
      <phase>package</phase>
      <goals>
        <goal>run</goal>
      </goals>
    </execution>
  </executions>
</plugin>
```

Set `<extensions>true</extensions>` on this plugin in builds that use Tycho so the two plugins can share the p2 classes they use. The setting is optional in builds without Tycho.

Declaring the plugin makes it available for direct invocation. Adding an execution schedules its goal in the lifecycle. If you omit the phase from an execution, the four repository goals default to `package` and [deploy](deploy-mojo.html) defaults to `deploy`. A direct goal invocation runs that goal alone, so build the source repository first when the goal needs one. To select a named execution and its configuration, append `@execution-id` to the goal on the command line.

Continue with [managing repositories](goals.html) to add your first child, or with [Git deployment](deploy-git.html) to publish a Tycho-built update site.
