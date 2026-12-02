# Managing repositories

These examples use the plugin declaration in [Getting started](getting-started.html). Set the indicated goal in the execution and put the matching `<configuration>` inside that execution.

## Register repositories that are already available

[run](run-mojo.html) creates or updates composite metadata only. Use it when the child files will already be available at their final locations. In this example, `../site-1` is relative to the composite directory, so with the default output it refers to `target/site-1`. The absolute HTTPS URL points to a separate update site.

```xml
<configuration>
  <childrenToAdd>
    <childToAdd>../site-1</childToAdd>
    <childToAdd>https://example.org/p2/site-2</childToAdd>
  </childrenToAdd>
</configuration>
```

To unregister a child, use its original location in `<childrenToRemove>`. The child repository's files stay in place.

```xml
<configuration>
  <childrenToRemove>
    <childToRemove>../site-1</childToRemove>
  </childrenToRemove>
</configuration>
```

## Copy a repository into a composite

[add-repository](add-repository-mojo.html) copies the source into `<outputDirectory>/<childName>` and registers that relative child in the composite. With default paths, this example copies Tycho's `target/repository` into `target/compositerepo/1.2.0`.

```xml
<configuration>
  <childName>1.2.0</childName>
</configuration>
```

## Refresh a standalone copy

[copy-repository](copy-repository-mojo.html) copies files only. This example publishes a local copy at `target/compositerepo/latest` without creating or changing any composite metadata.

```xml
<configuration>
  <copyAs>latest</copyAs>
  <replace>true</replace>
</configuration>
```

Both copy goals merge by default. A merge overwrites matching files and preserves files present only in the destination. With `<replace>true</replace>`, the goal deletes and recreates the destination, which keeps stale files out of a stable path such as `latest/`. Keep the source and destination separate.

## Unregister and delete a local child

[remove-repository](remove-repository-mojo.html) unregisters the named child from the composite and deletes its directory under `outputDirectory`. With the default output, this removes `target/compositerepo/1.2.0`.

```xml
<configuration>
  <childName>1.2.0</childName>
  <failIfMissing>true</failIfMissing>
</configuration>
```

By default, a missing child directory still allows the goal to remove the metadata entry. Setting `failIfMissing` to `true` makes it fail before modifying the metadata in that case. Use [deployment retention](retention.html) for cleanup of a staged hierarchy, including repositories referenced outside a removed composite's own directory.
