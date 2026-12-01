# Retention and cleanup

[deploy](deploy-mojo.html) can prune old entries from a staged composite and delete their local repositories. In a hierarchy, list the composites leaf to root so each child is updated before its parent. The [versioned update site example](versioned-update-sites.html) uses this order.

## Retain the last registered children

Add `<keep>` to each composite that needs a limit. It must be a positive number. After applying the configured additions and removals, the plugin keeps the last N children in p2's registration order. Version names and timestamps have no effect on that order. Omit `keep` for composites that should retain all their registered children unless explicitly removed.

Replace the root entry in the versioned example with this entry to retain the last three major release lines.

```xml
<composite>
  <outputDirectory>${project.build.directory}/p2-staging</outputDirectory>
  <name>All releases</name>
  <childrenToAdd>
    <childToAdd>updates/${parsedVersion.majorVersion}.x</childToAdd>
  </childrenToAdd>
  <keep>3</keep>
</composite>
```

If the root holds `updates/1.x`, `updates/2.x`, and `updates/3.x` in that order, adding `updates/4.x` prunes `updates/1.x`. Cleanup removes the obsolete local composite subtree and follows its child references, including paths such as `../../../releases/1.2.0` that resolve elsewhere in staging. You can also add a separate `<keep>` to a leaf composite to limit the releases it registers.

## Remove a specific child

Use `<childrenToRemove>` within a composite to remove a named location regardless of registration order. For example, add this block to the root entry to retire the `2.x` line explicitly.

```xml
<childrenToRemove>
  <childToRemove>updates/2.x</childToRemove>
</childrenToRemove>
```

In `deploy`, both kinds of removal trigger local cleanup. An external HTTP or HTTPS child can be unregistered and its remote files stay in place. A missing local child selected for removal is allowed by default. Set the composite's `<failIfMissing>true</failIfMissing>` to require that child directory to exist. For metadata-only removal, use [run](run-mojo.html).

## Keep cleanup within staging

Use a dedicated staging directory such as `target/p2-staging`. Each deployment clears it before fetching, and a staging directory inside the project must be under the build directory. Composite output paths must be within staging, with the root composite allowed at the staging root. Physical cleanup rejects targets at the staging root, outside it, or reached through a symbolic link.

A child still referenced by another composite can be deleted when it is pruned here. The plugin follows references from the removed subtree and does not check other composites for shared ownership. Keep prunable local children under a single hierarchy's ownership, and avoid sharing them with independent hierarchies that must retain them.

Use `-Dp2composite.deploy.dryRun=true` to see the cleanup log and inspect the staged result before publishing. The dry run performs the deletions inside staging. With rsync, the [upload arguments](deploy-rsync.html#Override_rsync_options) determine whether those deletions propagate to the server.
