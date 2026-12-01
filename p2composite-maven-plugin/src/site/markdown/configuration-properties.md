# Maven properties and overrides

## Use the goal's CLI properties

When the corresponding XML elements are omitted, [deploy](deploy-mojo.html) accepts these Maven user properties.

- Use `-Dp2composite.deploy.skip=true` to bypass deployment validation, staging, p2 work, and remote access. You can omit the transport and remote when skipping. Maven still parses the configuration before running the goal.
- Use `-Dp2composite.deploy.dryRun=true` to fetch and update staging without publishing.
- Supply `-Dp2composite.deploy.transport` and `-Dp2composite.deploy.remote` to choose where to deploy. Use `-Dp2composite.deploy.branch` to choose a Git branch.
- Use `-Dp2composite.deploy.stagingDirectory` to choose the staging path. Set the composite output paths to match.

Similarly, [copy-repository](copy-repository-mojo.html) accepts `-Dp2composite.copy.replace=true` when its `<replace>` is omitted, and [add-repository](add-repository-mojo.html) accepts `-Dp2composite.add.replace=true`. The two copy goals accept `-DsourceDir`, and all four repository goals accept `-DoutputDir`. See [Plugin Details](plugin-info.html) for the full list by goal.

## Interpolate settings in the POM

An explicit literal in `<configuration>` can take precedence over a goal's Maven user property. For example, `<dryRun>false</dryRun>` can prevent `-Dp2composite.deploy.dryRun=true` from enabling a preview. Remove the literal to use the direct property, or make the XML value a property expression.

For nested settings, define your own Maven properties. For example, add these defaults to the consuming project's `<properties>` and use the matching expressions in its deployment configuration.

```xml
<properties>
  <p2.site.keep>3</p2.site.keep>
  <p2.site.replaceLatest>true</p2.site.replaceLatest>
  <p2.site.git.depth>1</p2.site.git.depth>
  <p2.site.rsync.shell>ssh -p 22</p2.site.rsync.shell>
</properties>
```

- In a `<composite>`, use `<keep>${p2.site.keep}</keep>` and pass `-Dp2.site.keep=5`.
- In the `latest` entry under `<copies>`, use `<replace>${p2.site.replaceLatest}</replace>` and pass `-Dp2.site.replaceLatest=false` to merge.
- In `<git>`, use `<depth>${p2.site.git.depth}</depth>` and pass `-Dp2.site.git.depth=0` to fetch full history.
- In `<rsync>`, use `<remoteShell>${p2.site.rsync.shell}</remoteShell>` and pass `"-Dp2.site.rsync.shell=ssh -p 2222"` to override the remote shell.

These `p2.site.*` names are properties defined by the example POM. Use the same names in the XML expressions and the command-line overrides.

## Check the active configuration

If a CLI flag seems to have no effect, check the selected execution and its effective POM with `mvn help:effective-pom`. Look for literal XML values, including those inherited from a parent or supplied by an active profile. If deployment stops before publication, check the first fetch or staging error and verify the source repository and composite paths before rerunning.
