# Hierarchy deploy integration test

This Maven Invoker project exercises several `deploy` executions against one local site. Invoker clones this directory, runs `clean package`, and then runs `verify.bsh`. The checked-in `site/existing.txt` makes the local remote valid before the first deployment and checks that fetching and publishing preserve unrelated files. Each `repositories/<version>/` directory supplies minimal p2 metadata and a `version.txt` marker.

The executions in `pom.xml` run in declaration order:

| Deployment | Purpose |
| --- | --- |
| `1.0.0`, `1.1.0` | Build two leaves under `updates/1.x`, each pointing to a separate `releases/1.*` directory. |
| `2.1.0`, `2.0.0` | Register `2.1.x` before `2.0.x` so the final check can detect accidental sorting. |
| `3.0.0` | Fill the root's three-child retention limit with `1.x`, `2.x`, and `3.x`. |
| `4.0.0` | Evict `updates/1.x`; cascading cleanup must also remove both `releases/1.*` directories. |
| `4.0.0` again | Exercise redeployment of the same version. |

Every execution copies its source to a versioned `releases/` directory and to `latest/` with `replace=true`. It updates three composites from leaf to major to root. Leaf metadata is compressed; the root has `keep=3`. The final site has this shape:

```text
site/
  latest/                 version 4.0.0; no file left from 1.0.0
  releases/              2.1.0, 2.0.0, 3.0.0, 4.0.0
  updates/
    2.x/                  children 2.1.x, 2.0.x in registration order
    3.x/
    4.x/
  compositeArtifacts.xml  root children updates/2.x, updates/3.x, updates/4.x
```

`verify.bsh` checks exact child order in both artifact and content metadata, compressed leaf files, surviving release markers, physical removal of the old 1.x subtree and releases, preservation of `existing.txt`, and replacement of the old `latest/` contents. `TestUtils.assertGeneratedChildrenExactly` reads either XML or JAR metadata for these checks.

From the repository root, run this project alone with:

```shell
mvn verify -Prun-its -Dinvoker.test=hierarchy-deploy-it
```
