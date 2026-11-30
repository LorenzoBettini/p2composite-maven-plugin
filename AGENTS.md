# AGENTS.md

## Project layout
- Maven multi-module build with a root parent/aggregator POM (`pom.xml`) and module `p2composite-maven-plugin/`. Run Maven commands from the repository root.
- Java 21, Maven plugin packaging, Tycho/p2 (`p2-maven-plugin` ${tycho-version}=5.0.4 in pom). Main code: `p2composite-maven-plugin/src/main/java/io/github/lorenzobettini/p2utils/p2composite/`.
- Mojos: `run` (`P2CompositeMojo`), `add-repository` (`P2CompositeAddRepositoryMojo`), `remove-repository` (`P2CompositeRemoveRepositoryMojo`), `copy-repository` (`P2CopyRepositoryMojo`), and `deploy` (`P2DeployMojo`). Existing composite goals share `AbstractP2CompositeMojo`; deploy uses `CompositeRepositoryService` for ordered updates and `P2RepositoryFileUtils` for copying.

## Build and test commands
Run from the repository root:
- Unit tests: `mvn test`
- Single unit test: `mvn test -Dtest=P2CompositeMojoTest` or `-Dtest=P2CompositeMojoTest#testAddChild`
- Full verification including integration tests (CI command): `mvn --show-version verify -Prun-its`
- Single IT: `mvn verify -Prun-its -Dinvoker.test=add-repository-it`

Sandboxed coding agents must request expanded filesystem access before the first `mvn` attempt. Tycho/p2 locks artifacts under `~/.m2`, outside the workspace sandbox; running with restricted access can produce a misleading `p2-artifacts.properties.tycholock` timeout. Do not first run Maven in the restricted sandbox and retry after it fails. The `-Daether.syncContext.named.factory=rwlock-local` option only changes Maven Resolver locking and does not grant Tycho access to `~/.m2`.

For toolchain/dependency upgrades (e.g., Java, Tycho, Maven, plugin versions), always run the full verification including integration tests (`mvn --show-version verify -Prun-its`) before considering the change complete; unit tests alone are not sufficient.

CI (`.github/workflows/maven.yml`) runs on ubuntu/macos/windows with Java 21 and Maven 3.9.9; use Maven 3.9.9+ for Tycho 5 / invoker ITs.

## Test conventions and quirks
- Unit tests use JUnit 4 + `MojoRule` (`maven-plugin-testing-harness`) + AssertJ; test POM resources live in `src/test/resources/`.
- Keep `MojoRule` project fixtures specific to the behavior under test. For deploy transport tests, use a dedicated fixture for each transport and assert the configured transport; do not load one transport's fixture and change its `transport` field in the test.
- Integration tests use `maven-invoker-plugin` under `src/it/`, with `src/it/settings.xml`. Invoker runs `clean package` on cloned projects in `target/it` and executes `verify.bsh` (BeanShell) post-build.
- IT `verify.bsh` scripts can import test classes because invoker is configured with `<addTestClassPath>true</addTestClassPath>`; reuse `io.github.lorenzobettini.p2utils.p2composite.TestUtils` for composite-repo assertions.
- Invoker note from pom: if `mvn` is not standard, pass `-Dmaven.home=...` (without `bin`); for a specific JDK pass `-Dinvoker.javaHome=...` (its `bin/java` is used).

## Repo-specific notes
- Check the current source and POM when changing documented behavior; keep the README in sync with public goal parameters and defaults.
- Keep generated/build output out of commits (`target`, etc., per `.gitignore`). There are no formatter/lint/codegen plugins configured in the pom; follow existing Java/Maven style and keep changes focused.
